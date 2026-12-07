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
 * 把模型返回的 JSON 解析成「一批」计划（1–6 套），每套带自己的排期草稿。
 * 兼容旧的单计划格式（根节点直接是 {name, exercises, weeklySchedule}）。
 * 解析失败抛 [AiException]，调用方负责展示错误且不落库。
 */
object AiPlanParser {

    const val MAX_PLANS = 6
    private const val MAX_EXERCISES_PER_PLAN = 12
    private const val MAX_SETS_PER_EXERCISE = 10

    fun parse(
        raw: String,
        availableExercises: List<Exercise>,
        allowedDays: List<Int> = emptyList(),
        durationMin: Int = 60,
        preferredStartMinute: Int? = null,
        existingSchedule: List<ScheduleEntry> = emptyList()
    ): AiPlanResult = parseBatch(
        raw = raw,
        availableExercises = availableExercises,
        allowedDays = allowedDays,
        durationMin = durationMin,
        preferredStartMinute = preferredStartMinute,
        existingSchedule = existingSchedule
    ).plans.first()

    fun parseBatch(
        raw: String,
        availableExercises: List<Exercise>,
        allowedDays: List<Int> = emptyList(),
        durationMin: Int = 60,
        preferredStartMinute: Int? = null,
        existingSchedule: List<ScheduleEntry> = emptyList()
    ): AiPlanBatch {
        val json = extractJson(raw)
        val root = runCatching { JsonParser.parseString(json).asJsonObject }
            .getOrElse {
                if (!isBalanced(json)) {
                    throw AiException("AI 返回的 JSON 不完整（可能被截断），请重试或减少计划内容", raw)
                }
                throw AiException("AI 返回的计划 JSON 格式不正确，请重试", raw)
            }

        val warnings = mutableListOf<String>()
        val results = mutableListOf<AiPlanResult>()

        val plansNode = root.get("plans")
        val plansArray = when {
            plansNode == null || plansNode.isJsonNull -> null
            plansNode.isJsonArray -> plansNode.asJsonArray
            plansNode.isJsonObject -> JsonArray().apply { add(plansNode) }
            else -> null
        }
        val safeDuration = durationMin.coerceIn(10, 180)

        if (plansArray != null) {
            if (plansArray.size() > MAX_PLANS) {
                warnings.add("计划数量超过 $MAX_PLANS 套，已保留前 $MAX_PLANS 套")
            }
            plansArray.take(MAX_PLANS).forEachIndexed { index, element ->
                val obj = element.takeIf { it.isJsonObject }?.asJsonObject
                val parsed = obj?.let { parseOne(it, availableExercises, allowedDays, safeDuration, preferredStartMinute) }
                if (parsed == null) {
                    warnings.add("第 ${index + 1} 套计划没有有效动作，已跳过")
                } else {
                    results.add(parsed)
                }
            }
        } else {
            // 旧格式：根节点就是单个计划
            val single = parseOne(root, availableExercises, allowedDays, safeDuration, preferredStartMinute)
                ?: throw AiException("AI 返回的计划没有有效动作，请重新生成")
            results.add(single)
        }

        if (results.isEmpty()) {
            throw AiException("AI 返回的计划没有有效动作，请重新生成")
        }

        ensureUniqueNames(results, warnings)
        distributeRemainingDays(results, allowedDays, safeDuration, preferredStartMinute, warnings)
        detectCrossPlanConflicts(results, warnings)

        return AiPlanBatch(plans = results, warnings = warnings)
    }

