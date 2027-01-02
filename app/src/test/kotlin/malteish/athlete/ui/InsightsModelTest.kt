package malteish.athlete.ui

import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import malteish.athlete.data.EnduranceRow
import malteish.athlete.data.TrainingLog
import malteish.athlete.data.TrainingPart
import malteish.athlete.plan.Activity
import malteish.athlete.plan.MeasurementProfile
import malteish.athlete.plan.ROWING
import malteish.athlete.plan.trainingWeek
import malteish.athlete.recording.IntervalProgram
import malteish.athlete.recording.Movement
import malteish.athlete.recording.ProgramNode
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.LoggedSet
import malteish.athlete.strength.SetFlags
import malteish.athlete.strength.SetValues
import malteish.athlete.strength.StrengthData
import malteish.athlete.strength.Workout
import malteish.athlete.strength.WorkoutEntry
import malteish.athlete.strength.WorkoutState
import malteish.athlete.ui.strength.ProgressMetric
import malteish.athlete.ui.strength.value
import org.junit.Test

class InsightsModelTest {
    private val minute = 60_000L
    private val today = LocalDate.parse("2026-12-23") // a Wednesday
    private val catalogue = Catalogue(emptyList())
    private fun refs(profile: MeasurementProfile) = catalogue.active("en").filter { it.profile == profile }.map { it.ref }
    private val weights = refs(MeasurementProfile.WEIGHT_REPS)
    private val body = refs(MeasurementProfile.BODYWEIGHT_REPS).first()
    private val timed = refs(MeasurementProfile.TIME).first()

    private fun at(day: String) = LocalDate.parse(day).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() + 600 * minute
    private fun kg(load: Long?, reps: Int = 8, warmup: Boolean = false) = SetValues(load?.times(1000), reps) to SetFlags(warmup = warmup)
    private fun workout(id: String, day: String, vararg exercises: Pair<String, List<Pair<SetValues, SetFlags>>>): Workout {
        var time = at(day)
        return Workout(id, WorkoutState.FINISHED, at(day), at(day) + 60 * minute, "UTC", day, entries = exercises.mapIndexed { i, (ref, sets) ->
            WorkoutEntry("$id-$i", ref, sets = sets.mapIndexed { n, (values, flags) -> time += minute; LoggedSet("$id-$i-$n", values, null, flags, time) })
        })
    }
    private fun moved(id: String, day: String, minutes: Long, sport: String = "RUNNING", program: String? = null) = EnduranceRow(
        id, sport, false, "FINISHED", at(day), at(day) + minutes * minute, "UTC", day, false, program, minutes * minute, minutes * minute, null, null, null, 1,
    )
    private fun build(workouts: List<Workout> = emptyList(), moves: List<EnduranceRow> = emptyList(), parts: List<TrainingPart> = emptyList()) =
        Activity.build(moves, emptyList(), StrengthData(workouts = workouts), TrainingLog(parts = parts))
    private fun StrengthTrend.values() = days.map { it.value(metric) }

    @Test
    fun strengthShowsTheHighestLoadPerTrainingWithoutWarmUps() {
        val x = weights[0]
        val trend = strengthTrends(build(listOf(
            workout("a", "2026-12-07", x to listOf(kg(90, warmup = true), kg(50), kg(45))),
            workout("b", "2026-12-21", x to listOf(kg(55), kg(60))),
        )), catalogue, today).single()
        assertEquals(ProgressMetric.TOP_LOAD, trend.metric)
        assertEquals(listOf<Double?>(50.0, 60.0), trend.values())
    }

    @Test
    fun strengthListsTheThreeMostRecentExercises() {
        val (a, b, c, d) = weights
        val all = build(listOf(
            workout("old", "2026-12-14", a to listOf(kg(10)), b to listOf(kg(20))),
            workout("new", "2026-12-21", c to listOf(kg(30)), d to listOf(kg(40)), a to listOf(kg(12, warmup = true))),
        ))
        assertEquals(listOf(a, d, c), strengthTrends(all, catalogue, today).map { it.exercise.ref })
        // The warm-up alone adds no value to the first exercise.
        assertEquals(listOf<Double?>(10.0), strengthTrends(all, catalogue, today).first().values())
    }

