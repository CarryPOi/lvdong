package com.lvdong.fit

import com.lvdong.fit.core.BodyProfile
import com.lvdong.fit.core.BodyRecord
import com.lvdong.fit.core.Energy
import com.lvdong.fit.core.HrSample
import com.lvdong.fit.core.Session
import com.lvdong.fit.core.SetRecord
import com.lvdong.fit.core.Zone
import com.lvdong.fit.data.RestAlerts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnergyTest {

    private val start = 1_700_000_000_000L

    private fun session(
        samples: List<HrSample>,
        durationMs: Long = 10 * 60_000L,
        maxHr: Int = 190
    ): Session = Session(
        id = "s",
        startedAtMs = start,
        endedAtMs = start + durationMs,
        elapsedMs = durationMs,
        maxHr = maxHr,
        exerciseOrder = emptyList(),
        sets = listOf(SetRecord(1, "squat", "深蹲", start, start + 60_000, 150, 160)),
        hr = samples
    )

    private val profile = BodyProfile(heightCm = 178.0, birthYear = 1996, sex = "male")

    private fun steadySamples(bpm: Int, minutes: Int): List<HrSample> {
        val list = mutableListOf<HrSample>()
        for (i in 0..minutes * 6) {
            list.add(HrSample(start + i * 10_000L, bpm))
        }
        return list
    }

    @Test
    fun keytelMaleAndFemale() {
        val male = Energy.kcalPerMinute(150.0, 70.0, 30, female = false)
        assertEquals(14.22, male, 0.05)
        val female = Energy.kcalPerMinute(150.0, 70.0, 30, female = true)
        assertEquals(9.57, female, 0.05)
    }

    @Test
    fun estimatesSteadyStateSession() {
        val estimate = Energy.estimate(session(steadySamples(150, 10)), profile, 70.0)
        assertNotNull(estimate)
        assertEquals(142.0, estimate!!.kcal.toDouble(), 3.0)
        assertTrue(estimate.zoneMs[Zone.Z3]!! > 9 * 60_000L)
        assertTrue(estimate.effectiveMs > 9 * 60_000L)
    }

    @Test
    fun requiresProfileAndSamples() {
        assertNull(Energy.estimate(session(steadySamples(150, 10)), BodyProfile(), 70.0))
        assertNull(Energy.estimate(session(steadySamples(150, 10)), profile, null))
        assertNull(Energy.estimate(session(emptyList()), profile, 70.0))
        assertNull(Energy.estimate(session(listOf(HrSample(start, 150))), profile, 70.0))
    }

    @Test
    fun ignoresSamplesOutsideSessionWindow() {
        val samples = listOf(HrSample(start - 120_000, 200)) + steadySamples(150, 10)
        val estimate = Energy.estimate(session(samples), profile, 70.0)!!
        assertEquals(142.0, estimate.kcal.toDouble(), 3.0)
    }

    @Test
    fun picksWeightClosestBeforeSession() {
        val records = listOf(
            BodyRecord("a", start - 20L * 24 * 3600 * 1000, weightKg = 80.0),
            BodyRecord("b", start - 2L * 24 * 3600 * 1000, weightKg = 70.0),
            BodyRecord("c", start + 2L * 24 * 3600 * 1000, weightKg = 65.0)
        )
        assertEquals(70.0, Energy.weightFor(start, records)!!, 0.001)
        assertEquals(65.0, Energy.weightFor(start + 7L * 24 * 3600 * 1000, records)!!, 0.001)
        assertNull(Energy.weightFor(start, emptyList()))
    }
}

class ZoneRangeTest {

    @Test
    fun rangesFor190() {
        assertEquals(95..113, Zone.Z1.bpmRange(190))
        assertEquals(114..132, Zone.Z2.bpmRange(190))
        assertEquals(133..151, Zone.Z3.bpmRange(190))
        assertEquals(152..170, Zone.Z4.bpmRange(190))
        assertEquals(171..190, Zone.Z5.bpmRange(190))
    }

    @Test
    fun rangesMatchZoneOfBoundaries() {
        val maxHr = 190
        listOf(Zone.Z1, Zone.Z2, Zone.Z3, Zone.Z4, Zone.Z5).forEach { zone ->
            val range = zone.bpmRange(maxHr)
            assertEquals(zone, Zone.of(range.first, maxHr))
            assertEquals(zone, Zone.of(range.last, maxHr))
        }
    }

    @Test
    fun textFormat() {
        assertEquals("114–132 BPM", Zone.Z2.rangeText(190))
        assertEquals("—", Zone.REST.rangeText(190))
    }
}

class RestAlertPatternTest {

    @Test
    fun standardPattern() {
        val pattern = RestAlerts.pattern(RestAlerts.STRENGTH_STANDARD)
        assertEquals(3, pattern.beeps)
        assertEquals(0, pattern.secondBurst)
        assertTrue(pattern.vibration.sum() > 1_000L)
    }

    @Test
    fun strongPatternIsLonger() {
        val standard = RestAlerts.pattern(RestAlerts.STRENGTH_STANDARD)
        val strong = RestAlerts.pattern(RestAlerts.STRENGTH_STRONG)
        assertTrue(strong.beeps > standard.beeps)
        assertTrue(strong.secondBurst > 0)
        assertTrue(strong.vibration.sum() > standard.vibration.sum())
    }
}

