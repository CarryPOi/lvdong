package com.lvdong.fit.ui

import com.lvdong.fit.core.HrSample

/**
 * 图表坐标换算（纯函数，便于单测）。
 * 心率采样可能早于训练开始（点开始计划后、点开始本组前已在采样），
 * 也可能低于 60 BPM，所以时间轴要覆盖采样范围，比例必须夹在 0..1 内。
 */
object ChartMath {

    /** 返回覆盖 [startedAtMs]..[endedAtMs] 与全部采样点的时间范围。 */
    fun chartRange(startedAtMs: Long, endedAtMs: Long?, samples: List<HrSample>): Pair<Long, Long> {
        var start = startedAtMs
        var end = endedAtMs ?: (samples.lastOrNull()?.tMs ?: startedAtMs + 1)
        samples.forEach { sample ->
            if (sample.tMs < start) start = sample.tMs
            if (sample.tMs > end) end = sample.tMs
        }
        if (end <= start) end = start + 1
        return start to end
    }

    /** 时间 → 0..1，越界自动夹紧。 */
    fun xFraction(tMs: Long, startMs: Long, endMs: Long): Float {
        val span = (endMs - startMs).coerceAtLeast(1L)
        return ((tMs - startMs).toDouble() / span).coerceIn(0.0, 1.0).toFloat()
    }

    /** 数值 → 0..1（0 表示底部，1 表示顶部），越界自动夹紧。 */
    fun yFraction(value: Float, min: Float, max: Float): Float {
        val span = max - min
        if (span <= 0f) return 0f
        return ((value - min) / span).coerceIn(0f, 1f)
    }
}
