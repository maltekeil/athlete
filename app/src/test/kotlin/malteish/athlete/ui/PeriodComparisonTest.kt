package malteish.athlete.ui

import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import malteish.athlete.data.EnduranceRow
import malteish.athlete.data.SessionCorrectionEntity
import malteish.athlete.data.StoredCorrection
import malteish.athlete.data.TrainingLog
import malteish.athlete.data.TrainingPart
import malteish.athlete.data.TrainingSpan
import malteish.athlete.plan.Activity
import malteish.athlete.plan.MeasurementProfile
import malteish.athlete.plan.TableCsv
import malteish.athlete.recording.IntervalProgram
import malteish.athlete.recording.Movement
import malteish.athlete.recording.ProgramNode
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.LoggedSet
import malteish.athlete.strength.SetFlags
import malteish.athlete.strength.SetValues
import malteish.athlete.strength.StrengthCorrection
import malteish.athlete.strength.StrengthData
import malteish.athlete.strength.StrengthField
import malteish.athlete.strength.Workout
import malteish.athlete.strength.WorkoutEntry
import malteish.athlete.strength.WorkoutState
import org.junit.Test

class PeriodComparisonTest {
    private val catalogue = Catalogue(emptyList())
    private val today = LocalDate.of(2026, 3, 31)
    private val a = ComparisonPeriod.fourWeeksEnding(today)
    private val b = ComparisonPeriod.fourWeeksEnding(a.from.minusDays(1))
    private val minute = 60_000L
    private val run = EnduranceRow(
        "run", "RUNNING", false, "FINISHED", 10 * minute, 25 * minute, "UTC", today.toString(), true,
        null, 15 * minute, 15 * minute, 3000.0, null, null, 0,
    )
    private val weights = catalogue.active("en").first { it.profile == MeasurementProfile.WEIGHT_REPS }.ref
    private fun set(id: String, reps: Int, flags: SetFlags = SetFlags()) = LoggedSet(id, SetValues(reps = reps), flags = flags, confirmedUtcMs = minute)
    private val workout = Workout(
        "w", WorkoutState.FINISHED, 0L, 30 * minute, "UTC", today.toString(), note = "Private text",
        entries = listOf(WorkoutEntry("e", weights, sets = listOf(
            set("s", 10), set("warm", 8, SetFlags(warmup = true)), set("drop", 3, SetFlags(drop = true)), set("gone", 9),
        ))),
        corrections = listOf(
            StrengthCorrection("c", "s", StrengthField.REPS, "7", 8),
            StrengthCorrection("x", "gone", StrengthField.WITHDRAWN, "true", 9),
        ),
    )
    private fun PeriodTotals.total(metric: PeriodMetric) = amount(metric, weekly = false)
    private fun totals(acts: List<Activity>, period: ComparisonPeriod = a) = periodTotals(period, acts, catalogue)

    @Test
    fun defaultsAreAdjacentAndFollowInclusiveLocalDatesEvenAcrossClockChanges() {
        assertEquals(28, a.days)
        assertEquals(28, b.days)
        assertEquals(today.minusDays(55), b.from)
        val rows = listOf(a.to, a.from, b.to, b.from, a.to.plusDays(1), b.from.minusDays(1)).mapIndexed { i, date ->
            run.copy(id = "s$i", localDate = date.toString())
        }
        val acts = Activity.build(rows + run.copy(state = "INTERRUPTED"), emptyList(), null)
        assertEquals(2.0, totals(acts).total(PeriodMetric.TRAININGS))
        assertEquals(2.0, totals(acts, b).total(PeriodMetric.TRAINING_DAYS))
        assertEquals(1.0, totals(acts, ComparisonPeriod(today, today)).total(PeriodMetric.TRAININGS))
        val reversed = ComparisonPeriod(today, today.minusDays(1))
        assertFalse(reversed.valid)
        assertFailsWith<IllegalArgumentException> { totals(acts, reversed) }
    }

    @Test
    fun oneMixedTrainingCountsOnceWithUnionTimeAndCorrectedSetsAndDistance() {
        val log = TrainingLog(
            parts = listOf(TrainingPart("run", "w", false, false, "main"), TrainingPart("pulse", "w", true, true, "main")),
            spans = listOf(TrainingSpan("span", "w", "e", 0, 20 * minute)),
        )
        val correction = StoredCorrection(SessionCorrectionEntity("d", "run", "DISTANCE_M", "2500", 40 * minute, null), 1)
        val activities = Activity.build(listOf(run, run.copy(id = "pulse")), listOf(correction), StrengthData(workouts = listOf(workout)), log)
        val totals = totals(activities)
        assertEquals(1.0, totals.total(PeriodMetric.TRAININGS))
        assertEquals(1.0, totals.total(PeriodMetric.WITH_STRENGTH))
        assertEquals(1.0, totals.total(PeriodMetric.WITH_ENDURANCE))
        assertEquals(25.0, totals.total(PeriodMetric.EXERCISE_TIME))
        assertEquals(20.0, totals.total(PeriodMetric.STRENGTH_TIME))
        assertEquals(15.0, totals.total(PeriodMetric.AEROBIC))
        assertEquals(2.5, totals.total(PeriodMetric.DISTANCE))
        assertEquals(1.0, totals.total(PeriodMetric.WORKING_SETS))
        assertEquals(10.0, totals.total(PeriodMetric.REPETITIONS))
        assertFalse(TableCsv.write(PeriodComparison(totals, totals, false).table()).contains("Private text"))
    }

