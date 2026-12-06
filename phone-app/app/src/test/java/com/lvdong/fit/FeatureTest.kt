package com.lvdong.fit

import com.lvdong.fit.ai.AiClient
import com.lvdong.fit.ai.AiException
import com.lvdong.fit.ai.AiPlanParser
import com.lvdong.fit.ai.CoachContext
import com.lvdong.fit.core.BodyMetrics
import com.lvdong.fit.core.BodyProfile
import com.lvdong.fit.core.BodyRecord
import com.lvdong.fit.core.Exercise
import com.lvdong.fit.core.HrSample
import com.lvdong.fit.core.ScheduleDraft
import com.lvdong.fit.core.ScheduleEntry
import com.lvdong.fit.core.ScheduleRules
import com.lvdong.fit.core.Session
import com.lvdong.fit.core.SetRecord
import com.lvdong.fit.data.Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

private fun epoch(year: Int, month: Int, day: Int, hour: Int = 12): Long =
    ZonedDateTime.of(LocalDate.of(year, month, day), LocalTime.of(hour, 0), zone).toInstant().toEpochMilli()

private fun sessionAt(
    id: String,
    day: Long,
    minutes: Long = 40,
    sets: List<SetRecord> = listOf(SetRecord(1, "squat", "深蹲", day, day + 60_000, 120, 140, reps = 8, weightKg = 60.0))
): Session = Session(
    id = id,
    startedAtMs = day,
    endedAtMs = day + minutes * 60_000,
    elapsedMs = minutes * 60_000,
    maxHr = 190,
    exerciseOrder = Exercise.DEFAULT,
    sets = sets,
    hr = listOf(HrSample(day, 120), HrSample(day + 60_000, 130)),
    planId = "p1",
    planName = "增肌",
    planSets = sets.size
)

class ScheduleTest {

    @Test
    fun timeTextHandlesOptionalBounds() {
        assertEquals("07:00–08:30", ScheduleEntry("a", 1, 7 * 60, 8 * 60 + 30, "p").timeText())
        assertEquals("07:00 起", ScheduleEntry("b", 1, 7 * 60, null, "p").timeText())
        assertEquals("至 08:30", ScheduleEntry("c", 1, null, 8 * 60 + 30, "p").timeText())
        assertEquals("不限时间", ScheduleEntry("d", 1, null, null, "p").timeText())
    }

    @Test
    fun isActiveAtCoversThreeShapes() {
        val full = ScheduleEntry("a", 1, 7 * 60, 8 * 60 + 30, "p")
        assertTrue(full.isActiveAt(7 * 60 + 10))
        assertFalse(full.isActiveAt(6 * 60))
        val from = ScheduleEntry("b", 1, 7 * 60, null, "p")
        assertTrue(from.isActiveAt(22 * 60))
        assertFalse(from.isActiveAt(6 * 60))
        val until = ScheduleEntry("c", 1, null, 9 * 60, "p")
        assertTrue(until.isActiveAt(8 * 60))
        assertFalse(until.isActiveAt(10 * 60))
        val anyTime = ScheduleEntry("d", 1, null, null, "p")
        assertFalse(anyTime.isActiveAt(12 * 60))
    }

    @Test
    fun normalizeFiltersInvalidAndSorts() {
        val entries = listOf(
            ScheduleEntry("any", 1, null, null, "p"),
            ScheduleEntry("late", 1, 19 * 60, 20 * 60, "p"),
            ScheduleEntry("early", 1, 7 * 60, 8 * 60, "p"),
            ScheduleEntry("bad-day", 9, 7 * 60, 8 * 60, "p"),
            ScheduleEntry("bad-range", 2, 10 * 60, 9 * 60, "p")
        )
        val normalized = ScheduleRules.normalize(entries)
        assertEquals(listOf("early", "late", "any"), normalized.map { it.id })
    }

    @Test
    fun detectsOverlapOnlyWhenBothBounded() {
        val a = ScheduleEntry("a", 3, 18 * 60, 19 * 60, "p")
        val b = ScheduleEntry("b", 3, 18 * 60 + 30, 19 * 60 + 30, "p")
        val c = ScheduleEntry("c", 3, null, null, "p")
        assertTrue(ScheduleRules.overlaps(a, b))
        assertFalse(ScheduleRules.overlaps(a, c))
        assertTrue(ScheduleRules.hasConflict(ScheduleDraft(3, 18 * 60 + 15, 18 * 60 + 45), listOf(a)))
        assertFalse(ScheduleRules.hasConflict(ScheduleDraft(4, 18 * 60 + 15, 18 * 60 + 45), listOf(a)))
    }

    @Test
    fun parseClockRoundTrip() {
        assertEquals(19 * 60, ScheduleRules.parseClock("19:00"))
        assertEquals("19:30", ScheduleRules.clock(19 * 60 + 30))
        assertNull(ScheduleRules.parseClock("7.00"))
        assertNull(ScheduleRules.parseClock("25:00"))
    }
}

