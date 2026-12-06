package com.lvdong.fit.ai

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.lvdong.fit.core.BodyProfile
import com.lvdong.fit.core.BodyMetrics
import com.lvdong.fit.core.BodyRecord
import com.lvdong.fit.core.Exercise
import com.lvdong.fit.core.ScheduleEntry
import com.lvdong.fit.core.Session
import com.lvdong.fit.data.Stats
import java.time.Instant
import java.time.LocalDate

/**
 * 生成本机数据快照（<user_data> 内容）。
 * 只放聚合值：不包含原始心率采样、设备地址、手环 ID、API Key、身体记录备注。
 * 总量控制在 2KB 内，超出时先删近期训练尾部、再删早期周数据。
 */
object CoachContext {

    private const val MAX_BYTES = 2048

    fun snapshot(
        sessions: List<Session>,
        profile: BodyProfile,
        records: List<BodyRecord>,
        exercises: List<Exercise>,
        schedules: List<ScheduleEntry>,
        focusSessionId: String? = null,
        now: Long = System.currentTimeMillis()
    ): String {
        val root = JsonObject()

        if (profile.isComplete) {
            root.add("profile", JsonObject().apply {
                addProperty("height_cm", round1(profile.heightCm))
                addProperty("age", BodyMetrics.ageOf(profile.birthYear, LocalDate.now().year))
                addProperty("sex", profile.sex)
                addProperty("activity", profile.activityFactor)
                if (profile.goalWeightKg > 0) addProperty("goal_weight_kg", round1(profile.goalWeightKg))
                if (profile.weeklyGoal > 0) addProperty("weekly_target", profile.weeklyGoal)
            })
        }

        latestBody(profile, records)?.let { root.add("latest_body", it) }
        bodyTrend(records)?.let { root.add("body_trend_30d", it) }

        root.add("training_8w", JsonArray().apply {
            Stats.weeklyVolume(sessions, 8, now).forEachIndexed { index, (label, volume) ->
                val entry = JsonObject()
                entry.addProperty("week", "W-${7 - index}")
                entry.addProperty("volume_kg", volume.toInt())
                add(entry)
            }
        })

        val prs = Stats.prList(sessions).take(5)
        if (prs.isNotEmpty()) {
            root.add("pr", JsonArray().apply {
                prs.forEach { pr ->
                    add(JsonObject().apply {
                        addProperty("exercise", pr.name)
                        addProperty("best", "${trim(pr.bestWeightKg)}kg×${pr.bestReps}")
                        addProperty("e1rm", round1(pr.estimated1RmKg))
                        addProperty("date", dayLabel(pr.dateMs))
                    })
                }
            })
        }

        if (exercises.isNotEmpty()) {
            root.add("available_exercises", JsonArray().apply {
                exercises.take(30).forEach { add(it.name) }
            })
        }

        if (schedules.isNotEmpty()) {
            root.add("existing_schedule", JsonArray().apply {
                schedules.take(14).forEach { entry ->
                    add(JsonObject().apply {
                        addProperty("day", entry.dayOfWeek)
                        entry.startMinute?.let { addProperty("start", fmtClock(it)) }
                        entry.endMinute?.let { addProperty("end", fmtClock(it)) }
                    })
                }
            })
        }

        val focus = focusSessionId?.let { id -> sessions.firstOrNull { it.id == id } }
        if (focus != null) {
            root.add("session_under_review", sessionObject(focus))
        }

        val recent = sessions.sortedByDescending { it.startedAtMs }
            .filter { it.id != focusSessionId }
            .take(6)
        if (recent.isNotEmpty()) {
            root.add("recent_sessions", JsonArray().apply { recent.forEach { add(sessionObject(it)) } })
        }

        return fit(root)
    }