    @Test
    fun aHangWithAddedWeightDoesNotReplaceTheLongestTimeWithoutIt() {
        val hang = "athlete:dead-hang"
        fun held(load: Long?, seconds: Int) = SetValues(load, durationS = seconds) to SetFlags()
        fun trend(vararg last: Pair<SetValues, SetFlags>) = strengthTrends(build(listOf(
            workout("a", "2026-12-14", hang to listOf(held(null, 60))), workout("b", "2026-12-21", hang to last.toList()),
        )), catalogue, today).single()
        val mixed = trend(held(10_000, 30), held(-20_000, 90), held(null, 65))
        assertEquals(ProgressMetric.UNLOADED_DURATION, mixed.metric)
        assertEquals(listOf<Double?>(60.0, 65.0), mixed.values())
        val loaded = trend(held(10_000, 30))
        assertEquals(ProgressMetric.TOP_LOAD, loaded.metric)
        assertEquals(listOf<Double?>(10.0), loaded.values())
    }

    @Test
    fun repsOrTimeStandInForAMissingLoad() {
        val all = build(listOf(
            workout("a", "2026-12-14", body to listOf(kg(null, 10), kg(null, 9)), timed to listOf(SetValues(durationS = 30) to SetFlags())),
            workout("b", "2026-12-21", body to listOf(kg(5, 8), kg(null, 8)), timed to listOf(SetValues(durationS = 45) to SetFlags())),
        ))
        val trends = strengthTrends(all, catalogue, today).associateBy { it.exercise.ref }
        assertEquals(ProgressMetric.TOTAL_REPS, trends.getValue(body).metric)
        assertEquals(listOf<Double?>(19.0, 16.0), trends.getValue(body).values())
        assertEquals(ProgressMetric.MAX_DURATION, trends.getValue(timed).metric)
        assertEquals(listOf<Double?>(30.0, 45.0), trends.getValue(timed).values())
    }

    @Test
    fun oneTrainingGivesOneValue() {
        val all = build(listOf(workout("a", "2026-12-21", weights[0] to listOf(kg(50)))))
        assertEquals(listOf<Double?>(50.0), strengthTrends(all, catalogue, today).single().values())
        assertNull(movementTrend(all, today))
    }

    @Test
    fun nothingRecordedGivesNothingToShow() {
        assertTrue(strengthTrends(emptyList(), catalogue, today).isEmpty())
        assertNull(movementTrend(emptyList(), today))
        assertEquals(0, trainingWeek(emptyList(), today).count)
        assertTrue(strengthTrends(build(listOf(workout("empty", "2026-12-21"))), catalogue, today).isEmpty())
    }

    @Test
    fun weeksRunFromMondayToSundayAndOlderOnesAreLeftOut() {
        val trend = movementTrend(build(moves = listOf(
            moved("before", "2026-11-01", 99), moved("first", "2026-11-02", 10),
            moved("sunday", "2026-12-20", 20), moved("monday", "2026-12-21", 30), moved("again", "2026-12-23", 5),
        )), today)!!
        assertEquals(INSIGHT_WEEKS, trend.weeks.size)
        assertEquals(LocalDate.parse("2026-11-02"), trend.weeks.first().start)
        assertEquals(listOf(10L, 0, 0, 0, 0, 0, 20, 35), trend.weeks.map { it.ms / minute })
        val old = build(listOf(workout("old", "2026-11-01", weights[0] to listOf(kg(50)))))
        assertTrue(strengthTrends(old, catalogue, today).isEmpty())
    }