class BodyMetricsTest {

    private val profile = BodyProfile(heightCm = 178.0, birthYear = 1998, sex = "male", activityFactor = 1.375)

    @Test
    fun computesBmiAndLabel() {
        val bmi = BodyMetrics.bmi(178.0, 76.4)
        assertEquals(24.1, bmi, 0.1)
        assertEquals("超重", BodyMetrics.bmiLabel(bmi))
        assertEquals("正常", BodyMetrics.bmiLabel(22.0))
        assertEquals("—", BodyMetrics.bmiLabel(0.0))
    }

    @Test
    fun computesBmrAndTdee() {
        val bmr = BodyMetrics.bmr(profile, 76.4, 28)
        assertEquals(1741.5, bmr, 12.0)
        val tdee = BodyMetrics.tdee(bmr, 1.375)
        assertTrue(tdee > bmr)
        assertEquals(0.0, BodyMetrics.bmr(profile, 0.0, 28), 0.001)
    }

    @Test
    fun rollingAverageAndDelta() {
        val records = listOf(
            BodyRecord("a", epoch(2026, 12, 1), weightKg = 78.0),
            BodyRecord("b", epoch(2026, 12, 2), weightKg = 77.0),
            BodyRecord("c", epoch(2026, 12, 3), weightKg = 76.0)
        )
        val points = BodyMetrics.rollingAverage(records)
        assertEquals(3, points.size)
        assertEquals(77.0, points[2].second, 0.001)
        assertEquals(-1.0, BodyMetrics.weightDelta(points), 0.001)
    }

    @Test
    fun ageIsClamped() {
        assertEquals(28, BodyMetrics.ageOf(1998, 2026))
        assertEquals(0, BodyMetrics.ageOf(0, 2026))
    }
}

class StatsTest {

    private val monday = epoch(2026, 12, 7, 9)   // 周一
    private val wednesday = epoch(2026, 12, 9, 19)
    private val friday = epoch(2026, 12, 11, 19)
    private val lastWeek = epoch(2026, 11, 30, 19)
    private val sessions = listOf(
        sessionAt("s1", monday),
        sessionAt("s2", wednesday),
        sessionAt("s3", friday),
        sessionAt("s0", lastWeek)
    )
    private val now = epoch(2026, 12, 11, 21)

    @Test
    fun countsCurrentNaturalWeek() {
        val week = Stats.weekStats(sessions, now = now, target = 4)
        assertEquals(3, week.count)
        assertEquals(1, week.prevCount)
        assertEquals(4, week.target)
        assertEquals(3 * 40L * 60_000, week.totalMs)
        assertEquals(2, week.streakWeeks)
        assertEquals(7, week.perDayMinutes.size)
    }

    @Test
    fun heatmapHasSevenRowsAndTwelveColumns() {
        val heatmap = Stats.heatmap(sessions, now = now)
        assertEquals(7, heatmap.size)
        heatmap.forEach { assertEquals(12, it.size) }
        assertTrue(heatmap.flatten().sum() > 0)
    }

    @Test
    fun prListPicksBestEstimated1Rm() {
        val prs = Stats.prList(sessions)
        assertEquals(1, prs.size)
        val squat = prs.first()
        assertEquals("深蹲", squat.name)
        assertEquals(60.0, squat.bestWeightKg, 0.001)
    }

    @Test
    fun monthlyStatsComparePreviousMonth() {
        val month = Stats.monthStats(sessions, now = now)
        assertEquals(3, month.count)
        assertEquals(1, month.prevCount)
    }

    @Test
    fun weeklyVolumeHasRequestedLength() {
        assertEquals(8, Stats.weeklyVolume(sessions, 8, now).size)
    }
}

class VolumeTest {

    @Test
    fun fallsBackToTargetWeightWhenActualMissing() {
        val sets = listOf(
            SetRecord(1, "squat", "深蹲", 0, 60_000, 120, 140, reps = 8, targetWeightKg = 60.0),
            SetRecord(2, "squat", "深蹲", 60_000, 120_000, 120, 140, reps = 8, weightKg = 62.5)
        )
        val session = sessionAt("s", epoch(2026, 12, 7), sets = sets)
        assertEquals(8 * 60.0 + 8 * 62.5, session.totalVolumeKg, 0.001)
        assertTrue(session.hasWeightData)
    }

    @Test
    fun estimated1RmUsesEpley() {
        assertEquals(80.0, Session.estimate1Rm(60.0, 10), 0.001)
        assertEquals(0.0, Session.estimate1Rm(0.0, 10), 0.001)
        assertEquals(0.0, Session.estimate1Rm(60.0, 0), 0.001)
    }
}

class AiPlanParserTest {

    private val available = listOf(Exercise("squat", "深蹲"), Exercise("bench", "卧推"))

