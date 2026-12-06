package com.lvdong.fit.core

/** 身体档案：一次性填写的静态信息。 */
data class BodyProfile(
    val heightCm: Double = 0.0,
    val birthYear: Int = 0,
    /** male / female */
    val sex: String = "male",
    /** 1.2 / 1.375 / 1.55 / 1.725 */
    val activityFactor: Double = 1.375,
    val goalWeightKg: Double = 0.0,
    /** 每周训练次数目标；0 表示未设置。 */
    val weeklyGoal: Int = 0,
    val updatedAtMs: Long = 0L
) {
    val isComplete: Boolean get() = heightCm > 0.0 && birthYear > 0
}

/** 一次身体数据记录（体重 / 体脂 / 围度）。 */
data class BodyRecord(
    val id: String,
    val dateMs: Long,
    val weightKg: Double = 0.0,
    val bodyFatPct: Double = 0.0,
    val waistCm: Double = 0.0,
    val chestCm: Double = 0.0,
    val armCm: Double = 0.0,
    val thighCm: Double = 0.0,
    val hipCm: Double = 0.0,
    val note: String = ""
) {
    val hasAnyValue: Boolean
        get() = weightKg > 0 || bodyFatPct > 0 || waistCm > 0 || chestCm > 0 ||
            armCm > 0 || thighCm > 0 || hipCm > 0
}

/** 身体数据 store 的落盘结构。 */
data class BodyData(
    val profile: BodyProfile = BodyProfile(),
    val records: List<BodyRecord> = emptyList()
)

/** 派生指标的纯函数；App 负责算好，AI 只做解释。 */
object BodyMetrics {

    /** BMI = kg / m²；缺数据返回 0。 */
    fun bmi(heightCm: Double, weightKg: Double): Double {
        if (heightCm <= 0.0 || weightKg <= 0.0) return 0.0
        val m = heightCm / 100.0
        return weightKg / (m * m)
    }

    /** 中国成人 BMI 分档。 */
    fun bmiLabel(bmi: Double): String = when {
        bmi <= 0.0 -> "—"
        bmi < 18.5 -> "偏瘦"
        bmi < 24.0 -> "正常"
        bmi < 28.0 -> "超重"
        else -> "肥胖"
    }

    /** Mifflin-St Jeor 基础代谢；缺数据返回 0。 */
    fun bmr(profile: BodyProfile, weightKg: Double, age: Int): Double {
        if (weightKg <= 0.0 || age <= 0 || profile.heightCm <= 0.0) return 0.0
        val base = 10.0 * weightKg + 6.25 * profile.heightCm - 5.0 * age
        return if (profile.sex == "female") base - 161.0 else base + 5.0
    }

    fun tdee(bmr: Double, activityFactor: Double): Double =
        if (bmr <= 0.0) 0.0 else bmr * activityFactor.coerceIn(1.0, 2.2)

    fun ageOf(birthYear: Int, nowYear: Int): Int {
        if (birthYear <= 0) return 0
        return (nowYear - birthYear).coerceIn(0, 120)
    }

    /** 按日期升序返回，附带 7 日均值；用于体重曲线。 */
    fun rollingAverage(records: List<BodyRecord>, window: Int = 7): List<Pair<Long, Double>> {
        val points = records
            .filter { it.weightKg > 0 }
            .sortedBy { it.dateMs }
        return points.mapIndexed { index, record ->
            val from = (index - window + 1).coerceAtLeast(0)
            val slice = points.subList(from, index + 1)
            record.dateMs to slice.sumOf { it.weightKg } / slice.size
        }
    }

    /** 首末体重变化（kg）；不足两条返回 0。 */
    fun weightDelta(points: List<Pair<Long, Double>>): Double {
        if (points.size < 2) return 0.0
        return points.last().second - points.first().second
    }
}
