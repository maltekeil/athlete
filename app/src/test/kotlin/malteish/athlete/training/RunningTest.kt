package malteish.athlete.training

import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import malteish.athlete.plan.Activity
import malteish.athlete.plan.ActivityRef
import malteish.athlete.plan.KIND_ENDURANCE
import malteish.athlete.plan.KIND_STRENGTH
import malteish.athlete.plan.Session
import malteish.athlete.plan.SessionKind
import malteish.athlete.plan.Step
import malteish.athlete.plan.StepType
import malteish.athlete.recording.IntervalProgram
import malteish.athlete.recording.Sport
import org.junit.Test

class RunningTest {
    private val today = LocalDate.parse("2027-02-03") // Wednesday
    private fun recorded(offset: Long, metres: Double, id: String = "r$offset") =
        RunEntry(today.plusDays(offset), Running(600_000, metres), ActivityRef(KIND_ENDURANCE, id))

    private fun movement(id: String, sport: Sport, metres: Double?) =
        Activity(id, KIND_ENDURANCE, today, "UTC", 0, true, false, sport, activeMs = 600_000, distanceM = metres)

    @Test
    fun onlyFinishedTrainingAndOnlyRunningPartsOfOneMixedTraining() {
        val run = movement("first", Sport.RUNNING, 1_000.0)
        val walk = movement("walk", Sport.WALKING, 600.0)
        val second = movement("second", Sport.RUNNING, 2_500.0)
        val mixed = Activity("gym", KIND_STRENGTH, today, "UTC", 0, true, false, movements = listOf(run, walk, second))
        assertNull(walk.loggedRun(emptySet()))
        assertNull(mixed.copy(finished = false).loggedRun(emptySet()))
        val entry = assertNotNull(mixed.loggedRun(emptySet()))
        assertEquals(ActivityRef(KIND_STRENGTH, "gym"), entry.ref)
        assertEquals(Running(1_200_000, 3_500.0), entry.amount)
        val missing = mixed.copy(movements = listOf(run, second.copy(distanceM = null))).loggedRun(emptySet())!!.amount
        assertNull(missing.distance)
        assertEquals(1_000.0, missing.metres)
    }

    @Test
    fun aMixedTotalIsNotARunDistanceAndASpeedAloneIsNotADistance() {
        val mixed = movement("first", Sport.RUNNING, 1_500.0).copy(program = IntervalProgram.decode("walk 200; run 400"))
        val amount = mixed.loggedRun(emptySet())!!.amount
        assertEquals(400_000L, amount.ms)
        assertTrue(amount.mixedDistance)
        assertNull(amount.distance)
        assertNull(mixed.copy(activeMs = 199_000).loggedRun(emptySet()))
        val speed = movement("speed", Sport.RUNNING, 1_500.0).copy(speedKmh = "9")
        assertNull(speed.loggedRun(setOf("speed"))!!.amount.distance)
        assertEquals(1_500.0, speed.loggedRun(emptySet())!!.amount.distance)
        assertNull(speed.copy(distanceM = 0.0).loggedRun(emptySet())!!.amount.distance)
    }

    @Test
    fun onlyExplicitRunTargetsCountAndUnknownPortionsRemainUnknown() {
        val run = Step("r", StepType.INTERVAL, "run", distanceMeters = 1_500)
        val walk = Step("w", StepType.INTERVAL, "walk", durationSeconds = 120)
        val group = Step("g", StepType.REPEAT, count = 3, steps = listOf(run, walk))
        val session = Session("run", "Run", SessionKind.ENDURANCE, "run", today.toString(), steps = listOf(group))
        assertEquals(Running(0, 4_500.0, missingTime = true), session.plannedRun()!!.amount)
        val timed = Step("t", StepType.INTERVAL, "run", durationSeconds = 60, paceSecondsPerKm = 300)
        val partial = session.copy(steps = listOf(group, timed)).plannedRun()!!.amount
        assertNull(partial.distance)
        assertEquals(4_500.0, partial.metres)
        assertEquals(60_000L, partial.ms)
        assertNull(session.copy(steps = listOf(walk)).plannedRun())
        assertNull(session.copy(steps = emptyList()).plannedRun()!!.amount.distance)
        assertEquals(Running(0, 3_000.0, missingTime = true), routineRunning("RUNNING", "2x(run 1500m; walk 60)"))
    }