    @Test
    fun parsesPlanAndSchedule() {
        val raw = """
            ```json
            {"name":"增肌计划","defaultRestSeconds":75,
             "exercises":[{"name":"深蹲","restSeconds":45,
               "sets":[{"reps":8,"weightKg":"62.5","durationSec":0},{"reps":8,"weightKg":60}]}],
             "weeklySchedule":[{"dayOfWeek":1,"start":"19:00","end":"20:00"},
                               {"dayOfWeek":3,"start":"19:00"}]}
            ```
        """.trimIndent()
        val result = AiPlanParser.parse(raw, available, allowedDays = listOf(1, 3), durationMin = 60)
        assertEquals("增肌计划", result.plan.name)
        assertEquals(75, result.plan.defaultRestSeconds)
        assertEquals(1, result.plan.exercises.size)
        assertEquals("squat", result.plan.exercises.first().exerciseId)
        assertEquals(2, result.plan.exercises.first().sets.size)
        assertEquals(62.5, result.plan.exercises.first().sets.first().weightKg, 0.001)
        assertEquals(2, result.drafts.size)
        assertEquals(19 * 60 + 60, result.drafts[1].endMinute!!)
    }

    @Test
    fun filtersDaysOutsideAllowedRange() {
        val raw = """{"name":"x","exercises":[{"name":"深蹲","sets":[{"reps":8}]}],
            "weeklySchedule":[{"dayOfWeek":2,"start":"19:00","end":"20:00"}]}"""
        val result = AiPlanParser.parse(raw, available, allowedDays = listOf(1, 3), durationMin = 60)
        assertEquals(listOf(1, 3), result.drafts.map { it.dayOfWeek })
        assertTrue(result.warnings.isNotEmpty())
    }

    @Test
    fun clampsOutOfRangeValues() {
        val raw = """{"name":"","defaultRestSeconds":5000,
            "exercises":[{"name":"深蹲","restSeconds":9000,"sets":[{"reps":500,"weightKg":900}]}]}"""
        val result = AiPlanParser.parse(raw, available)
        assertEquals("AI 计划", result.plan.name)
        assertEquals(600, result.plan.defaultRestSeconds)
        assertEquals(100, result.plan.exercises.first().sets.first().reps)
        assertEquals(500.0, result.plan.exercises.first().sets.first().weightKg, 0.001)
        assertEquals(600, result.plan.exercises.first().restSeconds)
    }

    @Test
    fun rejectsNonJsonText() {
        try {
            AiPlanParser.parse("我觉得可以多练一点", available)
            fail("应当抛出 AiException")
        } catch (e: AiException) {
            assertNotNull(e.message)
        }
    }

    @Test
    fun rejectsEmptyExerciseList() {
        try {
            AiPlanParser.parse("""{"name":"空计划","exercises":[]}""", available)
            fail("应当抛出 AiException")
        } catch (e: AiException) {
            assertNotNull(e.message)
        }
    }
}

class AiEndpointTest {

    @Test
    fun joinsBaseUrlWithChatCompletions() {
        val client = AiClient()
        assertEquals("https://api.deepseek.com/v1/chat/completions", client.endpoint("https://api.deepseek.com/v1"))
        assertEquals("https://api.deepseek.com/v1/chat/completions", client.endpoint("https://api.deepseek.com/v1/"))
        assertEquals(
            "https://example.com/chat/completions",
            client.endpoint("https://example.com/chat/completions")
        )
    }
}

class CoachContextTest {

    @Test
    fun snapshotStaysSmallAndOmitsMissingFields() {
        val sessions = listOf(
            sessionAt("s1", epoch(2026, 12, 7)),
            sessionAt("s2", epoch(2026, 12, 9))
        )
        val profile = BodyProfile(heightCm = 178.0, birthYear = 1998, goalWeightKg = 70.0, weeklyGoal = 4)
        val records = listOf(BodyRecord("b1", epoch(2026, 12, 4), weightKg = 76.4, bodyFatPct = 18.2))
        val json = CoachContext.snapshot(
            sessions = sessions,
            profile = profile,
            records = records,
            exercises = Exercise.DEFAULT,
            schedules = listOf(ScheduleEntry("e1", 3, 18 * 60, 19 * 60, "p1")),
            focusSessionId = "s1"
        )
        assertTrue(json.length < 2048)
        assertTrue(json.contains("\"profile\""))
        assertTrue(json.contains("\"session_under_review\""))
        assertTrue(json.contains("squat").not() || json.contains("深蹲"))
        assertFalse(json.contains("sk-"))
    }

    @Test
    fun snapshotWithoutProfileSkipsProfileBlock() {
        val json = CoachContext.snapshot(
            sessions = emptyList(),
            profile = BodyProfile(),
            records = emptyList(),
            exercises = Exercise.DEFAULT,
            schedules = emptyList()
        )
        assertFalse(json.contains("\"profile\""))
        assertFalse(json.contains("\"latest_body\""))
    }
}
