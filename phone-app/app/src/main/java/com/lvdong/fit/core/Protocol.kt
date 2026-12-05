package com.lvdong.fit.core

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/** 手环发来的一帧。 */
data class WatchFrame(
    val type: String,
    val cid: String?,
    val seq: Long,
    val exId: String?,
    val raw: JsonObject
)

/**
 * 手环 <-> 手机 的 JSON 协议 v1。
 * 约定：手机下发全量 state 快照（1Hz），手环上行事件带 cid 供去重。
 */
object Protocol {

    const val VERSION = 1

    fun parseWatch(raw: String): WatchFrame? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        return try {
            val el = JsonParser.parseString(unwrap(text))
            if (!el.isJsonObject) return null
            val obj = el.asJsonObject
            val type = obj.get("t")?.takeIf { !it.isJsonNull }?.asString ?: return null
            WatchFrame(
                type = type,
                cid = obj.get("cid")?.takeIf { !it.isJsonNull }?.asString,
                seq = obj.get("seq")?.takeIf { !it.isJsonNull }?.asLong ?: 0L,
                exId = obj.get("exId")?.takeIf { !it.isJsonNull }?.asString,
                raw = obj
            )
        } catch (e: Exception) {
            null
        }
    }

    /** 兼容 SDK 把 JSON 再包一层字符串的情况。 */
    private fun unwrap(text: String): String {
        var t = text
        if (t.length >= 2 && t.first() == '"' && t.last() == '"') {
            t = try {
                JsonParser.parseString(t).asString
            } catch (e: Exception) {
                t
            }
        }
        return t
    }

    private fun json(block: JsonObject.() -> Unit): String =
        JsonObject().apply(block).toString()

    fun state(
        hr: Int,
        zone: Zone,
        exerciseId: String,
        exerciseName: String,
        setIndex: Int,
        totalSets: Int,
        paused: Boolean,
        elapsedMs: Long,
        restLeftMs: Long,
        exercises: List<Exercise>,
        now: Long,
        connected: Boolean
    ): String = json {
        addProperty("v", VERSION)
        addProperty("t", "state")
        addProperty("ts", now)
        addProperty("hr", hr)
        addProperty("zoneName", zone.label)
        addProperty("zoneColor", hexColor(zone))
        addProperty("exerciseId", exerciseId)
        addProperty("exerciseName", exerciseName)
        addProperty("setIndex", setIndex)
        addProperty("totalSets", totalSets)
        addProperty("paused", paused)
        addProperty("elapsedMs", elapsedMs)
        addProperty("restLeftMs", restLeftMs)
        addProperty("connected", connected)
        val arr = com.google.gson.JsonArray()
        exercises.forEach { ex ->
            val o = JsonObject()
            o.addProperty("id", ex.id)
            o.addProperty("name", ex.name)
            arr.add(o)
        }
        add("exercises", arr)
    }

    fun exercises(list: List<Exercise>): String = json {
        addProperty("v", VERSION)
        addProperty("t", "exercises")
        addProperty("ts", System.currentTimeMillis())
        val arr = com.google.gson.JsonArray()
        list.forEach { ex ->
            val o = JsonObject()
            o.addProperty("id", ex.id)
            o.addProperty("name", ex.name)
            arr.add(o)
        }
        add("list", arr)
    }

    fun summary(s: SessionSummary): String = json {
        addProperty("v", VERSION)
        addProperty("t", "summary")
        addProperty("ts", System.currentTimeMillis())
        addProperty("durationMs", s.durationMs)
        addProperty("avgHr", s.avgHr)
        addProperty("maxHr", s.maxHr)
        addProperty("sets", s.sets)
        addProperty("exerciseCount", s.exerciseCount)
    }

    fun ack(cid: String?, ok: Boolean, msg: String = ""): String = json {
        addProperty("v", VERSION)
        addProperty("t", "ack")
        addProperty("ts", System.currentTimeMillis())
        addProperty("cid", cid ?: "")
        addProperty("ok", ok)
        addProperty("msg", msg)
    }

    /** 手机实时心率推送给手环：手环关闭本机心率时用它做连续显示/采样。 */
    fun hr(bpm: Int, ts: Long): String = json {
        addProperty("v", 2)
        addProperty("t", "hr")
        addProperty("ts", ts)
        addProperty("bpm", bpm)
    }

    /** 0xAARRGGBB -> "#RRGGBB" */
    private fun hexColor(zone: Zone): String {
        val rgb = (zone.colorArgb and 0xFFFFFF).toString(16).padStart(6, '0')
        return "#$rgb"
    }
}
