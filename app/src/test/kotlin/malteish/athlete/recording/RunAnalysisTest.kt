package malteish.athlete.recording

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import malteish.athlete.data.SessionEntity
import malteish.athlete.data.SessionEventEntity
import org.junit.Test

class RunAnalysisTest {
    private fun event(time: Long, type: EventType, detail: String? = null) =
        SessionEventEntity("run", time + 1L, type.name, time, time * 1_000_000L, detail)

    private fun pressure(time: Long, value: Double) = event(time, EventType.PRESSURE_SAMPLE, value.toString())

    private fun details(
        end: Long,
        events: List<SessionEventEntity> = emptyList(),
        active: List<Interval> = listOf(Interval(0, end)),
        pulse: List<HrPoint> = emptyList(),
        track: TrackSummary? = null,
    ): SessionDetails {
        val session = SessionEntity("run", "RUNNING", true, "FINISHED", 0L, end, "UTC", "1970-01-01", 100, end, null, null)
        return SessionDetails(
            session, events, active, active.totalMs(), end, end, pulse, hrStats(pulse, active), pulse.size,
            0, track?.acceptedCount ?: 0, track, emptyList(), 0, null,
        )
    }

    private fun fix(time: Long, speed: Float = 2f, msl: Double? = null, ellipsoid: Double? = null) =
        Fix(time, time * 2.0 / 111_195_000.0, 0.0, 4f, speed, msl, ellipsoidAltitudeM = ellipsoid)

    @Test fun markFreeRecordingAndTrimToAMarkWithoutAddingAnEmptyLap() {
        val events = listOf(
            event(3_000, EventType.LAP, "9.0"), event(5_000, EventType.LAP, "12.0"),
            event(8_000, EventType.LAP, "16.0"), event(15_000, EventType.LAP, "31.0"),
        )
        val active = listOf(Interval(0, 4_000), Interval(6_000, 20_000))
        val pulse = listOf(
            HrPoint(1_000, 80), HrPoint(2_000, 90), HrPoint(3_000, 120), HrPoint(3_500, 140, valid = false),
            HrPoint(5_000, 250), HrPoint(7_000, 130), HrPoint(10_000, 200),
        )
        val result = analyseRun(details(8_000, events, active, pulse))
        assertEquals(6_000L, result.activeMs)
        assertEquals(listOf(3_000L, 8_000L), result.marks.map { it.utcMs })
        assertEquals(listOf(3_000L, 3_000L), result.laps.map { it.activeMs })
        assertEquals(listOf(9.0, 7.0), result.laps.map { it.distanceM })
        assertEquals(listOf(85, 125), result.laps.map { it.averageBpm })
        assertEquals(1000.0 / 3, assertNotNull(result.laps.first().pace), 1e-8)
        assertFalse(result.laps.last().tail)
        assertTrue(analyseRun(details(2_000, events, active)).laps.isEmpty())
    }

    @Test fun finalRemainderUsesOnlyMachineSamplesInsideTheCorrection() {
        fun machine(t: Long, m: Double) =
            event(t, EventType.MACHINE_SAMPLE, MachineSample(MachineSource.TREADMILL, 2.0, m).encode())
        val events = listOf(event(5_000, EventType.LAP, "10"), machine(9_000, 18.0), machine(15_000, 30.0))
        val remainder = analyseRun(details(10_000, events)).laps.last()
        assertTrue(remainder.tail)
        assertEquals(5_000L, remainder.activeMs)
        assertEquals(8.0, remainder.distanceM)
        val withoutDistance = analyseRun(details(10_000, listOf(event(5_000, EventType.LAP))))
        assertTrue(withoutDistance.laps.all { it.distanceM == null && it.pace == null })
    }

    @Test fun gpsGapEstimatesStayOutOfLapsAndPaceAndAltitude() {
        val fixes = (0L..4L).map { fix(it * 1_000, msl = 10.0) } + (30L..34L).map { fix(it * 1_000, msl = 80.0) }
        val track = TrackBuilder.fromStored(Sport.RUNNING, fixes, listOf(Interval(0, 35_000))).summary()
        assertTrue(track.bridgedDistanceM > 50.0)
        val analysis = analyseRun(details(35_000, listOf(event(10_000, EventType.LAP, "6")), track = track))
        assertEquals(6.0, assertNotNull(analysis.laps.last().distanceM), 0.1)
        assertEquals(listOf(1_000L, 31_000L), analysis.pace.filter { it.gapBefore }.map { it.utcMs })
        assertTrue(analysis.pace.all { it.value == 500.0 })
        assertEquals(0.0, analysis.height?.ascentM)
        val trimmed = analyseRun(details(4_000, track = track))
        assertEquals(4_000L, trimmed.pace.last().utcMs)
        assertTrue(assertNotNull(trimmed.height).points.all { it.value == 10.0 })
    }

