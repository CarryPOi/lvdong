package com.lvdong.fit.core

import java.time.Instant
import java.time.ZoneId
import kotlin.math.min

/** 由心率与身体档案估算出的能量/强度指标。 */
data class EnergyEstimate(
    /** 估算消耗（千卡）。 */
    val kcal: Int,
    /** 各心率区间累计毫秒。 */
    val zoneMs: Map<Zone, Long>,
    /** Z2 及以上累计毫秒（有效训练）。 */
    val effectiveMs: Long
)

/**
 * 心率公式计算。卡路里采用 Keytel 等（2005）的心率—能量消耗方程：
 *   男：kcal/min = (-55.0969 + 0.6309×HR + 0.1988×体重 + 0.2017×年龄) / 4.184
 *   女：kcal/min = (-20.4022 + 0.4472×HR - 0.1263×体重 + 0.0740×年龄) / 4.184
 * 只适用于心率数据完整的训练；力量训练含休息时属于粗略估算。
 */
object Energy {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    /** 训练日之前最近的一条体重；没有更早的记录就用最新一条。 */
    fun weightFor(sessionStartedAtMs: Long, records: List<BodyRecord>): Double? {
        val valid = records.filter { it.weightKg > 0.0 }
        if (valid.isEmpty()) return null
        val before = valid.filter { it.dateMs <= sessionStartedAtMs }.maxByOrNull { it.dateMs }
        return (before ?: valid.maxByOrNull { it.dateMs })?.weightKg
    }

    fun ageAt(birthYear: Int, epochMs: Long): Int {
        if (birthYear <= 0) return 0
        val year = Instant.ofEpochMilli(epochMs).atZone(zone).year
        return (year - birthYear).coerceIn(0, 120)
    }

    fun kcalPerMinute(hr: Double, weightKg: Double, age: Int, female: Boolean): Double {
        val raw = if (female) {
            -20.4022 + 0.4472 * hr - 0.1263 * weightKg + 0.0740 * age
        } else {
            -55.0969 + 0.6309 * hr + 0.1988 * weightKg + 0.2017 * age
        }
        return (raw / 4.184).coerceAtLeast(0.0)
    }

    fun estimate(session: Session, profile: BodyProfile, weightKg: Double?): EnergyEstimate? {
        val weight = weightKg ?: return null
        if (weight <= 0.0) return null
        val age = ageAt(profile.birthYear, session.startedAtMs)
        if (age <= 0) return null
        val female = profile.sex == "female"

        val start = session.startedAtMs
        val end = session.endedAtMs ?: (session.hr.lastOrNull()?.tMs ?: start)
        if (end <= start) return null
        val samples = session.hr.filter { it.tMs in start..end }.sortedBy { it.tMs }
        if (samples.size < 2) return null

        val zoneMs = linkedMapOf<Zone, Long>()
        listOf(Zone.Z1, Zone.Z2, Zone.Z3, Zone.Z4, Zone.Z5).forEach { zoneMs[it] = 0L }
        val maxHr = session.maxHr.coerceAtLeast(1)

        var kcal = 0.0
        var covered = 0L
        for (i in 1 until samples.size) {
            val prev = samples[i - 1]
            val current = samples[i]
            val rawDt = current.tMs - prev.tMs
            if (rawDt <= 0) continue
            // 单段最多按 60 秒算，避免异常大间隔把热量拉高
            val dt = min(rawDt, 60_000L)
            val hr = (prev.bpm + current.bpm) / 2.0
            kcal += kcalPerMinute(hr, weight, age, female) * (dt / 60_000.0)
            covered += dt
            val z = Zone.of(hr.toInt(), maxHr)
            if (z != Zone.REST) zoneMs[z] = (zoneMs[z] ?: 0L) + dt
        }

        val leftover = (end - start - covered).coerceAtLeast(0L)
        if (leftover > 0L) {
            val avgHr = samples.sumOf { it.bpm }.toDouble() / samples.size
            kcal += kcalPerMinute(avgHr, weight, age, female) * (leftover / 60_000.0)
        }

        val effective = listOf(Zone.Z2, Zone.Z3, Zone.Z4, Zone.Z5).sumOf { zoneMs[it] ?: 0L }
        return EnergyEstimate(kcal = kcal.toInt(), zoneMs = zoneMs, effectiveMs = effective)
    }
}
