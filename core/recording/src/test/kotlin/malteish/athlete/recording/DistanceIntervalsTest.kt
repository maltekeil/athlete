package malteish.athlete.recording

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DistanceIntervalsTest {
    private val text = "2x(run 300m@z2; walk 30@p365)"
    private val plan = IntervalProgram.decode(text)

    @Test
    fun preservesClassicProgramsAndRejectsInconsistentTargets() {
        val old = "walk 60; 3x(run 10; rest 20)"
        assertEquals(old, IntervalProgram.decode(old).encode())
        assertEquals(text, plan.encode())
        assertEquals(2, plan.steps[2].targetZone)
        assertEquals(365, plan.steps[3].paceSecondsPerKm)
        assertEquals(300, plan.steps[0].distanceMeters)
        for (invalid in listOf("walk 0m", "walk 1000001m", "run 300@p0", "walk 2m@z8",
            "run 10@z2@p3", "run 20@s4", "run 20@p3601", "run 1m@z0")) {
            assertFailsWith<IllegalArgumentException>(invalid) { IntervalProgram.decode(invalid) }
        }
        assertFailsWith<IllegalArgumentException> { ProgramNode.Step(Movement.RUN, 10, distanceMeters = 20) }
        assertFailsWith<IllegalArgumentException> { ProgramNode.Step(Movement.RUN, 10, targetZone = 1, paceSecondsPerKm = 60) }
    }

    @Test
    fun missingSignalCannotAdvanceAndRecoveryKeepsEachRoundsClockAndCounter() {
        val tracker = DistanceSteps(plan)
        val marks = tracker.tick(0, 0.0).toMutableList()
        assertTrue(tracker.tick(60_000, 195.4).isEmpty())
        assertEquals(105, tracker.remainingMeters)
        assertTrue(tracker.tick(99_000, 195.4).isEmpty())
        assertEquals(0, tracker.program.positionAt(99_000).current?.index)
        assertEquals(ActiveTime(99_000, 0, 99_000), Volumes.activeTime(Sport.WALKING, tracker.program, 99_000))
        marks += tracker.tick(100_000, 301.0)
        assertEquals(1, tracker.program.positionAt(100_000).current?.index)
        assertEquals(30_000L, tracker.program.positionAt(100_000).remainingMs)
        assertNull(tracker.remainingMeters)
        marks += tracker.tick(130_000, 350.0)
        assertEquals(300, tracker.remainingMeters)
        val restored = DistanceSteps(plan, marks.map { requireNotNull(DistanceMark.decode(it.encode())) })
        assertTrue(restored.tick(140_000, 500.0).isEmpty())
        assertEquals(150, restored.remainingMeters)
        assertEquals(ActiveTime(110_000, 30_000, 140_000), Volumes.activeTime(Sport.WALKING, restored.program, 140_000))
        assertTrue(restored.tick(141_000, 500.0, manualIndex = 0).isEmpty())
        val manual = restored.tick(144_000, 500.0, manualIndex = 2).single()
        assertTrue(manual.manual)
        assertEquals(150.0, manual.measuredM)
        assertEquals(301.0, restored.program.steps.first().observation?.measuredM)
        assertEquals(14_000L, manual.durationMs)
        assertEquals(manual, DistanceMark.decode(manual.encode()))
        assertFalse(restored.program.hasOpenDistance)
        assertEquals(174_000L, restored.program.totalMs)
        assertTrue(restored.program.positionAt(174_000).finished)
        assertEquals(ActiveTime(114_000, 65_000, 179_000), Volumes.activeTime(Sport.WALKING, restored.program, 179_000))
        assertEquals(text, restored.program.encode())
    }

    @Test
    fun transitionsOncePerObservationAndAnnouncesOnlyAfterTheThreshold() {
        val original = IntervalProgram.decode("walk 10; run 50m; run 10m")
        val cues = CueTracker(original)
        val tracker = DistanceSteps(original)
        cues.start(0)
        tracker.tick(10_000, 100.0)
        assertIs<Cue.StepStarted>(cues.update(10_000).single())
        assertTrue(cues.update(20_000).isEmpty())
        assertEquals(500L, cues.msUntilNextCue(20_000))
        assertEquals(2, tracker.tick(21_000, 167.0).size)
        cues.observed(tracker.program)
        assertEquals(2, assertIs<Cue.StepStarted>(cues.update(21_000).single()).step.index)
        assertEquals(10, tracker.remainingMeters)
        assertTrue(tracker.tick(23_000, 167.0).isEmpty())
        tracker.tick(24_000, 177.0)
        cues.observed(tracker.program)
        assertEquals(listOf<Cue>(Cue.Finished), cues.update(24_000))
        assertTrue(cues.update(25_000).isEmpty())
    }

    @Test
    fun ignoresUnrelatedAndInvalidEventDetails() {
        for (value in listOf(null, "index=0", "meters3|0|0|100|0|12", "meters2|0|NaN|100|0|", "meters2|0|1|0|1|2",
            "meters2|0|1||1|", "meters2|-1|1|100|1|", "meters2|0|1|100|2|", "meters2|0|1|10|1|NaN")) {
            assertNull(DistanceMark.decode(value))
        }
    }
}
