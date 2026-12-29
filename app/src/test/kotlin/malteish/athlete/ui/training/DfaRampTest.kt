package malteish.athlete.ui.training

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import malteish.athlete.data.SessionEntity
import malteish.athlete.data.SessionEventEntity
import malteish.athlete.hrv.DfaQuality
import malteish.athlete.hrv.DfaWindow
import malteish.athlete.recording.DFA_RAMP_PROTOCOL
import malteish.athlete.recording.Interval
import malteish.athlete.recording.IntervalProgram
import malteish.athlete.recording.Movement
import malteish.athlete.recording.Sport
import org.junit.Test

class DfaRampTest {
    @Test
    fun guidedRampUsesTheRecorderForBothSportsAndHasNoZoneTarget() {
        for ((sport, movement) in listOf(Sport.RUNNING to Movement.RUN, Sport.CYCLING to Movement.BIKE)) {
            val request = DfaRamp.start(sport, true)
            assertTrue(request.pulse && request.outdoor)
            assertEquals(DFA_RAMP_PROTOCOL, request.role)
            val program = IntervalProgram.decode(assertNotNull(request.program).encode())
            assertEquals(9, program.steps.size)
            assertEquals(1_560_000L, program.totalMs)
            assertEquals(mapOf(movement to 1_560_000L), program.movementTotals(program.totalMs))
            assertFalse(program.encode().contains('@'))
        }
    }

    @Test
    fun ordinaryIntervalsNeverCountAsGuided() {
        val start = SessionEventEntity("s", 1, "START", 0L, 0L, null)
        assertFalse(DfaRamp.guided(listOf(start)))
        assertFalse(DfaRamp.guided(listOf(start.copy(type = "CONTINUE", detail = DFA_RAMP_PROTOCOL))))
        assertTrue(DfaRamp.guided(listOf(start.copy(detail = DFA_RAMP_PROTOCOL))))
    }

    @Test
    fun warmupAndCooldownAreExcludedAndTheCorrectedEndWins() {
        val s = SessionEntity(
            "s", "RUNNING", false, "FINISHED", 1000L, 2_000_000L, "UTC", "1970-01-01",
            100, null, null, null,
        )
        val spans = listOf(Interval(1000, 301_000), Interval(361_000, 2_000_000))
        val r = DfaRecording(s, spans, guided = true)
        assertEquals(660_000L, r.defaultFrom)
        assertEquals(1_620_000L, r.defaultTo)
        // Absolute chart times include the 60-second pause and the 1-second session origin.
        assertEquals((0..6).map { 781_000L + it * 120_000L }, r.stageMarkers(r.defaultFrom, r.defaultTo))
        assertEquals(listOf(661_000L, 781_000L), r.stageMarkers(0L, 900_000L))
        val trimmed = DfaRecording(s.copy(endUtcMs = 901_000), spans, guided = true)
        assertEquals(900_000L, trimmed.defaultTo)
        assertEquals(listOf(781_000L), trimmed.stageMarkers(trimmed.defaultFrom, trimmed.defaultTo))
        val historical = DfaRecording(s, spans, guided = false)
        assertEquals(emptyList(), historical.stageMarkers(0, historical.elapsed))
        assertEquals(0L, historical.defaultFrom)
        assertEquals(1_999_000L, historical.defaultTo)
    }

    @Test
    fun windowRangeShowsTheActualBeatIntervalEvenWhenThePulseHasAlreadyChanged() {
        val window = DfaWindow(1_001_000L, 270, 3.2, 134.0, .35, DfaQuality.CAUTION)
        assertEquals("15:40–17:40", window.elapsedRange(1000L))
        assertEquals("59:00–1:01:00", window.copy(midMs = 3_601_000L).elapsedRange(1000L))
    }

    @Test
    fun elapsedTimeSupportsLongWorkoutsAndRejectsBadSeconds() {
        assertEquals(600_000L, dfaTime("10"))
        assertEquals(630_000L, dfaTime("10:30"))
        assertEquals(43_200_000L, dfaTime("12:00:00"))
        assertNull(dfaTime("10:60"))
        assertNull(dfaTime("10:-1"))
        assertNull(dfaTime(""))
        assertNull(dfaTime("12:34:56:78"))
        assertNull(dfaTime("99999999999999999999"))
    }

    @Test
    fun csvUsesElapsedTimeAndKeepsMissingValuesEmptyWithTheReason() {
        val row = DfaWindow(661_000L, 150, 6.0, null, null, DfaQuality.NOISY)
        val table = dfaTable(listOf(row), 1000L, 600_000L, 720_000L)
        assertEquals("dfa-alpha1-v1", table.view)
        assertEquals(listOf("660000", null, null, "150", "6", "NOISY"), table.rows.single())
    }
}
