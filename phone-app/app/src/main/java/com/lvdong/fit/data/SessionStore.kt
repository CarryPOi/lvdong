package com.lvdong.fit.data

import android.content.Context
import com.google.gson.GsonBuilder
import com.lvdong.fit.core.Exercise
import com.lvdong.fit.core.Plan
import com.lvdong.fit.core.PlanExercise
import com.lvdong.fit.core.PlanSet
import com.lvdong.fit.core.Session
import com.lvdong.fit.core.ScheduleEntry
import com.lvdong.fit.core.ScheduleRules
import java.io.File

/** 训练记录存储：一次训练一个 JSON 文件，写入用临时文件 + rename 保证原子性。 */
class SessionStore(context: Context) {

    private val dir = File(context.filesDir, "sessions").apply { mkdirs() }
    private val gson = GsonBuilder().serializeNulls().create()

    fun save(session: Session) {
        val target = File(dir, "${session.id}.json")
        val tmp = File(dir, "${session.id}.json.tmp")
        tmp.writeText(gson.toJson(session), Charsets.UTF_8)
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            target.writeText(gson.toJson(session), Charsets.UTF_8)
            tmp.delete()
        }
    }

    fun loadAll(): List<Session> {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return emptyList()
        return files.mapNotNull { f ->
            try {
                val s = gson.fromJson(f.readText(Charsets.UTF_8), Session::class.java)
                if (s == null) null else normalize(s)
            } catch (e: Exception) {
                null
            }
        }.sortedByDescending { it.startedAtMs }
    }

    /** 兼容旧版本 JSON：缺失的新字段会被 Gson 置为 null，这里补回默认值。 */
    private fun normalize(s: Session): Session = s.copy(
        note = s.note ?: "",
        planId = s.planId ?: "",
        planName = s.planName ?: "",
        exerciseOrder = s.exerciseOrder ?: emptyList(),
        sets = s.sets ?: emptyList(),
        hr = s.hr ?: emptyList(),
        rests = s.rests ?: emptyList(),
        aiAnalysis = s.aiAnalysis ?: "",
        aiAnalysisAtMs = s.aiAnalysisAtMs
    )

    fun delete(id: String) {
        File(dir, "$id.json").delete()
    }

    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }
}

/** 训练计划存储：plans.json，首次启动写入默认计划。 */
class PlanStore(context: Context) {

    private val file = File(context.filesDir, "plans.json")
    private val gson = GsonBuilder().create()

    fun load(): List<Plan> {
        if (!file.exists()) {
            val defaults = defaultPlans()
            save(defaults)
            return defaults
        }
        return try {
            val arr = gson.fromJson(file.readText(Charsets.UTF_8), Array<Plan>::class.java)?.toList()
            if (arr.isNullOrEmpty()) defaultPlans() else arr
        } catch (e: Exception) {
            defaultPlans()
        }
    }

    fun save(plans: List<Plan>) {
        val safe = if (plans.isEmpty()) defaultPlans() else plans
        val tmp = File(file.parentFile, "plans.json.tmp")
        tmp.writeText(gson.toJson(safe), Charsets.UTF_8)
        if (file.exists()) file.delete()
        if (!tmp.renameTo(file)) {
            file.writeText(gson.toJson(safe), Charsets.UTF_8)
            tmp.delete()
        }
    }

    fun defaultPlans(): List<Plan> = listOf(
        Plan(
            id = "default",
            name = "默认训练",
            defaultRestSeconds = 90,
            exercises = listOf(
                PlanExercise(
                    "squat", "深蹲",
                    sets = listOf(PlanSet(10, 60.0), PlanSet(10, 60.0), PlanSet(10, 60.0))
                ),
                PlanExercise(
                    "bench", "卧推",
                    sets = listOf(PlanSet(8, 50.0), PlanSet(8, 50.0), PlanSet(8, 50.0))
                )
            )
        )
    )
}

/** 每周训练安排：schedules.json。 */
class ScheduleStore(context: Context) {

    private val file = File(context.filesDir, "schedules.json")
    private val gson = GsonBuilder().create()

