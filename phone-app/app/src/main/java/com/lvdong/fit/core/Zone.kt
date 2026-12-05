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
}