    private fun sessionObject(session: Session): JsonObject = JsonObject().apply {
        addProperty("date", dayLabel(session.startedAtMs))
        addProperty("plan", session.planName.ifBlank { "自由训练" })
        addProperty("minutes", (session.elapsedMs / 60_000L).toInt())
        addProperty("sets", session.sets.size)
        if (session.hasWeightData) addProperty("volume_kg", session.totalVolumeKg.toInt())
        if (session.avgHr > 0) addProperty("avg_hr", session.avgHr)
        if (session.peakHr > 0) addProperty("max_hr", session.peakHr)
        if (session.planSets > 0) addProperty("completion", "${session.sets.size}/${session.planSets}")
        if (session.activeMs > 0) addProperty("active_min", (session.activeMs / 60_000L).toInt())
        if (session.restMs > 0) addProperty("rest_min", (session.restMs / 60_000L).toInt())
    }

    private fun latestBody(profile: BodyProfile, records: List<BodyRecord>): JsonObject? {
        val latest = records.filter { it.weightKg > 0 }.maxByOrNull { it.dateMs } ?: return null
        val age = BodyMetrics.ageOf(profile.birthYear, LocalDate.now().year)
        return JsonObject().apply {
            addProperty("date", dayLabel(latest.dateMs))
            addProperty("weight_kg", round1(latest.weightKg))
            if (latest.bodyFatPct > 0) addProperty("body_fat_pct", round1(latest.bodyFatPct))
            if (latest.waistCm > 0) addProperty("waist_cm", round1(latest.waistCm))
            val bmi = BodyMetrics.bmi(profile.heightCm, latest.weightKg)
            if (bmi > 0) addProperty("bmi", round1(bmi))
            val bmr = BodyMetrics.bmr(profile, latest.weightKg, age)
            if (bmr > 0) {
                addProperty("bmr_kcal", bmr.toInt())
                addProperty("tdee_kcal", BodyMetrics.tdee(bmr, profile.activityFactor).toInt())
            }
        }
    }

    private fun bodyTrend(records: List<BodyRecord>): JsonObject? {
        val points = BodyMetrics.rollingAverage(records)
        if (points.size < 2) return null
        val cutoff = System.currentTimeMillis() - 30L * 24 * 3600 * 1000
        val window = points.filter { it.first >= cutoff }
        val effective = if (window.size >= 2) window else points
        val weekly = mutableListOf<Double>()
        var index = effective.size - 1
        while (index >= 0 && weekly.size < 5) {
            weekly.add(0, round1(effective[index].second))
            index -= 7
        }
        return JsonObject().apply {
            addProperty("weight_start", round1(effective.first().second))
            addProperty("weight_now", round1(effective.last().second))
            addProperty("delta_kg", round1(effective.last().second - effective.first().second))
            add("weekly_avg", JsonArray().apply { weekly.forEach { add(it) } })
        }
    }

    /** 超长时逐步裁剪，保证不超过 2KB。 */
    private fun fit(root: JsonObject): String {
        var text = root.toString()
        if (text.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) return text

        root.getAsJsonArray("recent_sessions")?.let { array ->
            while (array.size() > 2 && text.toByteArray(Charsets.UTF_8).size > MAX_BYTES) {
                array.remove(array.size() - 1)
                text = root.toString()
            }
        }
        if (text.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) return text

        root.getAsJsonArray("training_8w")?.let { array ->
            while (array.size() > 2 && text.toByteArray(Charsets.UTF_8).size > MAX_BYTES) {
                array.remove(0)
                text = root.toString()
            }
        }
        return text
    }

    private fun fmtClock(minute: Int): String = "%02d:%02d".format(minute / 60, minute % 60)

    private fun dayLabel(ms: Long): String {
        val date = Instant.ofEpochMilli(ms).atZone(Stats.zone).toLocalDate()
        return "%04d-%02d-%02d".format(date.year, date.monthValue, date.dayOfMonth)
    }

    private fun round1(value: Double): Double = Math.round(value * 10.0) / 10.0

    private fun trim(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString() else String.format("%.1f", value)
}