    @Test
    fun comparisonUsesOnlyThePreviousThirtyDatesAndStrictlyMoreThanTenPercent() {
        val log = listOf(recorded(-31, 12_000.0), recorded(-30, 5_000.0), recorded(-1, 4_000.0),
            recorded(-1, 3_000.0, "other"), recorded(0, 20_000.0), recorded(1, 8_000.0))
        val window = RunWindow(recorded(0, 5_500.0), log)
        assertEquals(3, window.previous.size)
        assertEquals(2, window.days)
        assertNull(window.compare(null, today))
        assertNull(window.compare(window.fingerprint, today.minusDays(1)))
        val result = assertNotNull(window.compare(window.fingerprint, today))
        assertEquals(today.minusDays(30), result.reference.date)
        assertEquals(500.0, result.deltaM)
        assertEquals(10.0, result.percent)
        assertFalse(result.aboveTen)
        val planned = RunWindow(RunEntry(today, Running(metres = 5_500.1, missingTime = true)), log.reversed())
        assertTrue(planned.compare(window.fingerprint, today)!!.aboveTen)
        val shorter = RunWindow(recorded(0, 4_500.0), log)
        assertEquals(-10.0, shorter.compare(window.fingerprint, today)!!.percent)
    }

    @Test
    fun gapsDeletionsAndLateEntriesInvalidateTheComparison() {
        val target = recorded(0, 4_000.0)
        val first = recorded(-5, 5_000.0)
        val second = recorded(-1, 5_000.0)
        val window = RunWindow(target, listOf(first, second))
        val confirmation = window.fingerprint
        assertEquals(second, window.compare(confirmation, today)!!.reference)
        assertNull(RunWindow(target, listOf(first)).compare(confirmation, today))
        assertNull(RunWindow(target, listOf(first, second, recorded(-2, 1_000.0))).compare(confirmation, today))
        assertNull(RunWindow(target, listOf(first, recorded(-1, 4_900.0))).compare(confirmation, today))
        val gap = RunWindow(target, listOf(first, recorded(-1, 0.0)))
        assertEquals(1, gap.missing)
        assertNull(gap.compare(gap.fingerprint, today))
        val empty = RunWindow(target, emptyList())
        assertNull(empty.compare(empty.fingerprint, today))
        assertNull(RunWindow(recorded(0, 0.0), listOf(first, second)).compare(confirmation, today))
    }

    @Test
    fun partialValidityMultipleRunsAndIndependentUnknownDimensions() {
        val limit = TrainingLimit("one", RunMeasure.DAYS, 1, today, today.plusDays(2), "Self")
        val log = listOf(recorded(-1, 1_000.0), recorded(0, 2_000.0), recorded(0, 4_000.0, "other"))
        val open = listOf(RunEntry(today.plusDays(2), Running(300_000, missingDistance = true)), recorded(3, 5_000.0))
        val days = limit.forWeek(today, log, open)!!
        assertEquals(LimitTotal(1.0, false), days.recorded)
        assertEquals(LimitTotal(2.0, false), days.includingPlan)
        assertFalse(days.exceeded)
        assertTrue(days.conflict)
        val minutes = limit.copy(measure = RunMeasure.MINUTES, maximum = 25).forWeek(today, log, open)!!
        assertFalse(minutes.conflict)
        assertEquals(25.0, minutes.includingPlan.value)
        val km = limit.copy(measure = RunMeasure.KILOMETRES, maximum = 5_999).forWeek(today, log, open)!!
        assertEquals(LimitTotal(6_000.0, true), km.includingPlan)
        assertTrue(km.exceeded)
        assertNull(limit.forWeek(today.plusWeeks(1), log, open))
    }

    @Test
    fun expiredLimitsStayInTheCorrectedLogByCalendarWeek() {
        val rule = TrainingLimit("none", RunMeasure.DAYS, 0, today.minusWeeks(1), today, "Note")
        val log = listOf(recorded(-3, 1_000.0), recorded(-2, 1_000.0), recorded(1, 1_000.0))
        val rows = violations(listOf(rule), log)
        assertEquals(listOf(today.minusDays(2), rule.start), rows.map { it.first })
        assertEquals(listOf(today, today.minusDays(3)), rows.map { it.last })
        assertTrue(violations(listOf(rule), log.takeLast(1)).isEmpty())
    }

    @Test
    fun thresholdsAreValidatedInTheirOwnUnits() {
        assertEquals(0L, RunMeasure.DAYS.parse("0"))
        assertNull(RunMeasure.DAYS.parse("8"))
        assertNull(RunMeasure.MINUTES.parse("2.5"))
        assertNull(RunMeasure.MINUTES.parse("-1"))
        assertEquals(1_025L, RunMeasure.KILOMETRES.parse("1,025"))
        assertNull(RunMeasure.KILOMETRES.parse("1.0001"))
        assertNull(RunMeasure.KILOMETRES.parse("NaN"))
    }
}
