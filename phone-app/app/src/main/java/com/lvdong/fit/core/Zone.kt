package com.lvdong.fit.core

/**
 * 心率区间。百分比基于最大心率（默认 190，可在设置里按年龄用 Tanaka 公式 208-0.7*age 估算）。
 * 颜色用 ARGB Long，UI 层转 Compose Color。
 */
enum class Zone(
    val label: String,
    val colorArgb: Long,
    val minPct: Float,
    val maxPct: Float
) {
    REST("待机", 0xFF475569, 0f, 0f),
    Z1("热身", 0xFF38BDF8, 0.50f, 0.60f),
    Z2("燃脂", 0xFF22C55E, 0.60f, 0.70f),
    Z3("有氧", 0xFFFACC15, 0.70f, 0.80f),
    Z4("无氧", 0xFFF97316, 0.80f, 0.90f),
    Z5("极限", 0xFFEF4444, 0.90f, 1.10f);

    companion object {
        /** 按当前心率与最大心率求区间；无有效数据返回 REST。 */
        fun of(bpm: Int, maxHr: Int): Zone {
            if (bpm <= 0 || maxHr <= 0) return REST
            val pct = bpm.toFloat() / maxHr.toFloat()
            return when {
                pct < 0.60f -> Z1
                pct < 0.70f -> Z2
                pct < 0.80f -> Z3
                pct < 0.90f -> Z4
                else -> Z5
            }
        }

        /** 统计各区间采样数（用于分布图）。 */
        fun distribution(samples: List<HrSample>, maxHr: Int): Map<Zone, Int> {
            val map = linkedMapOf<Zone, Int>()
            for (z in listOf(Z1, Z2, Z3, Z4, Z5)) map[z] = 0
            for (s in samples) {
                val z = of(s.bpm, maxHr)
                if (z != REST) map[z] = (map[z] ?: 0) + 1
            }
            return map
        }
    }

    /** 该区间对应的 BPM 范围；与 [of] 的边界严格一致（左闭右开）。 */
    fun bpmRange(maxHr: Int): IntRange {
        if (maxHr <= 0 || this == REST) return IntRange.EMPTY
        // minPct/maxPct 是 Float，直接乘会带浮点误差（0.6f*190≈114.000004），
        // 先还原成整数百分比再算，边界才和 Zone.of 一致。
        val minPercent = kotlin.math.round(minPct * 100).toInt()
        val maxPercent = kotlin.math.round(maxPct * 100).toInt()
        val lo = kotlin.math.ceil(minPercent * maxHr / 100.0).toInt().coerceAtLeast(0)
        val hiExclusive = kotlin.math.ceil(maxPercent * maxHr / 100.0).toInt()
        val hi = (hiExclusive - 1).coerceAtMost(maxHr)
        return if (hi < lo) lo..lo else lo..hi
    }

    fun rangeText(maxHr: Int): String {
        val range = bpmRange(maxHr)
        if (range.isEmpty()) return "—"
        return "${range.first}–${range.last} BPM"
    }
}
