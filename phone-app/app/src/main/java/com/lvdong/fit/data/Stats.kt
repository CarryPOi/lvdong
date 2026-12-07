package com.lvdong.fit.data

import com.lvdong.fit.core.BodyProfile
import com.lvdong.fit.core.BodyRecord
import com.lvdong.fit.core.Energy
import com.lvdong.fit.core.Plan
import com.lvdong.fit.core.Session
import com.lvdong.fit.core.SetRecord
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** 首页/历史页共用的周统计。 */
data class WeekStat(
    val count: Int,
    val totalMs: Long,
    val volumeKg: Double,
    val avgHr: Int,
    /** 周一..周日 每天的训练分钟数。 */
    val perDayMinutes: List<Int>,
    val prevCount: Int,
    val prevTotalMs: Long,
    val prevVolumeKg: Double,
    val streakWeeks: Int,
    val target: Int,
    /** 首页沿用的文案字段。 */
    val totalText: String,
    /** 首页沿用的 7 天毫秒序列。 */
    val values: List<Long>
)

data class MonthStat(
    val count: Int,
    val totalMs: Long,
    val volumeKg: Double,
    val prevCount: Int,
    val prevTotalMs: Long,
    val prevVolumeKg: Double
)

data class PrEntry(
    val exerciseId: String,
    val name: String,
    val bestWeightKg: Double,
    val bestReps: Int,
    val estimated1RmKg: Double,
    val dateMs: Long
)

object Stats {

    val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    fun dateOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    private fun mondayOf(date: LocalDate): LocalDate = date.minusDays((date.dayOfWeek.value - 1).toLong())

    fun volumeOf(session: Session): Double = session.totalVolumeKg

    /** 训练页「本次动作」列表：每个计划动作的完成组数 + 当前标记。 */
    fun planExerciseProgress(
        plan: Plan?,
        sets: List<SetRecord>,
        currentIndex: Int,
        summary: Boolean
    ): List<LivePlanExercise> {
        val p = plan ?: return emptyList()
        return p.exercises.mapIndexed { index, exercise ->
            LivePlanExercise(
                name = exercise.name,
                setCount = exercise.sets.size,
                doneSets = sets.count { it.exerciseId == exercise.exerciseId }
                    .coerceAtMost(exercise.sets.size),
                current = !summary && index == currentIndex
            )
        }
    }

    fun weekStats(sessions: List<Session>, now: Long = System.currentTimeMillis(), target: Int = 0): WeekStat {
        val today = dateOf(now)
        val thisMonday = mondayOf(today)
        val nextMonday = thisMonday.plusDays(7)
        val lastMonday = thisMonday.minusDays(7)

        val thisWeek = sessions.filter {
            val d = dateOf(it.startedAtMs)
            !d.isBefore(thisMonday) && d.isBefore(nextMonday)
        }
        val prevWeek = sessions.filter {
            val d = dateOf(it.startedAtMs)
            !d.isBefore(lastMonday) && d.isBefore(thisMonday)
        }

        val perDay = (0..6).map { offset ->
            val day = thisMonday.plusDays(offset.toLong())
            val ms = thisWeek.filter { dateOf(it.startedAtMs) == day }.sumOf { it.elapsedMs }
            (ms / 60_000L).toInt()
        }
        val values = (0..6).map { offset ->
            val day = thisMonday.plusDays(offset.toLong())
            thisWeek.filter { dateOf(it.startedAtMs) == day }.sumOf { it.elapsedMs }
        }
        val total = thisWeek.sumOf { it.elapsedMs }
        val avg = if (thisWeek.isEmpty()) 0 else thisWeek.sumOf { it.avgHr } / thisWeek.size

        return WeekStat(
            count = thisWeek.size,
            totalMs = total,
            volumeKg = thisWeek.sumOf { volumeOf(it) },
            avgHr = avg,
            perDayMinutes = perDay,
            prevCount = prevWeek.size,
            prevTotalMs = prevWeek.sumOf { it.elapsedMs },
            prevVolumeKg = prevWeek.sumOf { volumeOf(it) },
            streakWeeks = streakWeeks(sessions, today),
            target = target,
            totalText = formatShort(total),
            values = values
        )
    }

    /** 从本周往回数，连续有训练的周数（本周没练则从上周开始算）。 */
    fun streakWeeks(sessions: List<Session>, today: LocalDate): Int {
        if (sessions.isEmpty()) return 0
        val weeksWithTraining = sessions.map { mondayOf(dateOf(it.startedAtMs)) }.toSet()
        var cursor = mondayOf(today)
        if (!weeksWithTraining.contains(cursor)) cursor = cursor.minusDays(7)
        var streak = 0
        while (weeksWithTraining.contains(cursor)) {
            streak++
            cursor = cursor.minusDays(7)
            if (streak > 260) break
        }
        return streak
    }

