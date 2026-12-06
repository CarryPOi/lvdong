package com.lvdong.fit

import com.lvdong.fit.core.Exercise
import com.lvdong.fit.core.HrParser
import com.lvdong.fit.core.HrSample
import com.lvdong.fit.core.Protocol
import com.lvdong.fit.core.Session
import com.lvdong.fit.core.SetRecord
import com.lvdong.fit.core.Zone
import com.lvdong.fit.data.CsvExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HrParserTest {

    @Test
    fun parsesUint8HeartRate() {
        // flags=0x00, bpm=72
        val reading = HrParser.parse(byteArrayOf(0x00, 72))
        assertNotNull(reading)
        assertEquals(72, reading!!.bpm)
    }

    @Test
    fun parsesUint16HeartRate() {
        // flags=0x01, bpm=300 (0x012C)
        val reading = HrParser.parse(byteArrayOf(0x01, 0x2C, 0x01))
        assertEquals(300, reading!!.bpm)
    }

    @Test
    fun parsesContactAndRr() {
        // flags=0x16: uint8, contact(2), rr present
        val data = byteArrayOf(0x16, 80, 0x00, 0x04) // rr = 0x0400 = 1024 -> 1000ms
        val reading = HrParser.parse(data)!!
        assertEquals(80, reading.bpm)
        assertEquals(true, reading.contactDetected)
        assertEquals(1000, reading.rrMs)
    }

    @Test
    fun rejectsEmptyAndInvalid() {
        assertNull(HrParser.parse(byteArrayOf()))
        assertNull(HrParser.parse(byteArrayOf(0x00, 0)))
        assertNull(HrParser.parse(byteArrayOf(0x00)))
    }

    @Test
    fun smoothingUsesMedian() {
        assertEquals(80, HrParser.smooth(listOf(70, 200, 80, 79, 81)))
    }
}

class ZoneTest {

    @Test
    fun mapsPercentToZone() {
        assertEquals(Zone.Z1, Zone.of(110, 190))
        assertEquals(Zone.Z2, Zone.of(125, 190))
        assertEquals(Zone.Z3, Zone.of(145, 190))
        assertEquals(Zone.Z4, Zone.of(160, 190))
        assertEquals(Zone.Z5, Zone.of(180, 190))
        assertEquals(Zone.REST, Zone.of(0, 190))
    }

    @Test
    fun distributionCountsSamples() {
        val samples = listOf(
            HrSample(0, 100),
            HrSample(1000, 130),
            HrSample(2000, 130),
            HrSample(3000, 180)
        )
        val dist = Zone.distribution(samples, 190)
        assertEquals(1, dist[Zone.Z1])
        assertEquals(2, dist[Zone.Z2])
        assertEquals(1, dist[Zone.Z5])
    }
}

class ProtocolTest {

    @Test
    fun parsesWatchFrame() {
        val frame = Protocol.parseWatch(
            """{"v":1,"t":"record","cid":"c1","seq":7,"ts":123,"exId":"squat"}"""
        )
        assertNotNull(frame)
        assertEquals("record", frame!!.type)
        assertEquals("c1", frame.cid)
        assertEquals("squat", frame.exId)
    }

    @Test
    fun parsesWrappedStringFrame() {
        val raw = "\"{\\\"v\\\":1,\\\"t\\\":\\\"hello\\\"}\""
        assertEquals("hello", Protocol.parseWatch(raw)?.type)
    }

    @Test
    fun ignoresGarbage() {
        assertNull(Protocol.parseWatch("not json"))
        assertNull(Protocol.parseWatch(""))
    }

    @Test
    fun stateFrameContainsWatchFields() {
        val json = Protocol.state(
            hr = 128,
            zone = Zone.Z2,
            exerciseId = "squat",
            exerciseName = "深蹲",
            setIndex = 2,
            totalSets = 2,
            paused = false,
            elapsedMs = 65_000,
            restLeftMs = 12_000,
            exercises = listOf(Exercise("squat", "深蹲")),
            now = 1_700_000_000_000,
            connected = true
        )
        assertTrue(json.contains("\"t\":\"state\""))
        assertTrue(json.contains("\"hr\":128"))
        assertTrue(json.contains("深蹲"))
        assertTrue(json.contains("\"elapsedMs\":65000"))
    }
}

