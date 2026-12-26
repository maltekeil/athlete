package malteish.athlete.plan

import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import malteish.athlete.data.EnduranceRow
import malteish.athlete.data.TrainingLog
import malteish.athlete.data.TrainingPart
import malteish.athlete.data.TrainingSpan
import malteish.athlete.recording.Sport
import malteish.athlete.strength.LoggedSet
import malteish.athlete.strength.SetFlags
import malteish.athlete.strength.SetValues
import malteish.athlete.strength.StrengthData
import malteish.athlete.strength.Workout
import malteish.athlete.strength.WorkoutEntry
import malteish.athlete.strength.WorkoutState
import malteish.athlete.strength.asRoutine
import malteish.athlete.strength.asStep
import org.junit.Test

class TrainingRowsTest {
    private val hour = 3_600_000L
    private val dayMs = 24 * hour
    private fun set(id: String, at: Long, kg: Long = 40) = LoggedSet(id, SetValues(kg * 1000, 8), null, SetFlags(), at)
    private fun entry(id: String, ref: String, vararg sets: LoggedSet) = WorkoutEntry(id, ref, sets = sets.toList())
    private fun workout(id: String, start: Long, day: String, vararg entries: WorkoutEntry, state: WorkoutState = WorkoutState.FINISHED) =
        Workout(id, state, start, if (state == WorkoutState.FINISHED) start + hour else null, "UTC", day, entries = entries.toList())
    private fun run(id: String, start: Long, day: String) = EnduranceRow(
        id, "RUNNING", false, "FINISHED", start, start + 600_000, "UTC", day, false, null, 600_000, 600_000, 1500.0, null, null, 1,
    )

    @Test
    fun movementsStandBetweenTheExercisesTheyWereDoneBetween() {
        val entries = listOf(entry("a", "x", set("1", 100)), entry("b", "y", set("2", 400)), entry("c", "z"))
        val rows = trainingRows(entries, listOf(Move("late", 500), Move("warm", 0), Move("mid", 200)))
        assertEquals(listOf(
            TrainingRow.Moved("warm"), TrainingRow.Sets("a"), TrainingRow.Moved("mid"), TrainingRow.Sets("b"), TrainingRow.Moved("late"), TrainingRow.Sets("c"),
        ), rows)
    }

    @Test
    fun lateHandstandStaysBeforeTheRunWhenNewSetsAndMovementsArrive() {
        val bike = TrainingRow.Moved("bike")
        val run = TrainingRow.Moved("run")
        val handstand = TrainingRow.Sets("handstand")
        val bench = TrainingRow.Sets("bench")
        val moves = listOf(Move("bike", 10), Move("run", 30))
        val planned = listOf(entry("handstand", "x"), entry("bench", "y"))
        assertEquals(listOf(bike, run, handstand, bench), trainingRows(planned, moves))
        val chosen = listOf(bike, handstand, run, bench)
        val order = chosen.map { it.key }
        assertEquals(chosen, trainingRows(planned, moves, order = order))
        val late = listOf(entry("handstand", "x", set("1", 80)), entry("bench", "y", set("2", 60)))
        assertEquals(chosen, trainingRows(late, moves, order = order))
        val added = trainingRows(late + entry("new", "x"), moves + Move("walk", 90), order = order)
        assertEquals(chosen + TrainingRow.Moved("walk") + TrainingRow.Sets("new"), added)
        assertEquals(chosen - bench, trainingRows(late.take(1), moves, order = order))
    }

    @Test
    fun movingAPlannedCardKeepsItsPlaceWhenRecordedEvenWithIdenticalIds() {
        val entries = listOf(entry("same", "x"))
        val plan = listOf(RoutineExercise(sport = "RUNNING"), RoutineExercise(exercise = "x", sets = 1))
        val order = listOf(TrainingRow.Sets("same"), TrainingRow.Planned(0)).map { it.key }
        assertEquals(order, trainingRows(entries, emptyList(), plan, order = order).map { it.key })
        val moves = listOf(Move("same", 1, step = 0))
        val expected = listOf(TrainingRow.Sets("same"), TrainingRow.Moved("same"))
        assertEquals(expected, trainingRows(entries, moves, plan, order = order))
        assertEquals(expected, trainingRows(entries, moves, order = order + order + "unknown"))
    }