    /** 剥离 BOM/零宽字符与 ```json 围栏，取第一个 { 到最后一个 }。 */
    fun extractJson(raw: String): String {
        val cleaned = raw
            .replace("\uFEFF", "")
            .replace("\u200B", "")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) throw AiException("AI 返回的内容不是计划 JSON，请重新生成", raw)
        return cleaned.substring(start, end + 1)
    }

    /** 检查 {} / [] 是否配对（忽略字符串内的括号与转义）。 */
    fun isBalanced(json: String): Boolean {
        var depth = 0
        var inString = false
        var escaped = false
        for (c in json) {
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{', '[' -> depth++
                '}', ']' -> {
                    depth--
                    if (depth < 0) return false
                }
            }
        }
        return depth == 0 && !inString
    }

    private fun parseOne(
        obj: JsonObject,
        available: List<Exercise>,
        allowedDays: List<Int>,
        durationMin: Int,
        preferredStartMinute: Int?
    ): AiPlanResult? {
        val warnings = mutableListOf<String>()
        val name = obj.optString("name").trim().ifBlank { "AI 计划" }.take(24)
        val defaultRest = clampRest(obj.optInt("defaultRestSeconds", 90))

        val exercises = mutableListOf<PlanExercise>()
        exerciseArray(obj)?.take(MAX_EXERCISES_PER_PLAN)?.forEach { element ->
            parseExercise(element, available)?.let { exercises.add(it) }
        }
        if (exercises.isEmpty()) return null

        val drafts = parseSchedule(
            root = obj,
            allowedDays = allowedDays,
            durationMin = durationMin,
            preferredStartMinute = preferredStartMinute,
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

    private fun parseExercise(element: JsonElement, available: List<Exercise>): PlanExercise? {
        val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val name = obj.optString("name").trim().take(20)
        if (name.isBlank()) return null

        val sets = mutableListOf<PlanSet>()
        obj.get("sets")?.takeIf { it.isJsonArray }?.asJsonArray
            ?.take(MAX_SETS_PER_EXERCISE)
            ?.forEach { setElement ->
            val setObj = setElement.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val reps = setObj.optInt("reps", 0).coerceIn(0, 100)
            val weight = setObj.optDouble("weightKg", 0.0).coerceIn(0.0, 500.0)
            val duration = setObj.optInt("durationSec", 0).coerceIn(0, 3600)
            if (reps == 0 && weight == 0.0 && duration == 0) return@forEach
            sets.add(PlanSet(reps = reps, weightKg = weight, durationSec = duration))
        }
        if (sets.isEmpty()) {
            // 兜底：模型把组数写成 "4×7" / "4x7" 字符串时，展开成 4 个 7 次的 set
            val spec = listOf("sets", "次数", "reps", "组数")
                .asSequence()
                .mapNotNull { key ->
                    runCatching {
                        obj.get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
                            ?.asString
                    }.getOrNull()
                }
                .firstOrNull()
            val match = spec?.let { Regex("(\\d+)\\s*[×xX*]\\s*(\\d+)").find(it) }
            if (match != null) {
                val groupCount = match.groupValues[1].toInt().coerceIn(1, MAX_SETS_PER_EXERCISE)
                val reps = match.groupValues[2].toInt().coerceIn(1, 100)
                repeat(groupCount) { sets.add(PlanSet(reps = reps)) }
            }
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
        warnings: MutableList<String>
    ): List<ScheduleDraft> {
        val parsed = mutableListOf<ScheduleDraft>()
        root.get("weeklySchedule")?.takeIf { it.isJsonArray }?.asJsonArray?.take(7)?.forEach { element ->
            val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val day = obj.optInt("dayOfWeek", 0)
            if (day !in 1..7) return@forEach
            if (parsed.any { it.dayOfWeek == day }) return@forEach

            val start = ScheduleRules.parseClock(obj.optString("start").takeIf { it.isNotBlank() })
            var end = ScheduleRules.parseClock(obj.optString("end").takeIf { it.isNotBlank() })
            if (start != null && end != null && end <= start) {
                end = (start + durationMin).coerceAtMost(1440)
            } else if (start != null && end == null) {
                end = (start + durationMin).coerceAtMost(1440)
            }
            parsed.add(ScheduleDraft(dayOfWeek = day, startMinute = start, endMinute = end))
        }

        if (allowedDays.isEmpty()) return parsed
        val allowed = allowedDays.filter { it in 1..7 }.distinct()
        val inAllowed = parsed.filter { it.dayOfWeek in allowed }
        if (inAllowed.size != parsed.size) warnings.add("已按你的可训练日调整了星期")
        return inAllowed
    }

    /** 同一请求里名字不能重复，重复的自动加序号。 */
    private fun ensureUniqueNames(results: MutableList<AiPlanResult>, warnings: MutableList<String>) {
        val used = mutableSetOf<String>()
        results.forEachIndexed { index, result ->
            var name = result.plan.name
            if (!used.add(name)) {
                var suffix = 2
                while (!used.add("$name $suffix")) suffix++
                name = "$name $suffix"
                results[index] = result.copy(plan = result.plan.copy(name = name))
            }
        }
        if (results.size > 1) {
            val duplicated = results.groupBy { it.plan.name }.any { it.value.size > 1 }
            if (duplicated) warnings.add("有重复的计划名，已自动加序号")
        }
    }

    /**
     * 用户选了训练日、但某些计划没有安排时，把剩余训练日轮流分配给它，
     * 每天最多一个时段，避免多套计划抢同一天。
     */
    private fun distributeRemainingDays(
        results: MutableList<AiPlanResult>,
        allowedDays: List<Int>,
        durationMin: Int,
        preferredStartMinute: Int?,
        warnings: MutableList<String>
    ) {
        val allowed = allowedDays.filter { it in 1..7 }.distinct()
        if (allowed.isEmpty() || results.isEmpty()) return

        val usedDays = results.flatMap { it.drafts }.map { it.dayOfWeek }.toMutableSet()
        var remaining = allowed.filterNot { it in usedDays }.toMutableList()
        if (remaining.isEmpty()) return

        // 只有一套计划时，把选中的训练日都给它（同一套计划一周练多次）
        if (results.size == 1 && results.first().drafts.isEmpty()) {
            val start = preferredStartMinute
            val end = start?.let { (it + durationMin).coerceAtMost(1440) }
            val drafts = allowed.map { ScheduleDraft(it, start, end) }
            results[0] = results[0].copy(drafts = drafts)
            warnings.add("AI 没有给出周安排，已按你选的训练日补全")
            return
        }

        // 多套计划：把剩余训练日轮流分给还没有安排的计划，每天最多一个时段
        var assignedAny = false
        results.forEachIndexed { index, result ->
            if (result.drafts.isNotEmpty()) return@forEachIndexed
            if (remaining.isEmpty()) return@forEachIndexed
            val day = remaining.removeAt(0)
            val start = preferredStartMinute
            val end = start?.let { (it + durationMin).coerceAtMost(1440) }
            results[index] = result.copy(drafts = listOf(ScheduleDraft(day, start, end)))
            usedDays.add(day)
            assignedAny = true
        }
        if (assignedAny) warnings.add("AI 没有给出完整周安排，已按你选的训练日补全")
        if (remaining.isNotEmpty()) {
            warnings.add("还有 ${remaining.size} 天没有安排到计划，可手动添加时段")
        }
    }

    /** 不同计划之间排到同一天且时间重叠时给出提示。 */
    private fun detectCrossPlanConflicts(results: List<AiPlanResult>, warnings: MutableList<String>) {
        val entries = results.mapIndexed { index, result ->
            result.drafts.map { draft ->
                Triple(index, draft.dayOfWeek, draft)
            }
        }.flatten()

        for (i in entries.indices) {
            for (j in i + 1 until entries.size) {
                val a = entries[i]
                val b = entries[j]
                if (a.first == b.first) continue
                if (a.second != b.second) continue
                val aS = a.third.startMinute ?: continue
                val aE = a.third.endMinute ?: continue
                val bS = b.third.startMinute ?: continue
                val bE = b.third.endMinute ?: continue
                if (aS < bE && bS < aE) {
                    val nameA = results[a.first].plan.name
                    val nameB = results[b.first].plan.name
                    warnings.add("「$nameA」与「$nameB」在${ScheduleRules.dayLabel(a.second)}的时段重叠")
                }
            }
        }
    }

    private fun clampRest(value: Int): Int = if (value <= 0) 0 else value.coerceIn(10, 600)

    private fun exerciseArray(obj: JsonObject): JsonArray? {
        val primary = obj.get("exercises")?.takeIf { it.isJsonArray }?.asJsonArray
        if (primary != null) return primary
        return obj.get("actions")?.takeIf { it.isJsonArray }?.asJsonArray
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