    @Test
    fun noPartialDistanceForAMixedTrainingAndNoFalseZeroForMissingTime() {
        val log = TrainingLog(parts = listOf("run", "second").map { TrainingPart(it, "w", false, false, "main") })
        val second = run.copy(id = "second", distanceM = null, activeMs = null, manual = false)
        val activities = Activity.build(listOf(run, second), emptyList(), StrengthData(workouts = listOf(workout)), log)
        val result = totals(activities)
        assertEquals(3000.0, activities.single().distanceM)
        assertEquals(PeriodValue(null, 1, 2), result.values.getValue(PeriodMetric.DISTANCE))
        assertEquals(PeriodValue(null, 1, 2), result.values.getValue(PeriodMetric.AEROBIC))
        assertNull(result.total(PeriodMetric.EXERCISE_TIME))
        assertNull(result.total(PeriodMetric.STRENGTH_TIME))
        assertNull(result.total(PeriodMetric.WALK))
        assertEquals(1.0, result.total(PeriodMetric.WITH_ENDURANCE))
        val report = PeriodComparison(result, totals(Activity.build(listOf(run), emptyList(), null)), false)
        assertNull(report.difference(PeriodMetric.DISTANCE))
        val csv = TableCsv.write(report.table())
        assertTrue(csv.contains("distance,km,${a.from},${a.to},,1,2,${a.from},${a.to},3,1,1,\n"))
    }

    @Test
    fun untimedSetsInAMixedTrainingLeaveEnduranceAndSetCountsUsable() {
        val log = TrainingLog(parts = listOf(TrainingPart("run", "w", false, false, "main")))
        val acts = Activity.build(listOf(run), emptyList(), StrengthData(workouts = listOf(workout)), log)
        val result = totals(acts)
        assertNull(result.total(PeriodMetric.EXERCISE_TIME))
        assertNull(result.total(PeriodMetric.STRENGTH_TIME))
        assertEquals(15.0, result.total(PeriodMetric.RUN))
        assertEquals(1.0, result.total(PeriodMetric.WORKING_SETS))
    }

    @Test
    fun clearingOneValueLeavesTheOtherMetricsAndTheWorkingSetCountIntact() {
        val removed = StrengthCorrection("removed", "s", StrengthField.REPS, null, 11)
        val changed = workout.copy(corrections = workout.corrections + removed)
        val result = totals(Activity.build(emptyList(), emptyList(), StrengthData(workouts = listOf(changed))))
        assertEquals(PeriodValue(null, 1, 2), result.values.getValue(PeriodMetric.REPETITIONS))
        assertEquals(1.0, result.total(PeriodMetric.WORKING_SETS))
        assertEquals(30.0, result.total(PeriodMetric.EXERCISE_TIME))
        assertEquals(30.0, result.total(PeriodMetric.STRENGTH_TIME))
    }

    @Test
    fun runWalkRestAndTimeAfterTheProgramUseTheSameVolumesAsTheWeek() {
        val steps = IntervalProgram(listOf(
            ProgramNode.Step(Movement.RUN, 300), ProgramNode.Step(Movement.HIKE, 120),
            ProgramNode.Step(Movement.REST, 180), ProgramNode.Step(Movement.BIKE, 60),
        ))
        val result = totals(Activity.build(listOf(run.copy(program = steps.encode())), emptyList(), null))
        assertEquals(9.0, result.total(PeriodMetric.RUN))
        assertEquals(2.0, result.total(PeriodMetric.WALK))
        assertEquals(1.0, result.total(PeriodMetric.OTHER_CARDIO))
        assertEquals(12.0, result.total(PeriodMetric.AEROBIC))
    }

    @Test
    fun unequalLengthsCanCompareRatesAndCsvKeepsTheSameSelection() {
        val rows = listOf(run, run.copy(id = "same day"), run.copy(id = "before", localDate = b.to.toString()))
        val acts = Activity.build(rows, emptyList(), null)
        val first = totals(acts)
        val second = totals(acts, ComparisonPeriod(b.to.minusDays(6), b.to))
        assertEquals(1.0, first.total(PeriodMetric.TRAINING_DAYS))
        assertEquals(0.0, first.total(PeriodMetric.WALK))
        assertEquals(1.0, PeriodComparison(first, second, false).difference(PeriodMetric.TRAININGS))
        val report = PeriodComparison(first, second, true)
        assertEquals(-0.5, report.difference(PeriodMetric.TRAININGS))
        val csv = TableCsv.write(report.table())
        assertTrue(csv.contains("trainings,count/week,${a.from},${a.to},0.5,,,${second.period.from},${b.to},1,,,-0.5"))
        assertTrue(csv.contains("# view: period-comparison"))
    }

    @Test
    fun emptyPeriodsAndTimedExercisesAreNotZeroMinutesOrZeroRepetitions() {
        val timed = catalogue.active("en").first { it.profile == MeasurementProfile.TIME }.ref
        val hold = LoggedSet("hold", SetValues(durationS = 30), confirmedUtcMs = 10)
        val performed = workout.copy(entries = listOf(WorkoutEntry("entry", timed, sets = listOf(hold))))
        val activities = Activity.build(emptyList(), emptyList(), StrengthData(workouts = listOf(
            performed, workout.copy(id = "empty", entries = emptyList()), workout.copy(id = "active", state = WorkoutState.ACTIVE),
        )))
        val first = totals(activities)
        val second = totals(activities, b)
        assertEquals(1.0, first.total(PeriodMetric.TRAININGS))
        assertNull(first.total(PeriodMetric.REPETITIONS))
        assertNull(first.total(PeriodMetric.AEROBIC))
        assertTrue(second.empty)
        assertNull(second.total(PeriodMetric.EXERCISE_TIME))
        assertNull(PeriodComparison(first, second, false).difference(PeriodMetric.TRAININGS))
    }
}
