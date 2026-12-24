package malteish.athlete.plan

import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import malteish.athlete.data.EnduranceRow
import malteish.athlete.data.SessionEventEntity
import malteish.athlete.data.TrainingLog
import malteish.athlete.recording.ActiveTime
import malteish.athlete.recording.DistanceMark
import org.junit.Test

class DistanceRecordingTest {
    private val plan = Session("run", "Mixed steps", SessionKind.ENDURANCE, "run", "2026-12-24", steps = listOf(
        Step("warmup", StepType.INTERVAL, "run", 30),
        Step("work", StepType.INTERVAL, "run", distanceMeters = 400, targetZone = 2),
        Step("recovery", StepType.INTERVAL, "walk", 60, paceSecondsPerKm = 500),
    ))
    private val program = assertNotNull(plan.toProgram())
    private val log = TrainingLog(events = listOf(
        SessionEventEntity("run", 1, "STEP", 30_000, 0, DistanceMark(1, 50.0).encode()),
        SessionEventEntity("run", 2, "STEP", 160_000, 0, DistanceMark(1, 50.0, 130_000, measuredM = 402.0).encode()),
    ))

    private fun recorded(end: Long): Activity {
        val row = EnduranceRow("run", "RUNNING", true, "FINISHED", 0, end, "UTC", "2026-12-24",
            false, program.encode(), end, end, 512.0, null, null, 2)
        return Activity.build(listOf(row), emptyList(), null, log).single()
    }

    @Test
    fun keepsActualRunningTimeAndDoesNotCompareTheWarmupToTheWorkDistance() {
        assertEquals("run 30; run 400m@z2; walk 60@p500", program.encode())
        val result = recorded(220_000)
        assertEquals(ActiveTime(160_000, 60_000, 220_000), result.time)
        val lines = Compare.endurance(plan, result.actualEndurance()).lines
        val run = lines.filter { it.subject == "run" }
        assertEquals(402.0, run.single { it.quantity == "distanceMeters" }.actual)
        assertEquals(30.0, run.single { it.quantity == "seconds" }.actual)
        assertEquals(512.0, lines.single { it.subject == "total" && it.quantity == "distanceMeters" }.actual)
    }

    @Test
    fun shorteningAndUndoUseTheEffectiveEndWithoutChangingTheJournal() {
        val shorter = recorded(140_000)
        assertEquals(ActiveTime(140_000, 0, 140_000), shorter.time)
        assertNull(shorter.actualEndurance()?.intervalMeters?.get("run"))
        assertEquals(402.0, recorded(220_000).actualEndurance()?.intervalMeters?.get("run"))
    }
}
