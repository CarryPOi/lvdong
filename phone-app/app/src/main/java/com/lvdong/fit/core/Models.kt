package com.lvdong.fit.core

/** 训练动作（可增删，默认内置一套力量训练动作）。 */
data class Exercise(val id: String, val name: String) {
    companion object {
        val DEFAULT: List<Exercise> = listOf(
            Exercise("squat", "深蹲"),
            Exercise("bench", "卧推"),
            Exercise("deadlift", "硬拉"),
            Exercise("pullup", "引体向上"),
            Exercise("row", "划船"),
            Exercise("press", "肩推"),
            Exercise("curl", "弯举"),
            Exercise("plank", "平板支撑"),
            Exercise("run", "跑步")
        )
    }
}

/** 计划里的一组目标。reps/weightKg/durationSec 至少一个非 0。 */
data class PlanSet(
    val reps: Int = 0,
    val weightKg: Double = 0.0,
    val durationSec: Int = 0
) {
    fun targetText(): String {
        if (durationSec > 0) return "${durationSec}s"
        if (reps > 0 && weightKg > 0) return "${reps}次 · ${trimKg(weightKg)}kg"
        if (reps > 0) return "${reps}次"
        if (weightKg > 0) return "${trimKg(weightKg)}kg"
        return "自由组"
    }

    private fun trimKg(v: Double): String =
        if (v % 1.0 == 0.0) v.toInt().toString() else String.format("%.1f", v)
}

/** 计划里的一个动作：若干组 + 该动作的休息覆盖（0 表示继承默认）。 */
data class PlanExercise(
    val exerciseId: String,
    val name: String,
    val restSeconds: Int = 0,
    val sets: List<PlanSet> = emptyList()
)

/** 一套训练计划。 */
data class Plan(
    val id: String,
    val name: String,
    val defaultRestSeconds: Int = 90,
    val exercises: List<PlanExercise> = emptyList()
) {
    val totalSets: Int get() = exercises.sumOf { it.sets.size }
    val totalExercises: Int get() = exercises.size
}

/**
 * 周计划中的一个时间段：星期 1=周一…7=周日，分钟从 0 点开始。
 * 开始/结束均可留空：只有开始表示"该时间之后"，只有结束表示"该时间之前"，
 * 都为空表示当天不限时间。
 */
data class ScheduleEntry(
    val id: String,
    val dayOfWeek: Int,
    val startMinute: Int? = null,
    val endMinute: Int? = null,
    val planId: String
) {
    val dayLabel: String
        get() = ScheduleRules.DAY_LABELS.getOrElse((dayOfWeek - 1).coerceIn(0, 6)) { "周一" }

    /** 列表展示用：07:00–08:30 / 07:00 起 / 至 08:30 / 不限时间。 */
    fun timeText(): String {
        val s = startMinute
        val e = endMinute
        return when {
            s != null && e != null -> "${ScheduleRules.clock(s)}–${ScheduleRules.clock(e)}"
            s != null -> "${ScheduleRules.clock(s)} 起"
            e != null -> "至 ${ScheduleRules.clock(e)}"
            else -> "不限时间"
        }
    }

    /** 当前时刻是否处在该时段内。两个时间都为空时不算"进行中"。 */
    fun isActiveAt(minuteOfDay: Int): Boolean {
        val s = startMinute ?: return endMinute != null && minuteOfDay < endMinute
        val e = endMinute ?: return minuteOfDay >= s
        return minuteOfDay >= s && minuteOfDay < e
    }

    /** 排序键：无开始时间的排在当天最后。 */
    val sortKey: Int get() = startMinute ?: Int.MAX_VALUE
}

/** AI 生成的排期草稿（保存前由用户勾选）。 */
data class ScheduleDraft(
    val dayOfWeek: Int,
    val startMinute: Int? = null,
    val endMinute: Int? = null
)

/** 一次心率采样，tMs 为 epoch 毫秒。 */
data class HrSample(val tMs: Long, val bpm: Int)

