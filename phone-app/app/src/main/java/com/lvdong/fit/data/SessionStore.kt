package com.lvdong.fit.data

import android.content.Context
import com.google.gson.GsonBuilder
import com.lvdong.fit.core.Exercise
import com.lvdong.fit.core.Session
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
                gson.fromJson(f.readText(Charsets.UTF_8), Session::class.java)
            } catch (e: Exception) {
                null
            }
        }.sortedByDescending { it.startedAtMs }
    }

    fun delete(id: String) {
        File(dir, "$id.json").delete()
    }

    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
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

    var demo: Boolean
        get() = sp.getBoolean("demo", false)
        set(value) = sp.edit().putBoolean("demo", value).apply()

    var lastDeviceAddress: String?
        get() = sp.getString("last_device", null)
        set(value) = sp.edit().putString("last_device", value).apply()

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
