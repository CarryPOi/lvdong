package com.lvdong.fit.data

/** 休息提醒的强度参数（纯数据，便于单测）。 */
data class RestAlertPattern(
    val beeps: Int,
    val beepMs: Int,
    val gapMs: Int,
    /** >0 表示第一轮结束后停顿再补一轮。 */
    val secondBurst: Int,
    val pauseBeforeSecondMs: Long,
    val vibration: LongArray
)

object RestAlerts {

    const val STRENGTH_STANDARD = "standard"
    const val STRENGTH_STRONG = "strong"

    fun pattern(strength: String): RestAlertPattern = when (strength) {
        STRENGTH_STRONG -> RestAlertPattern(
            beeps = 5,
            beepMs = 260,
            gapMs = 180,
            secondBurst = 3,
            pauseBeforeSecondMs = 1_200L,
            vibration = longArrayOf(0L, 400L, 200L, 400L, 200L, 800L, 250L, 800L)
        )

        else -> RestAlertPattern(
            beeps = 3,
            beepMs = 260,
            gapMs = 180,
            secondBurst = 0,
            pauseBeforeSecondMs = 0L,
            vibration = longArrayOf(0L, 300L, 150L, 300L, 150L, 600L)
        )
    }

    fun isStrong(strength: String): Boolean = strength == STRENGTH_STRONG
}