    fun load(): List<ScheduleEntry> {
        if (!file.exists()) return emptyList()
        return try {
            val arr = gson.fromJson(file.readText(Charsets.UTF_8), Array<ScheduleEntry>::class.java)
                ?.toList() ?: emptyList()
            ScheduleRules.normalize(arr)
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(entries: List<ScheduleEntry>) {
        val tmp = File(file.parentFile, "schedules.json.tmp")
        tmp.writeText(gson.toJson(entries), Charsets.UTF_8)
        if (file.exists()) file.delete()
        if (!tmp.renameTo(file)) {
            file.writeText(gson.toJson(entries), Charsets.UTF_8)
            tmp.delete()
        }
    }
}

/** 轻量设置项。 */
class Settings(context: Context) {

    private val sp = context.getSharedPreferences("lvdong_settings", Context.MODE_PRIVATE)
    private val gson = GsonBuilder().create()

    var maxHr: Int
        get() = sp.getInt("max_hr", 190)
        set(value) = sp.edit().putInt("max_hr", value.coerceIn(120, 230)).apply()

    var restSeconds: Int
        get() = sp.getInt("rest_seconds", 90)
        set(value) = sp.edit().putInt("rest_seconds", value.coerceIn(10, 600)).apply()

    var restVibrate: Boolean
        get() = sp.getBoolean("rest_vibrate", true)
        set(value) = sp.edit().putBoolean("rest_vibrate", value).apply()

    var restSound: Boolean
        get() = sp.getBoolean("rest_sound", true)
        set(value) = sp.edit().putBoolean("rest_sound", value).apply()

    /** beep / chime / double */
    var restTone: String
        get() = sp.getString("rest_tone", "beep") ?: "beep"
        set(value) = sp.edit().putString("rest_tone", value).apply()

    /** standard / strong */
    var restAlertStrength: String
        get() = sp.getString("rest_alert_strength", "standard") ?: "standard"
        set(value) = sp.edit().putString("rest_alert_strength", value).apply()

    /** 休息结束前 3 秒是否预告。 */
    var restCountdown: Boolean
        get() = sp.getBoolean("rest_countdown", false)
        set(value) = sp.edit().putBoolean("rest_countdown", value).apply()

    var lastDeviceAddress: String?
        get() = sp.getString("last_device", null)
        set(value) = sp.edit().putString("last_device", value).apply()

    var lastDeviceName: String
        get() = sp.getString("last_device_name", "") ?: ""
        set(value) = sp.edit().putString("last_device_name", value).apply()

    var activePlanId: String
        get() = sp.getString("active_plan", "default") ?: "default"
        set(value) = sp.edit().putString("active_plan", value).apply()

    var autoCheckUpdate: Boolean
        get() = sp.getBoolean("auto_check_update", true)
        set(value) = sp.edit().putBoolean("auto_check_update", value).apply()

    var wifiOnlyUpdate: Boolean
        get() = sp.getBoolean("wifi_only_update", true)
        set(value) = sp.edit().putBoolean("wifi_only_update", value).apply()

    /** 空字符串表示使用 BuildConfig.UPDATE_MANIFEST_URL 默认源。 */
    var updateManifestUrl: String
        get() = sp.getString("update_manifest_url", "") ?: ""
        set(value) = sp.edit().putString("update_manifest_url", value.trim()).apply()

    var lastUpdateCheckMs: Long
        get() = sp.getLong("last_update_check", 0L)
        set(value) = sp.edit().putLong("last_update_check", value).apply()

    // ---------------- AI 教练 ----------------

    /** openai / deepseek / kimi / custom */
    var aiProvider: String
        get() = sp.getString("ai_provider", "deepseek") ?: "deepseek"
        set(value) = sp.edit().putString("ai_provider", value).apply()

    var aiBaseUrl: String
        get() = sp.getString("ai_base_url", "") ?: ""
        set(value) = sp.edit().putString("ai_base_url", value.trim()).apply()

    var aiModel: String
        get() = sp.getString("ai_model", "") ?: ""
        set(value) = sp.edit().putString("ai_model", value.trim()).apply()

    /** 是否允许把训练/身体数据发送到用户配置的 API。默认拒绝。 */
    var aiConsent: Boolean
        get() = sp.getBoolean("ai_consent", false)
        set(value) = sp.edit().putBoolean("ai_consent", value).apply()

    var pendingUpdateVersionCode: Int
        get() = sp.getInt("pending_update_version", 0)
        set(value) = sp.edit().putInt("pending_update_version", value).apply()

    var exercises: List<Exercise>
        get() {
            val raw = sp.getString("exercises", null) ?: return Exercise.DEFAULT
            return try {
                val arr = gson.fromJson(raw, Array<Exercise>::class.java)?.toList()
                if (arr.isNullOrEmpty()) Exercise.DEFAULT else arr
            } catch (e: Exception) {
                Exercise.DEFAULT
            }
        }
        set(value) {
            val safe = if (value.isEmpty()) Exercise.DEFAULT else value
            sp.edit().putString("exercises", gson.toJson(safe)).apply()
        }

    fun maxHrByAge(age: Int): Int = (208 - 0.7 * age).toInt().coerceIn(120, 210)
}
