package malteish.athlete.plan

import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import malteish.athlete.data.RoutineRow
import malteish.athlete.data.TrainingPart
import malteish.athlete.recording.Sport
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.LoggedSet
import malteish.athlete.strength.SetValues
import malteish.athlete.strength.Workout
import malteish.athlete.strength.WorkoutEntry
import malteish.athlete.strength.WorkoutState
import malteish.athlete.strength.templateMarker
import org.junit.Test

class TemplateHistoryTest {
    private val catalogue = Catalogue(emptyList())
    private val day = LocalDate.parse("2027-03-01")
    private val bench = RoutineExercise(exercise = "athlete:bench-press", sets = 3, reps = 8, loadMilli = 40_000)
    private val pullUp = RoutineExercise(exercise = "athlete:pull-up", sets = 2, reps = 5, loadMilli = 5_000)
    private val run = RoutineExercise(sport = "RUNNING", program = "run 1200")
    private val first = Routine("Push", listOf(bench, pullUp, run))
    private val second = first.copy(exercises = listOf(pullUp, bench.copy(loadMilli = 45_000)))

    private fun version(id: String, routine: Routine, from: Long?, until: Long? = null, next: String? = null) =
        RoutineRow(id, null, routine.encode(), null, from, until, next)

    private fun pin(workout: String, routine: Routine, version: String?) = RoutineRow("pin-$workout", workout, routine.encode(), version)

    private fun training(id: String, vararg sets: Pair<String, List<SetValues>>, minutes: Long? = null, planned: Boolean = true): Activity {
        val entries = sets.mapIndexed { index, (ref, values) ->
            WorkoutEntry("$id-$index", ref, sets = values.mapIndexed { n, v -> LoggedSet("$id-$index-$n", v, confirmedUtcMs = n.toLong()) },
                sourceEntryId = if (planned) templateMarker(index) else null)
        }
        val workout = Workout(id, WorkoutState.FINISHED, 0, 3_600_000, "UTC", day.toString(), entries = entries)
        val moves = listOfNotNull(minutes?.let {
            Activity("$id-run", KIND_ENDURANCE, day, "UTC", 0, true, false, sport = Sport.RUNNING, activeMs = it * 60_000, part = TrainingPart("$id-run", id, false, false, "main"))
        })
        return Activity(id, KIND_STRENGTH, day, "UTC", 0, true, false, workout = workout, movements = moves)
    }

    private fun SessionComparison.line(subject: String, quantity: String) = lines.single { it.subject == subject && it.quantity == quantity }.let { it.planned to it.actual }

    @Test
    fun aTrainingIsHeldAgainstTheVersionItWasStartedWithAndNotTheCurrentOne() {
        val history = TemplateHistory(listOf(version("v1", first, 10, 20, "v2"), version("v2", second, 20), pin("w", first, "v1")))
        val training = training("w", "athlete:bench-press" to List(3) { SetValues(42_500, 8) })
        val target = history.target(training)!!
        assertEquals(1, target.version?.number)
        assertEquals(first, target.routine)
        assertEquals(listOf("v1", "v2"), history.versions("v2").map { it.id })
        assertEquals(listOf("v1", "v2"), history.versions("v1").map { it.id })
        assertEquals(listOf("w"), history.trainings("v1", listOf(training)).map { it.id })
        assertTrue(history.trainings("v2", listOf(training)).isEmpty())
        assertTrue(history.hasPast("v2"))
        assertTrue(history.ended.isEmpty())
    }

    @Test
    fun withoutAPinnedTargetNothingIsGuessed() {
        val history = TemplateHistory(listOf(version("v1", first, null), pin("repeat", first, null), pin("old", first, null)))
        assertNull(history.target(training("free", "athlete:bench-press" to listOf(SetValues(40_000, 8)))))
        assertNull(history.target(training("repeat", "athlete:bench-press" to listOf(SetValues(40_000, 8)), planned = false)))
        // Started from a template before versions were kept: the copy is known, its version is not.
        val old = history.target(training("old", "athlete:bench-press" to listOf(SetValues(40_000, 8))))!!
        assertEquals(first, old.routine)
        assertNull(old.version)
        assertFalse(history.hasPast("v1"))
    }

