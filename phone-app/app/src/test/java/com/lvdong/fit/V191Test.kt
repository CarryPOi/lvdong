package com.lvdong.fit

import com.lvdong.fit.ai.AiException
import com.lvdong.fit.ai.AiPlanParser
import com.lvdong.fit.core.Exercise
import com.lvdong.fit.core.HrSample
import com.lvdong.fit.ui.ChartMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AiPlanBatchTest {

    private val available = listOf(Exercise("squat", "深蹲"), Exercise("bench", "卧推"))

    private fun plan(name: String, day: Int? = null): String {
        val schedule = if (day == null) "" else ""","weeklySchedule":[{"dayOfWeek":$day,"start":"19:00","end":"20:00"}]"""
        return """{"name":"$name","defaultRestSeconds":90,
            "exercises":[{"name":"深蹲","sets":[{"reps":8,"weightKg":60}]}]$schedule}"""
    }

    @Test
    fun parsesThreeIndependentPlansWithOwnSchedule() {
        val raw = """{"plans":[${plan("推日", 1)},${plan("拉日", 3)},${plan("腿日", 5)}]}"""
        val batch = AiPlanParser.parseBatch(raw, available, allowedDays = listOf(1, 3, 5), durationMin = 60)
        assertEquals(3, batch.plans.size)
        assertEquals(listOf("推日", "拉日", "腿日"), batch.plans.map { it.plan.name })
        assertEquals(1, batch.plans[0].drafts.single().dayOfWeek)
        assertEquals(3, batch.plans[1].drafts.single().dayOfWeek)
        assertEquals(5, batch.plans[2].drafts.single().dayOfWeek)
    }

    @Test
    fun supportsLegacySinglePlanRoot() {
        val batch = AiPlanParser.parseBatch(plan("单套"), available)
        assertEquals(1, batch.plans.size)
        assertEquals("单套", batch.plans.first().plan.name)
    }

    @Test
    fun skipsInvalidPlanButKeepsOthers() {
        val raw = """{"plans":[{"name":"空的","exercises":[]},${plan("有效", 2)}]}"""
        val batch = AiPlanParser.parseBatch(raw, available)
        assertEquals(1, batch.plans.size)
        assertEquals("有效", batch.plans.first().plan.name)
        assertTrue(batch.warnings.any { it.contains("跳过") })
    }

    @Test
    fun failsWhenAllPlansInvalid() {
        try {
            AiPlanParser.parseBatch("""{"plans":[{"name":"a","exercises":[]},{"name":"b","exercises":[]}]}""", available)
            fail("应当抛出 AiException")
        } catch (e: AiException) {
            assertNotNull(e.message)
        }
    }

    @Test
    fun renamesDuplicatePlanNames() {
        val raw = """{"plans":[${plan("计划", 1)},${plan("计划", 3)}]}"""
        val batch = AiPlanParser.parseBatch(raw, available)
        assertEquals(2, batch.plans.size)
        assertEquals("计划", batch.plans[0].plan.name)
        assertEquals("计划 2", batch.plans[1].plan.name)
    }

    @Test
    fun distributesSelectedDaysAcrossPlansWithoutSchedule() {
        val raw = """{"plans":[${plan("推")},${plan("拉")},${plan("腿")}]}"""
        val batch = AiPlanParser.parseBatch(raw, available, allowedDays = listOf(1, 3, 5), durationMin = 60)
        assertEquals(3, batch.plans.size)
        assertEquals(listOf(1, 3, 5), batch.plans.map { it.drafts.single().dayOfWeek })
        assertTrue(batch.warnings.any { it.contains("补全") })
    }

    @Test
    fun warnsWhenTwoPlansShareSameSlot() {
        val raw = """{"plans":[${plan("推日", 1)},${plan("拉日", 1)}]}"""
        val batch = AiPlanParser.parseBatch(raw, available, allowedDays = listOf(1), durationMin = 60)
        assertTrue(batch.warnings.any { it.contains("重叠") })
    }

    @Test
    fun limitsPlanCountToSix() {
        val plans = (1..8).joinToString(",") { plan("P$it", null) }
        val batch = AiPlanParser.parseBatch("""{"plans":[$plans]}""", available)
        assertEquals(6, batch.plans.size)
        assertTrue(batch.warnings.any { it.contains("超过") })
    }
}

class ChartMathTest {

    private val start = 1_700_000_000_000L
    private val end = start + 60_000

    @Test
    fun rangeCoversSamplesBeforeStart() {
        val samples = listOf(
            HrSample(start - 30_000, 70),
            HrSample(start + 10_000, 120),
            HrSample(end + 5_000, 130)
        )
        val (from, to) = ChartMath.chartRange(start, end, samples)
        assertEquals(start - 30_000, from)
        assertEquals(end + 5_000, to)
    }

    @Test
    fun rangeFallsBackWhenNoEndAndNoSamples() {
        val (from, to) = ChartMath.chartRange(start, null, emptyList())
        assertEquals(start, from)
        assertTrue(to > from)
    }

    @Test
    fun xFractionClampsOutsideRange() {
        assertEquals(0f, ChartMath.xFraction(start - 10_000, start, end), 0.0001f)
        assertEquals(1f, ChartMath.xFraction(end + 10_000, start, end), 0.0001f)
        assertEquals(0.5f, ChartMath.xFraction(start + 30_000, start, end), 0.0001f)
    }

    @Test
    fun yFractionClampsBelowAndAboveBpmRange() {
        assertEquals(0f, ChartMath.yFraction(40f, 60f, 190f), 0.0001f)
        assertEquals(1f, ChartMath.yFraction(220f, 60f, 190f), 0.0001f)
        val mid = ChartMath.yFraction(125f, 60f, 190f)
        assertTrue(mid > 0f && mid < 1f)
    }
}
