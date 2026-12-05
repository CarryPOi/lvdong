package com.lvdong.fit.core

/**
 * 标准蓝牙心率服务 Heart Rate Measurement (0x2A37) 解析。
 *
 * flags bit0: 0 -> uint8 BPM，1 -> uint16 BPM
 * flags bit1-2: 接触状态（0 不支持，1 未接触，2 接触）
 * flags bit3: 是否带能量消耗字段（uint16）
 * flags bit4: 是否带 RR 间期（uint16，单位 1/1024 秒）
 */
object HrParser {

    data class Reading(
        val bpm: Int,
        val contactDetected: Boolean? = null,
        val rrMs: Int? = null
    )

    fun parse(data: ByteArray?): Reading? {
        if (data == null || data.isEmpty()) return null
        val flags = data[0].toInt() and 0xFF
        val wide = (flags and 0x01) != 0
        var idx = 1
        val bpm: Int = if (wide) {
            if (data.size < 3) return null
            val v = (data[1].toInt() and 0xFF) or ((data[2].toInt() and 0xFF) shl 8)
            idx = 3
            v
        } else {
            if (data.size < 2) return null
            val v = data[1].toInt() and 0xFF
            idx = 2
            v
        }

        val contactBits = (flags shr 1) and 0x03
        val contact = when (contactBits) {
            0 -> null
            1 -> false
            2, 3 -> true
            else -> null
        }

        if ((flags and 0x08) != 0) idx += 2

        var rrMs: Int? = null
        if ((flags and 0x10) != 0 && data.size >= idx + 2) {
            val raw = (data[idx].toInt() and 0xFF) or ((data[idx + 1].toInt() and 0xFF) shl 8)
            if (raw > 0) rrMs = (raw * 1000) / 1024
        }

        if (bpm <= 0 || bpm > 300) return null
        return Reading(bpm = bpm, contactDetected = contact, rrMs = rrMs)
    }

    /** 5 点中位数平滑，用于抑制单点跳变。 */
    fun smooth(values: List<Int>): Int {
        if (values.isEmpty()) return 0
        if (values.size < 3) return values.average().toInt()
        val sorted = values.sorted()
        return sorted[sorted.size / 2]
    }
}