/** 一组训练记录。startMs/endMs 为 epoch 毫秒，avgHr/maxHr 取自该区间采样。 */
data class SetRecord(
    val index: Int,
    val exerciseId: String,
    val exerciseName: String,
    val startMs: Long,
    val endMs: Long,
    val avgHr: Int,
    val maxHr: Int,
    val reps: Int = 0,
    /** 实际使用的重量；旧记录为 0，统计时回退 [targetWeightKg]。 */
    val weightKg: Double = 0.0,
    val restBeforeMs: Long = 0,
    val planned: Boolean = false,
    val planSetIndex: Int = -1,
    val targetReps: Int = 0,
    val targetWeightKg: Double = 0.0,
    val targetDurationSec: Int = 0
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

/** 组间休息记录。 */
data class RestRecord(
    val afterSetId: String,
    val startMs: Long,
    val endMs: Long,
    val plannedMs: Long,
    val skipped: Boolean = false
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

/** 已落盘的一次完整训练。elapsedMs 为总时长（含休息、不含暂停）。 */
data class Session(
    val id: String,
    val startedAtMs: Long,
    val endedAtMs: Long?,
    val elapsedMs: Long,
    val maxHr: Int,
    val exerciseOrder: List<Exercise>,
    val sets: List<SetRecord>,
    val hr: List<HrSample>,
    val note: String = "",
    val planId: String = "",
    val planName: String = "",
    val planSets: Int = 0,
    val activeMs: Long = 0,
    val restMs: Long = 0,
    val rests: List<RestRecord> = emptyList(),
    /** 上次 AI 分析结果；空表示还没分析过。 */
    val aiAnalysis: String = "",
    val aiAnalysisAtMs: Long = 0L
) {
    /** 实际重量优先，缺失时回退计划目标重量。 */
    fun effectiveWeightKg(set: SetRecord): Double =
        if (set.weightKg > 0) set.weightKg else set.targetWeightKg

    /** 训练容量：Σ 次数 × 重量（kg）。没有重量数据的记录返回 0。 */
    val totalVolumeKg: Double
        get() = sets.sumOf { it.reps.toDouble() * effectiveWeightKg(it) }

    /** 是否有任何可用的重量数据。 */
    val hasWeightData: Boolean
        get() = sets.any { effectiveWeightKg(it) > 0.0 && it.reps > 0 }

    val avgHr: Int
        get() = if (hr.isEmpty()) 0 else hr.sumOf { it.bpm } / hr.size

    val peakHr: Int
        get() = hr.maxOfOrNull { it.bpm } ?: 0

    val minHr: Int
        get() = hr.minOfOrNull { it.bpm } ?: 0

    val exerciseCount: Int
        get() = sets.map { it.exerciseId }.distinct().size

    val completedPlannedSets: Int
        get() = sets.count { it.planned }

    /** 按动作聚合：组数、次数合计、墙钟/纯做组时长、平均心率。 */
    fun byExercise(): List<ExerciseAgg> {
        val groups = sets.groupBy { it.exerciseId }
        return groups.map { (id, list) ->
            val first = list.minOf { it.startMs }
            val last = list.maxOf { it.endMs }
            ExerciseAgg(
                exerciseId = id,
                exerciseName = list.first().exerciseName,
                sets = list.size,
                reps = list.sumOf { it.reps },
                avgHr = if (list.isEmpty()) 0 else list.sumOf { it.avgHr } / list.size,
                maxHr = list.maxOfOrNull { it.maxHr } ?: 0,
                wallMs = (last - first).coerceAtLeast(0L),
                activeMs = list.sumOf { it.durationMs }
            )
        }
    }

    companion object {
        /** Epley 估算 1RM：w × (1 + reps / 30)。 */
        fun estimate1Rm(weightKg: Double, reps: Int): Double {
            if (weightKg <= 0.0 || reps <= 0) return 0.0
            return weightKg * (1.0 + reps / 30.0)
        }
    }

    /** 该组之后的休息记录（Engine 写入的 afterSetId 固定为 "set-${index}"）。 */
    fun restAfter(setIndex: Int): RestRecord? =
        rests.lastOrNull { it.afterSetId == "set-$setIndex" }
}

data class ExerciseAgg(
    val exerciseId: String,
    val exerciseName: String,
    val sets: Int,
    val reps: Int,
    val avgHr: Int,
    val maxHr: Int,
    val wallMs: Long = 0,
    val activeMs: Long = 0
)

data class SessionSummary(
    val sessionId: String,
    val durationMs: Long,
    val avgHr: Int,
    val maxHr: Int,
    val sets: Int,
    val exerciseCount: Int,
    val planName: String = "",
    val activeMs: Long = 0,
    val restMs: Long = 0,
    val planSets: Int = 0
)
