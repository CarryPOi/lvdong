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
    val reps: Int = 0
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

/** 已落盘的一次完整训练。 */
data class Session(
    val id: String,
    val startedAtMs: Long,
    val endedAtMs: Long?,
    val elapsedMs: Long,
    val maxHr: Int,
    val exerciseOrder: List<Exercise>,
    val sets: List<SetRecord>,
    val hr: List<HrSample>,
    val note: String = ""
) {
    val avgHr: Int
        get() = if (hr.isEmpty()) 0 else hr.sumOf { it.bpm } / hr.size

    val peakHr: Int
        get() = hr.maxOfOrNull { it.bpm } ?: 0

    val minHr: Int
        get() = hr.minOfOrNull { it.bpm } ?: 0

    val exerciseCount: Int
        get() = sets.map { it.exerciseId }.distinct().size

    /** 按动作聚合：组数、次数合计、平均心率。 */
    fun byExercise(): List<ExerciseAgg> {
        val groups = sets.groupBy { it.exerciseId }
        return groups.map { (id, list) ->
            ExerciseAgg(
                exerciseId = id,
                exerciseName = list.first().exerciseName,
                sets = list.size,
                reps = list.sumOf { it.reps },
                avgHr = if (list.isEmpty()) 0 else list.sumOf { it.avgHr } / list.size,
                maxHr = list.maxOfOrNull { it.maxHr } ?: 0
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
    val maxHr: Int
)

data class SessionSummary(
    val sessionId: String,
    val durationMs: Long,
    val avgHr: Int,
    val maxHr: Int,
    val sets: Int,
    val exerciseCount: Int
)

data class WatchNode(val id: String, val name: String)