    @Test fun shortPauseStillSeparatesPaceAndPressureAndExcludesPausedSamples() {
        val active = listOf(Interval(0, 4_500), Interval(5_500, 11_000))
        val fixes = (0L..10L).map { fix(it * 1_000) }
        val track = TrackBuilder.fromStored(Sport.RUNNING, fixes, active).summary()
        val events = fixes.map { pressure(it.utcMs, if (it.utcMs < 5_000) 1000.0 else 990.0) }
        val result = analyseRun(details(11_000, events, active, track = track))
        assertEquals(listOf(1_000L, 7_000L), result.pace.filter { it.gapBefore }.map { it.utcMs })
        assertEquals(10, result.pressure.size)
        val height = assertNotNull(result.height)
        assertEquals(2, height.points.count { it.gapBefore })
        assertTrue(height.points.all { it.value == 0.0 })
        assertEquals(0.0, height.ascentM)
        assertEquals(4_000L, height.coveredMs)
    }

    @Test fun pressureUsesRelativeMetresAndRestartsAfterAnInvalidSample() {
        val readings = listOf(1000.0, 1000.0, 999.5, 999.0, 999.0, 999.5, 1000.0, 1000.0, 0.0, 990.0, 990.0, 990.0, 990.0)
        val events = readings.mapIndexed { i, p -> pressure(i * 1_000L, p) }
        val profile = assertNotNull(analyseRun(details(14_000, events)).height)
        assertEquals(HeightSource.PRESSURE, profile.source)
        assertEquals(8.44, profile.ascentM, 0.05)
        assertEquals(8.44, profile.descentM, 0.05)
        assertEquals(listOf(1_000L, 10_000L), profile.points.filter { it.gapBefore }.map { it.utcMs })
        assertEquals(0.0, profile.points.last().value)
        val trimmed = analyseRun(details(2_000, events))
        assertEquals(3, trimmed.pressure.size)
        assertEquals(3, trimmed.rawPressure.size)
        assertNull(trimmed.height)
    }

    @Test fun invalidOnlyAndAbsentPressureAreDistinctAndNeverInventAZeroGain() {
        val invalid = listOf(pressure(1_000, 1200.0), pressure(2_000, Double.NaN))
        val zeros = (1L..8L).map { pressure(it * 1_000, 0.0) }
        val absent = listOf(event(0, EventType.PRESSURE_STATUS, "ABSENT"))
        for ((rows, state) in listOf(invalid to PressureState.INVALID, zeros to PressureState.ZERO, absent to PressureState.ABSENT)) {
            val result = analyseRun(details(10_000, rows))
            assertEquals(state, result.pressureState)
            assertEquals(rows.filter { it.type == EventType.PRESSURE_SAMPLE.name }, result.rawPressure)
            assertTrue(result.pressure.isEmpty())
            assertNull(result.height)
        }
        assertNull(pressure(0, 1013.0).toTimed())
    }

    @Test fun gpsFallbackNeverMixesHeightReferences() {
        val points = (0L..8L).map { fix(it * 1000L, msl = if (it % 2L == 0L) 12.0 else null, ellipsoid = 53.0) }
        val track = TrackBuilder.fromStored(Sport.RUNNING, points, listOf(Interval(0, 9_000))).summary()
        val result = analyseRun(details(9_000, listOf(pressure(1_000, 0.0)), track = track))
        val height = assertNotNull(result.height)
        assertEquals(HeightSource.GPS_ELLIPSOID, height.source)
        assertTrue(height.points.all { it.value == 53.0 })
        assertEquals(PressureState.ZERO, result.pressureState)
    }

    @Test fun medianAndThresholdRejectSpikesJitterAndAbruptOffsets() {
        val heights = listOf(10, 10, 110, 10, 10, 12, 14, 14, 12, 10, 10, 500, 500, 500, 500)
        val profile = assertNotNull(heightProfile(heights.mapIndexed { i, v -> RunValue(i * 1000L, v.toDouble()) }, HeightSource.GPS_MSL))
        assertEquals(2, profile.points.count { it.gapBefore })
        assertEquals(0.0, profile.ascentM)
        assertEquals(0.0, profile.descentM)
        assertTrue(profile.points.none { it.value == 110.0 })
    }

    @Test fun historyIsBoundedEvenAfterHoursAndNeverDrawsThroughSignalLoss() {
        var trace = LiveTrace()
        repeat(30_000) { trace = trace.add(it * 1_000L, 123.0) }
        assertEquals(301, trace.points.size)
        val time = trace.points.last().utcMs
        trace = trace.add(time + 1_000, null).add(time + 2_000, 115.0)
        assertTrue(trace.points.last().gapBefore)
        assertEquals(trace, trace.add(time, 222.0))
        assertTrue(trace.add(time + 10_000, 115.0).points.last().gapBefore)
    }
}
