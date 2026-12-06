package com.lvdong.fit.data

import android.content.Context
import com.google.gson.GsonBuilder
import com.lvdong.fit.core.BodyData
import com.lvdong.fit.core.BodyProfile
import com.lvdong.fit.core.BodyRecord
import java.io.File

/** 身体档案 + 体重/围度记录：body.json，原子写入。 */
class BodyStore(context: Context) {

    private val file = File(context.filesDir, "body.json")
    private val gson = GsonBuilder().serializeNulls().create()

    fun load(): BodyData {
        if (!file.exists()) return BodyData()
        return try {
            val data = gson.fromJson(file.readText(Charsets.UTF_8), BodyData::class.java)
            if (data == null) BodyData() else normalize(data)
        } catch (e: Exception) {
            BodyData()
        }
    }

    /** 兼容旧版本/手工改坏的文件：夹紧数值、丢掉非法记录。 */
    @Suppress("SENSELESS_COMPARISON")
    private fun normalize(data: BodyData): BodyData {
        val raw = data.profile ?: BodyProfile()
        val profile = raw.copy(
            heightCm = raw.heightCm.coerceIn(0.0, 260.0),
            birthYear = if (raw.birthYear in 1900..2100) raw.birthYear else 0,
            activityFactor = if (raw.activityFactor in 1.0..2.2) raw.activityFactor else 1.375,
            goalWeightKg = raw.goalWeightKg.coerceIn(0.0, 400.0),
            weeklyGoal = raw.weeklyGoal.coerceIn(0, 7)
        )
        val records = (data.records ?: emptyList())
            .filter { it.dateMs > 0 && it.hasAnyValue }
            .map { r ->
                r.copy(
                    weightKg = r.weightKg.coerceIn(0.0, 400.0),
                    bodyFatPct = r.bodyFatPct.coerceIn(0.0, 75.0),
                    waistCm = r.waistCm.coerceIn(0.0, 250.0),
                    chestCm = r.chestCm.coerceIn(0.0, 250.0),
                    armCm = r.armCm.coerceIn(0.0, 250.0),
                    thighCm = r.thighCm.coerceIn(0.0, 250.0),
                    hipCm = r.hipCm.coerceIn(0.0, 250.0)
                )
            }
            .sortedByDescending { it.dateMs }
        return BodyData(profile, records)
    }

    fun save(data: BodyData) {
        val safe = normalize(data)
        val tmp = File(file.parentFile, "body.json.tmp")
        val json = gson.toJson(safe)
        tmp.writeText(json, Charsets.UTF_8)
        if (file.exists()) file.delete()
        if (!tmp.renameTo(file)) {
            file.writeText(json, Charsets.UTF_8)
            tmp.delete()
        }
    }
}