class SessionAggTest {

    private fun session(): Session {
        val sets = listOf(
            SetRecord(1, "squat", "深蹲", 0, 60_000, 120, 140),
            SetRecord(2, "squat", "深蹲", 60_000, 120_000, 130, 150),
            SetRecord(3, "bench", "卧推", 120_000, 180_000, 110, 125)
        )
        val hr = (0..180).map { HrSample(it * 1000L, 100 + it % 50) }
        return Session(
            id = "s1",
            startedAtMs = 0,
            endedAtMs = 180_000,
            elapsedMs = 180_000,
            maxHr = 190,
            exerciseOrder = Exercise.DEFAULT,
            sets = sets,
            hr = hr
        )
    }

    @Test
    fun aggregatesByExercise() {
        val aggs = session().byExercise()
        assertEquals(2, aggs.size)
        assertEquals(2, aggs.first { it.exerciseId == "squat" }.sets)
        assertEquals(1, aggs.first { it.exerciseId == "bench" }.sets)
        assertEquals(2, session().exerciseCount)
    }

    @Test
    fun computesHrStats() {
        val s = session()
        assertEquals(149, s.peakHr)
        assertTrue(s.avgHr > 0)
    }
}

class CsvTest {

    private val session = Session(
        id = "s1",
        startedAtMs = 1_700_000_000_000,
        endedAtMs = 1_700_000_180_000,
        elapsedMs = 180_000,
        maxHr = 190,
        exerciseOrder = Exercise.DEFAULT,
        sets = listOf(SetRecord(1, "squat", "深蹲,杠铃", 1_700_000_000_000, 1_700_000_060_000, 120, 140)),
        hr = listOf(HrSample(1_700_000_001_000, 118), HrSample(1_700_000_002_000, 121))
    )

    @Test
    fun exportsSessionCsv() {
        val csv = CsvExporter.sessionCsv(session)
        val lines = csv.trim().lines()
        assertEquals("row_type,started_at,exercise,set_index,reps,weight_kg,duration_s,avg_hr,max_hr,hr_bpm", lines[0])
        assertTrue(lines[1].startsWith("set,"))
        assertTrue(lines[1].contains("\"深蹲,杠铃\""))
        assertTrue(lines.any { it.startsWith("hr,") && it.endsWith(",118") })
    }

    @Test
    fun exportsWeightAndVolume() {
        val withWeight = session.copy(
            sets = listOf(
                SetRecord(1, "squat", "深蹲", 1_700_000_000_000, 1_700_000_060_000, 120, 140, reps = 8, weightKg = 62.5)
            )
        )
        val csv = CsvExporter.sessionCsv(withWeight)
        val setLine = csv.lines().first { it.startsWith("set,") }
        val columns = setLine.split(',')
        assertEquals("8", columns[4])
        assertEquals("62.5", columns[5])
        assertEquals(500.0, withWeight.totalVolumeKg, 0.001)

        val summary = CsvExporter.summaryCsv(listOf(withWeight))
        assertTrue(summary.startsWith("session_id,started_at"))
        assertTrue(summary.contains(",volume_kg"))
        assertTrue(summary.trim().endsWith("500.0"))
    }

    @Test
    fun exportsBodyCsv() {
        val profile = com.lvdong.fit.core.BodyProfile(heightCm = 178.0, birthYear = 1998, goalWeightKg = 70.0, weeklyGoal = 4)
        val records = listOf(
            com.lvdong.fit.core.BodyRecord("b1", 1_700_000_000_000, weightKg = 76.4, bodyFatPct = 18.2, waistCm = 82.0)
        )
        val csv = CsvExporter.bodyCsv(profile, records)
        assertTrue(csv.contains("height_cm=178.0"))
        assertTrue(csv.contains("date,weight_kg,body_fat_pct"))
        assertTrue(csv.contains("76.4,18.2,82.0"))
    }
}
