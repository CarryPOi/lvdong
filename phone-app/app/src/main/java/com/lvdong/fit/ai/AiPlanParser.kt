package com.lvdong.fit.ai

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.lvdong.fit.core.Exercise
import com.lvdong.fit.core.Plan
import com.lvdong.fit.core.PlanExercise
import com.lvdong.fit.core.PlanSet
import com.lvdong.fit.core.ScheduleDraft
import com.lvdong.fit.core.ScheduleEntry
import com.lvdong.fit.core.ScheduleRules
import java.util.UUID

/**
 * 把模型返回的 JSON 解析成 Plan + 排期草稿，并做范围夹紧与兜底。
 * 解析失败抛 [AiException]，调用方负责展示错误且不落库。
 */
object AiPlanParser {

    fun parse(
        raw: String,
        availableExercises: List<Exercise>,
        allowedDays: List<Int> = emptyList(),
        durationMin: Int = 60,
        preferredStartMinute: Int? = null,
        existingSchedule: List<ScheduleEntry> = emptyList()
    ): AiPlanResult {
        val json = extractJson(raw)
        val root = runCatching { JsonParser.parseString(json).asJsonObject }
            .getOrElse { throw AiException("AI 返回的计划无法解析，请重新生成") }

        val warnings = mutableListOf<String>()
        val name = root.optString("name").trim().ifBlank { "AI 计划" }.take(24)
        val defaultRest = clampRest(root.optInt("defaultRestSeconds", 90))

        val exercises = mutableListOf<PlanExercise>()
        val exerciseArray = root.getAsJsonArray("exercises")
        if (exerciseArray != null) {
            exerciseArray.take(12).forEach { element ->
                val ex = parseExercise(element, availableExercises) ?: return@forEach
                exercises.add(ex)
            }
        }
        if (exercises.isEmpty()) {
            throw AiException("AI 返回的计划没有有效动作，请重新生成")
        }

        val drafts = parseSchedule(
            root = root,
            allowedDays = allowedDays,
            durationMin = durationMin.coerceIn(10, 180),
            preferredStartMinute = preferredStartMinute,
            existingSchedule = existingSchedule,
            warnings = warnings
        )

        val plan = Plan(
            id = UUID.randomUUID().toString(),
            name = name,
            defaultRestSeconds = defaultRest,
            exercises = exercises
        )
        return AiPlanResult(plan = plan, drafts = drafts, warnings = warnings)
    }

    /** 剥离 ```json 围栏，取第一个 { 到最后一个 }。 */
    fun extractJson(raw: String): String {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) throw AiException("AI 返回的内容不是计划 JSON，请重新生成")
        return raw.substring(start, end + 1)
    }

    private fun parseExercise(element: JsonElement, available: List<Exercise>): PlanExercise? {
        val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val name = obj.optString("name").trim().take(20)
        if (name.isBlank()) return null

        val sets = mutableListOf<PlanSet>()
        obj.getAsJsonArray("sets")?.take(10)?.forEach { setElement ->
            val setObj = setElement.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val reps = setObj.optInt("reps", 0).coerceIn(0, 100)
            val weight = setObj.optDouble("weightKg", 0.0).coerceIn(0.0, 500.0)
            val duration = setObj.optInt("durationSec", 0).coerceIn(0, 3600)
            if (reps == 0 && weight == 0.0 && duration == 0) return@forEach
            sets.add(PlanSet(reps = reps, weightKg = weight, durationSec = duration))
        }
        if (sets.isEmpty()) return null

        val matched = available.firstOrNull { it.name.trim() == name }
        val exerciseId = matched?.id ?: "ai-${UUID.randomUUID()}"
        return PlanExercise(
            exerciseId = exerciseId,
            name = name,
            restSeconds = clampRest(obj.optInt("restSeconds", 0)),
            sets = sets
        )
    }

    private fun parseSchedule(
        root: JsonObject,
        allowedDays: List<Int>,
        durationMin: Int,
        preferredStartMinute: Int?,
        existingSchedule: List<ScheduleEntry>,
        warnings: MutableList<String>
    ): List<ScheduleDraft> {
        val parsed = mutableListOf<ScheduleDraft>()
        val array = root.getAsJsonArray("weeklySchedule")
        if (array != null) {
            array.take(7).forEach { element ->
                val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
                val day = obj.optInt("dayOfWeek", 0)
                if (day !in 1..7) return@forEach
                if (parsed.any { it.dayOfWeek == day }) return@forEach

                var start = ScheduleRules.parseClock(obj.optString("start").takeIf { it.isNotBlank() })
                var end = ScheduleRules.parseClock(obj.optString("end").takeIf { it.isNotBlank() })
                if (start != null && end != null && end <= start) {
                    end = (start + durationMin).coerceAtMost(1440)
                } else if (start != null && end == null) {
                    end = (start + durationMin).coerceAtMost(1440)
                }
                parsed.add(ScheduleDraft(dayOfWeek = day, startMinute = start, endMinute = end))
            }
        }

        if (allowedDays.isEmpty()) return parsed

        val allowed = allowedDays.filter { it in 1..7 }.distinct()
        val inAllowed = parsed.filter { it.dayOfWeek in allowed }
        if (inAllowed.size != parsed.size) {
            warnings.add("已按你的可训练日调整了星期")
        }
        if (inAllowed.isNotEmpty()) {
            return inAllowed
        }

        // AI 没给出可用安排：按用户选的训练日兜底，不编造时间之外的日期
        warnings.add("AI 没有给出周安排，已按你选的训练日生成")
        return allowed.map { day ->
            val start = preferredStartMinute
            val end = start?.let { (it + durationMin).coerceAtMost(1440) }
            ScheduleDraft(dayOfWeek = day, startMinute = start, endMinute = end)
        }
    }

    private fun clampRest(value: Int): Int = when {
        value <= 0 -> 0
        else -> value.coerceIn(10, 600)
    }

    private fun JsonObject.optString(key: String): String {
        val element = get(key) ?: return ""
        if (element.isJsonNull) return ""
        return runCatching { element.asString }.getOrDefault("")
    }

    private fun JsonObject.optInt(key: String, fallback: Int): Int {
        val element = get(key) ?: return fallback
        if (element.isJsonNull) return fallback
        return runCatching { element.asInt }.getOrElse {
            runCatching { element.asString.trim().toIntOrNull() }.getOrNull() ?: fallback
        }
    }

    private fun JsonObject.optDouble(key: String, fallback: Double): Double {
        val element = get(key) ?: return fallback
        if (element.isJsonNull) return fallback
        return runCatching { element.asDouble }.getOrElse {
            runCatching { element.asString.trim().toDoubleOrNull() }.getOrNull() ?: fallback
        }
    }
}