    fun monthStats(sessions: List<Session>, now: Long = System.currentTimeMillis()): MonthStat {
        val today = dateOf(now)
        val thisMonthStart = today.withDayOfMonth(1)
        val nextMonthStart = thisMonthStart.plusMonths(1)
        val prevMonthStart = thisMonthStart.minusMonths(1)

        fun pick(from: LocalDate, to: LocalDate) = sessions.filter {
            val d = dateOf(it.startedAtMs)
            !d.isBefore(from) && d.isBefore(to)
        }

        val cur = pick(thisMonthStart, nextMonthStart)
        val prev = pick(prevMonthStart, thisMonthStart)
        return MonthStat(
            count = cur.size,
            totalMs = cur.sumOf { it.elapsedMs },
            volumeKg = cur.sumOf { volumeOf(it) },
            prevCount = prev.size,
            prevTotalMs = prev.sumOf { it.elapsedMs },
            prevVolumeKg = prev.sumOf { volumeOf(it) }
        )
    }

    /** 近 12 周热力图：7 行（周一..周日）× 12 列（从旧到新），值为当天训练毫秒。 */
    fun heatmap(sessions: List<Session>, now: Long = System.currentTimeMillis()): List<List<Long>> {
        val thisMonday = mondayOf(dateOf(now))
        val firstMonday = thisMonday.minusWeeks(11)
        val rows = MutableList(7) { MutableList(12) { 0L } }
        sessions.forEach { session ->
            val day = dateOf(session.startedAtMs)
            val weeks = ChronoUnit.WEEKS.between(firstMonday, mondayOf(day)).toInt()
            if (weeks in 0..11) {
                val row = day.dayOfWeek.value - 1
                rows[row][weeks] = rows[row][weeks] + session.elapsedMs
            }
        }
        return rows
    }

    /** 每周总容量，供数据页柱状图；最近的在最后。 */
    fun weeklyVolume(sessions: List<Session>, weeks: Int = 8, now: Long = System.currentTimeMillis()): List<Pair<String, Double>> {
        val thisMonday = mondayOf(dateOf(now))
        return (weeks - 1 downTo 0).map { back ->
            val start = thisMonday.minusWeeks(back.toLong())
            val end = start.plusDays(7)
            val volume = sessions.filter {
                val d = dateOf(it.startedAtMs)
                !d.isBefore(start) && d.isBefore(end)
            }.sumOf { volumeOf(it) }
            val label = "%d/%d".format(start.monthValue, start.dayOfMonth)
            label to volume
        }
    }

    /** 近 N 周每周由心率估算的消耗；缺档案/缺心率的训练按 0 计。 */
    fun weeklyKcal(
        sessions: List<Session>,
        profile: BodyProfile,
        records: List<BodyRecord>,
        weeks: Int = 8,
        now: Long = System.currentTimeMillis()
    ): List<Pair<String, Int>> {
        val thisMonday = mondayOf(dateOf(now))
        return (weeks - 1 downTo 0).map { back ->
            val start = thisMonday.minusWeeks(back.toLong())
            val end = start.plusDays(7)
            val kcal = sessions.filter {
                val d = dateOf(it.startedAtMs)
                !d.isBefore(start) && d.isBefore(end)
            }.sumOf { session ->
                Energy.estimate(session, profile, Energy.weightFor(session.startedAtMs, records))?.kcal ?: 0
            }
            val label = "%d/%d".format(start.monthValue, start.dayOfMonth)
            label to kcal
        }
    }

    /** 每个动作的最佳重量组与估算 1RM；实际重量优先，旧记录回退计划目标。 */
    fun prList(sessions: List<Session>): List<PrEntry> {
        data class Best(val exerciseId: String, val name: String, val weight: Double, val reps: Int, val date: Long, val e1rm: Double)

        val bests = mutableMapOf<String, Best>()
        sessions.forEach { session ->
            session.sets.forEach { set: SetRecord ->
                val weight = session.effectiveWeightKg(set)
                if (weight <= 0.0 || set.reps <= 0) return@forEach
                val e1rm = Session.estimate1Rm(weight, set.reps)
                val current = bests[set.exerciseId]
                if (current == null || e1rm > current.e1rm) {
                    bests[set.exerciseId] = Best(set.exerciseId, set.exerciseName, weight, set.reps, set.startMs, e1rm)
                }
            }
        }
        return bests.values
            .sortedByDescending { it.e1rm }
            .map { PrEntry(it.exerciseId, it.name, it.weight, it.reps, it.e1rm, it.date) }
    }

    fun formatShort(ms: Long): String {
        val totalSec = ms / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        return when {
            h > 0 && m > 0 -> "${h}h${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }

    fun formatLong(ms: Long): String {
        val totalSec = ms / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        return when {
            h > 0 -> "${h} 小时 ${m} 分"
            else -> "${m} 分钟"
        }
    }
}
