package com.lvdong.fit

import com.lvdong.fit.ai.AiClient
import com.lvdong.fit.core.Exercise
import com.lvdong.fit.core.Plan
import com.lvdong.fit.core.PlanExercise
import com.lvdong.fit.core.PlanSet
import com.lvdong.fit.core.RestRecord
import com.lvdong.fit.core.Session
import com.lvdong.fit.core.SetRecord
import com.lvdong.fit.data.Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RestDisplayTest {

    private fun session(rests: List<RestRecord>): Session = Session(
        id = "s",
        startedAtMs = 0,
        endedAtMs = 240_000,
        elapsedMs = 240_000,
        maxHr = 190,
        exerciseOrder = Exercise.DEFAULT,
        sets = listOf(
            SetRecord(1, "squat", "深蹲", 0, 60_000, 120, 140),
            SetRecord(2, "squat", "深蹲", 120_000, 180_000, 120, 140)
        ),
        hr = emptyList(),
        rests = rests
    )

    @Test
    fun restAfterFindsRecordBySetIndex() {
        val s = session(
            listOf(
                RestRecord("set-1", 60_000, 120_000, 90_000, skipped = false),
                RestRecord("set-2", 180_000, 240_000, 90_000, skipped = true)
            )
        )
        assertEquals(60_000L, s.restAfter(1)!!.durationMs)
        assertFalse(s.restAfter(1)!!.skipped)
        assertTrue(s.restAfter(2)!!.skipped)
        assertNull(s.restAfter(3))
    }

    @Test
    fun restAfterReturnsNullForOldSessionsWithoutRests() {
        assertNull(session(emptyList()).restAfter(1))
    }
}

class PlanProgressTest {

    private val plan = Plan(
        id = "p",
        name = "测试",
        exercises = listOf(
            PlanExercise("squat", "深蹲", sets = listOf(PlanSet(reps = 8), PlanSet(reps = 8))),
            PlanExercise("bench", "卧推", sets = listOf(PlanSet(reps = 8)))
        )
    )

    private fun set(index: Int, exerciseId: String, name: String): SetRecord =
        SetRecord(index, exerciseId, name, index * 60_000L, index * 60_000L + 30_000, 120, 140)

    @Test
    fun tracksDoneSetsAndCurrentExercise() {
        val sets = listOf(set(1, "squat", "深蹲"), set(2, "squat", "深蹲"))
        val progress = Stats.planExerciseProgress(plan, sets, currentIndex = 1, summary = false)
        assertEquals(2, progress.size)
        assertEquals("深蹲", progress[0].name)
        assertEquals(2, progress[0].doneSets)
        assertEquals(2, progress[0].setCount)
        assertFalse(progress[0].current)
        assertEquals("卧推", progress[1].name)
        assertEquals(0, progress[1].doneSets)
        assertTrue(progress[1].current)
    }

    @Test
    fun clampsDoneSetsAndClearsCurrentOnSummary() {
        val sets = listOf(
            set(1, "squat", "深蹲"),
            set(2, "squat", "深蹲"),
            set(3, "squat", "深蹲"),
            set(4, "bench", "卧推")
        )
        val progress = Stats.planExerciseProgress(plan, sets, currentIndex = 0, summary = true)
        assertEquals(2, progress[0].doneSets)
        assertEquals(1, progress[1].doneSets)
        assertTrue(progress.none { it.current })
    }

    @Test
    fun freeTrainingHasNoPlanProgress() {
        assertTrue(Stats.planExerciseProgress(null, emptyList(), 0, false).isEmpty())
    }
}

class AiModelsTest {

    @Test
    fun buildsModelsEndpoint() {
        val client = AiClient()
        assertEquals("https://api.deepseek.com/v1/models", client.modelsEndpoint("https://api.deepseek.com/v1"))
        assertEquals("https://api.deepseek.com/v1/models", client.modelsEndpoint("https://api.deepseek.com/v1/"))
        assertEquals("https://api.deepseek.com/v1/models", client.modelsEndpoint("https://api.deepseek.com/v1/chat/completions"))
        assertEquals("https://example.com/models", client.modelsEndpoint("https://example.com/models"))
    }

    @Test
    fun parsesModelIdsSortedAndDeduped() {
        val raw = """{"object":"list","data":[{"id":"b-model"},{"id":"a-model"},{"id":"b-model"},{"id":""}]}"""
        assertEquals(listOf("a-model", "b-model"), AiClient().parseModels(raw))
    }

    @Test
    fun toleratesMissingDataAndInvalidElements() {
        val client = AiClient()
        assertTrue(client.parseModels("""{"object":"list"}""").isEmpty())
        assertTrue(client.parseModels("not json").isEmpty())
        assertTrue(client.parseModels("""{"data":[{"x":1},{"id":"ok"}]}""") == listOf("ok"))
    }
}
