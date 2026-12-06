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

/** 周计划中的一个时间段：星期 1=周一…7=周日，分钟从 0 点开始。 */
data class ScheduleEntry(
    val id: String,
    val dayOfWeek: Int,
    val startMinute: Int,
    val endMinute: Int,
    val planId: String
) {
    val dayLabel: String
        get() = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
            .getOrElse((dayOfWeek - 1).coerceIn(0, 6)) { "周一" }

    fun timeText(): String = "%02d:%02d–%02d:%02d".format(
        startMinute / 60, startMinute % 60, endMinute / 60, endMinute % 60
    )
}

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
    val rests: List<RestRecord> = emptyList()
) {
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

data class WatchNode(val id: String, val name: String)