    @Test
    fun plannedMovementsWaitAtTheirPlaceUntilTheyAreRecorded() {
        val plan = listOf(RoutineExercise(sport = "RUNNING"), RoutineExercise(exercise = "x", sets = 3), RoutineExercise(sport = ROWING))
        val entries = listOf(entry("a", "x"))
        val prescriptions = mapOf("a" to 0)
        assertEquals(listOf(TrainingRow.Planned(0), TrainingRow.Sets("a"), TrainingRow.Planned(2)), trainingRows(entries, emptyList(), plan, prescriptions))
        assertEquals(
            listOf(TrainingRow.Moved("r"), TrainingRow.Sets("a"), TrainingRow.Planned(2)),
            trainingRows(entries, listOf(Move("r", 0, step = 0)), plan, prescriptions),
        )
    }

    private val mixed = workout("mixed", 10 * dayMs, "2026-12-21", entry("a", "x", set("1", 10 * dayMs + 1_000_000)), entry("skipped", "y"))
    private val log = TrainingLog(parts = listOf(TrainingPart("warm", "mixed", false, true, "main")),
        spans = listOf(TrainingSpan("s", "mixed", "a", 10 * dayMs + 600_000, 10 * dayMs + 1_000_000)))
    private fun activities(vararg workouts: Workout) =
        Activity.build(listOf(run("warm", 10 * dayMs, "2026-12-21"), run("solo", 8 * dayMs, "2026-12-19")), emptyList(), StrengthData(workouts = workouts.toList()), log)

    @Test
    fun theLastTrainingIncludesItsMovementsAndSkipsEmptyAndRunningOnes() {
        val all = activities(
            mixed, workout("empty", 11 * dayMs, "2026-12-22", entry("e", "x")), workout("now", 12 * dayMs, "2026-12-23", entry("n", "x"), state = WorkoutState.ACTIVE),
        )
        val last = lastTraining(all)!!
        assertEquals("mixed", last.id)
        assertEquals(listOf("RUNNING", null, null), last.asRoutine("Again", log).exercises.map { it.sport })
        assertEquals(listOf(null, "x", "y"), last.asRoutine("Again", log).exercises.map { it.exercise })
        assertNull(lastTraining(emptyList()))
    }

    @Test
    fun aMovementOnItsOwnCanBeRepeatedToo() {
        val solo = activities().single { it.id == "solo" }
        assertEquals(solo, lastTraining(listOf(solo)))
        assertEquals("RUNNING", solo.asStep().sport)
    }

    @Test
    fun recentExercisesAreNewestFirstAndListedOnce() {
        val older = workout("older", 9 * dayMs, "2026-12-20", entry("o1", "x", set("2", 9 * dayMs + 1, kg = 30)), entry("o2", "z", set("3", 9 * dayMs + 2)))
        val recent = recentExercises(activities(mixed, older))
        assertEquals(listOf("x", "RUNNING", "z"), recent.map { it.key })
        assertEquals(40_000L, recent.first().values?.loadMilli)
        assertEquals(LocalDate.parse("2026-12-21"), recent.first().date)
        assertEquals("warm", recent[1].movement?.id)
        assertEquals(1, recentExercises(activities(mixed, older), limit = 1).size)
    }

    @Test
    fun theWeekCountsTrainingsAndTimeFromMondayToSunday() {
        // Exercise time as in every other list; only a training without single times counts from start to end.
        val plain = workout("plain", 11 * dayMs, "2026-12-22", entry("p", "x", set("2", 11 * dayMs + 1)))
        val week = trainingWeek(activities(mixed, plain), LocalDate.parse("2026-12-23"))
        assertEquals(LocalDate.parse("2026-12-21"), week.days.first())
        assertEquals(setOf(LocalDate.parse("2026-12-21"), LocalDate.parse("2026-12-22")), week.trained)
        assertEquals(2, week.count)
        assertEquals(400_000 + hour, week.totalMs)
    }

    @Test
    fun movementsKeepRowingApartFromOtherSports() {
        assertEquals(ROWING, movementKey(Sport.OTHER, rowing = true))
        assertEquals("OTHER", movementKey(Sport.OTHER, rowing = false))
    }
}