    @Test
    fun aMovementInsideATrainingCountsOnce() {
        val all = build(
            listOf(workout("mixed", "2026-12-21", weights[0] to listOf(kg(50)))), listOf(moved("warm", "2026-12-21", 12), moved("solo", "2026-12-22", 20)),
            listOf(TrainingPart("warm", "mixed", false, false, "main")),
        )
        assertEquals(32, movementTrend(all, today)!!.weeks.last().ms / minute)
        val week = trainingWeek(all, today)
        assertEquals(2, week.count)
        assertEquals(listOf("mixed"), week.on(LocalDate.parse("2026-12-21")).map { it.id })
        assertEquals(week.totalMs, week.days.sumOf { day -> trainingWeek(all, today).on(day).sumOf { it.loadDurationMs ?: 0 } })
    }

    @Test
    fun runningComesFirstThenTheMovementWithTheMostTime() {
        val rides = listOf(moved("ride", "2026-12-21", 60, "CYCLING"), moved("row", "2026-12-22", 70, "OTHER"))
        val parts = listOf(TrainingPart("row", "w", false, false, "main", rowing = true))
        val owner = listOf(workout("w", "2026-12-22", weights[0] to listOf(kg(50))))
        assertEquals(ROWING, movementTrend(build(owner, rides, parts), today)!!.key)
        assertEquals("RUNNING", movementTrend(build(owner, rides + moved("run", "2026-12-23", 5), parts), today)!!.key)
    }

    @Test
    fun otherMovementsFollowTheirIntervalStepsToo() {
        fun steps(vararg s: Pair<Movement, Int>) = IntervalProgram(s.map { ProgramNode.Step(it.first, it.second) }).encode()
        // 10 min bike, 5 min walk, 5 min rest; stopped 4 min after the last step.
        val ride = moved("b", "2026-12-21", 24, "CYCLING", steps(Movement.BIKE to 600, Movement.WALK to 300, Movement.REST to 300))
        val trend = movementTrend(build(moves = listOf(ride)), today)!!
        assertEquals("CYCLING", trend.key)
        assertEquals(14, trend.weeks.last().ms / minute)
        // Stopped early: only the steps that were reached.
        assertEquals(8, movementTrend(build(moves = listOf(ride.copy(activeMs = 8 * minute))), today)!!.weeks.last().ms / minute)
        val row = moved("r", "2026-12-21", 15, "OTHER", steps(Movement.ROW to 300, Movement.REST to 300, Movement.OTHER to 300))
        val rowed = movementTrend(build(listOf(workout("w", "2026-12-21")), listOf(row), listOf(TrainingPart("r", "w", false, false, "main", rowing = true))), today)!!
        assertEquals(ROWING to 10L, rowed.key to rowed.weeks.last().ms / minute)
    }

    @Test
    fun failedAttemptsNeitherRaiseTheLineNorChangeWhatItShows() {
        val x = weights[0]
        val trend = strengthTrends(build(listOf(
            workout("a", "2026-12-07", x to listOf(kg(50), kg(70, reps = 0))), workout("b", "2026-12-14", x to listOf(kg(70, reps = 0))),
            workout("c", "2026-12-21", x to listOf(kg(55))),
        )), catalogue, today).single()
        assertEquals(ProgressMetric.TOP_LOAD, trend.metric)
        assertEquals(listOf<Double?>(50.0, 55.0), trend.values())
    }

    @Test
    fun hoursAppearOnlyFromOneHourOn() {
        assertEquals(0L to 42L, Format.hoursMinutes(42 * minute + 59_000))
        assertEquals(0L to 59L, Format.hoursMinutes(60 * minute - 1))
        assertEquals(1L to 0L, Format.hoursMinutes(60 * minute))
        assertEquals(1L to 18L, Format.hoursMinutes(78 * minute))
    }

    @Test
    fun walkingBreaksAreNotRunningMinutes() {
        val program = IntervalProgram(listOf(ProgramNode.Step(Movement.RUN, 600), ProgramNode.Step(Movement.WALK, 300))).encode()
        assertEquals(10, movementTrend(build(moves = listOf(moved("r", "2026-12-21", 15, program = program))), today)!!.weeks.last().ms / minute)
    }
}
