package com.lvdong.fit

import com.lvdong.fit.ai.AiClient
import com.lvdong.fit.ai.AiException
import com.lvdong.fit.ai.AiPlanParser
import com.lvdong.fit.core.Exercise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AiPlanParserRobustnessTest {

    private val available = listOf(Exercise("squat", "深蹲"), Exercise("bench", "卧推"))

    private val onePlanJson = """{"name":"测试","exercises":[{"name":"深蹲","sets":[{"reps":8,"weightKg":60}]}]}"""

    @Test
    fun truncatedJsonGivesTruncationMessage() {
        val truncated = """{"plans":[{"name":"测试","exercises":[{"name":"深蹲","sets":[{"reps":8}]}]}"""
        try {
            AiPlanParser.parseBatch(truncated, available)
            fail("应当抛出 AiException")
        } catch (e: AiException) {
            assertTrue(e.message!!.contains("不完整") || e.message!!.contains("截断"))
            assertNotNull(e.raw)
        }
    }

    @Test
    fun stripsBomAndSurroundingText() {
        val raw = "\uFEFF好的，计划如下：\n```json\n$onePlanJson\n```\n以上。"
        val batch = AiPlanParser.parseBatch(raw, available)
        assertEquals(1, batch.plans.size)
        assertEquals("测试", batch.plans.first().plan.name)
    }

    @Test
    fun acceptsPlansAsSingleObject() {
        val raw = """{"plans":$onePlanJson}"""
        val batch = AiPlanParser.parseBatch(raw, available)
        assertEquals(1, batch.plans.size)
    }

    @Test
    fun acceptsActionsAlias() {
        val raw = """{"name":"别名","actions":[{"name":"深蹲","sets":[{"reps":8}]}]}"""
        val batch = AiPlanParser.parseBatch(raw, available)
        assertEquals("别名", batch.plans.first().plan.name)
        assertEquals(1, batch.plans.first().plan.exercises.size)
    }

    @Test
    fun expandsGroupNotationFallback() {
        val raw = """{"name":"简写","exercises":[{"name":"深蹲","sets":"4×7"}]}"""
        val batch = AiPlanParser.parseBatch(raw, available)
        val sets = batch.plans.first().plan.exercises.first().sets
        assertEquals(4, sets.size)
        assertEquals(7, sets.first().reps)
    }

    @Test
    fun balanceDetectorHandlesStringsWithBraces() {
        assertTrue(AiPlanParser.isBalanced("""{"a":"}","b":[1,2]}"""))
        assertTrue(!AiPlanParser.isBalanced("""{"a":"unterminated}"""))
    }
}

class AiCompletionParseTest {

    @Test
    fun parsesFinishReasonLength() {
        val raw = """{"choices":[{"finish_reason":"length","message":{"content":"{\"plans\":["}}]}"""
        val completion = AiClient().parseCompletion(raw)
        assertEquals("length", completion.finishReason)
        assertTrue(completion.content.startsWith("{\"plans\""))
    }

    @Test
    fun missingFinishReasonIsNull() {
        val raw = """{"choices":[{"message":{"content":"{}"}}]}"""
        val completion = AiClient().parseCompletion(raw)
        assertEquals(null, completion.finishReason)
    }
}