    @Test
    fun oneTrainingShowsDoneLeftOutAndAdded() {
        val training = training(
            "w", "athlete:bench-press" to listOf(SetValues(40_000, 8), SetValues(45_000, 6)), "athlete:squat" to listOf(SetValues(60_000, 5)), minutes = 15,
        )
        val result = planComparison(first, listOf(training), catalogue)
        assertEquals(3.0 to 2.0, result.line("athlete:bench-press", "sets"))
        assertEquals(8.0 to 7.0, result.line("athlete:bench-press", "reps"))
        assertEquals(40.0 to 42.5, result.line("athlete:bench-press", "load"))
        assertEquals(2.0 to 0.0, result.line("athlete:pull-up", "sets"))
        assertEquals(5.0 to null, result.line("athlete:pull-up", "reps"))
        assertEquals(1200.0 to 900.0, result.line("RUNNING", "seconds"))
        assertEquals(listOf("athlete:squat"), result.extraExercises)
        assertEquals(null to 5.0, result.line("athlete:squat", "reps"))
        assertEquals(null to 60.0, result.line("athlete:squat", "load"))
        assertTrue(result.lines.none { it.quantity == "trainings" })
    }

    @Test
    fun severalTrainingsAddUpSetsAndTimesAndKeepValuesPerSet() {
        val trainings = listOf(
            training("a", "athlete:bench-press" to List(3) { SetValues(40_000, 8) }, "athlete:pull-up" to listOf(SetValues(5_000, 5), SetValues(null, 7)), minutes = 20),
            training("b", "athlete:bench-press" to List(3) { SetValues(50_000, 8) }),
        )
        val result = planComparison(first, trainings, catalogue)
        assertEquals(6.0 to 6.0, result.line("athlete:bench-press", "sets"))
        assertEquals(40.0 to 45.0, result.line("athlete:bench-press", "load"))
        assertEquals(2.0 to 1.0, result.line("athlete:pull-up", "trainings"))
        // A bodyweight set without added weight counts as zero next to a planned load.
        assertEquals(5.0 to 2.5, result.line("athlete:pull-up", "load"))
        assertEquals(2400.0 to 1200.0, result.line("RUNNING", "seconds"))
    }

    @Test
    fun blocksWithAndWithoutAddedWeightAreAveragedOnBothSides() {
        val plan = Routine("Pull", listOf(pullUp.copy(sets = 1), pullUp.copy(sets = 1, loadMilli = null)))
        val result = planComparison(plan, listOf(training("w", "athlete:pull-up" to listOf(SetValues(5_000, 5), SetValues(null, 5)))), catalogue)
        assertEquals(2.5 to 2.5, result.line("athlete:pull-up", "load"))
        val hang = RoutineExercise(exercise = "athlete:dead-hang", sets = 2, durationS = 30, loadMilli = 10_000)
        val held = planComparison(Routine("Hang", listOf(hang)), listOf(training("w", "athlete:dead-hang" to listOf(SetValues(10_000, durationS = 30), SetValues(durationS = 40)))), catalogue)
        assertEquals(10.0 to 5.0, held.line("athlete:dead-hang", "load"))
        assertEquals(30.0 to 35.0, held.line("athlete:dead-hang", "durationSeconds"))
    }

    @Test
    fun changesNameWhatIsNewLeftOutDifferentOrMoved() {
        val changes = planChanges(first, second)
        assertEquals(listOf(PlanChange(bench, bench.copy(loadMilli = 45_000)), PlanChange(run, null)), changes)
        assertTrue(reordered(first, second))
        assertFalse(reordered(first, first.copy(exercises = listOf(bench, run))))
        // The same exercise twice is matched in its order.
        val twice = Routine("Twice", listOf(bench, bench.copy(reps = 5)))
        assertEquals(listOf(PlanChange(bench.copy(reps = 5), bench.copy(reps = 6))), planChanges(twice, twice.copy(exercises = listOf(bench, bench.copy(reps = 6)))))
        assertEquals(6.5, planComparison(twice, listOf(training("w")), catalogue).line("athlete:bench-press", "reps").first)
    }

    @Test
    fun endedTemplatesAreListedOnceByTheirLastVersion() {
        val history = TemplateHistory(listOf(version("v1", first, 10, 20, "v2"), version("v2", second, 20, 30), version("x", first, 5)))
        assertEquals(listOf("v2"), history.ended.map { it.id })
        assertEquals(2, history.ended.single().number)
    }
}
