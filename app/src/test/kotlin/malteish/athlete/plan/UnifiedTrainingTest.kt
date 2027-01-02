package malteish.athlete.plan

import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import malteish.athlete.data.EnduranceRow
import malteish.athlete.data.SessionCorrectionEntity
import malteish.athlete.data.SessionEventEntity
import malteish.athlete.data.StoredCorrection
import malteish.athlete.data.TrainingLog
import malteish.athlete.data.TrainingPart
import malteish.athlete.data.TrainingSpan
import malteish.athlete.recording.CorrectionField
import malteish.athlete.recording.Interval
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.LoggedSet
import malteish.athlete.strength.SetFlags
import malteish.athlete.strength.SetValues
import malteish.athlete.strength.StrengthData
import malteish.athlete.strength.Workout
import malteish.athlete.strength.WorkoutEntry
import malteish.athlete.strength.WorkoutState
import malteish.athlete.strength.asRoutine
import malteish.athlete.strength.asTemplate
import malteish.athlete.strength.checkCatalogue
import org.junit.Test

class UnifiedTrainingTest {
    private val minute = 60_000L
    private val day = "2026-12-22"
    private val workout = Workout("gym", WorkoutState.FINISHED, 0, 70 * minute, "Europe/Berlin", day, entries = listOf(
        WorkoutEntry("a", "athlete:bench-press", sets = listOf(LoggedSet("s1", SetValues(40_000, 8), null, SetFlags(), 55 * minute))),
        WorkoutEntry("b", "athlete:barbell-row", sets = listOf(LoggedSet("s2", SetValues(40_000, 8), null, SetFlags(), 70 * minute))),
    ))
    private fun section(name: String, start: Int, end: Int) = EnduranceRow(
        name, "RUNNING", false, "FINISHED", start * minute, end * minute, "UTC", "2026-12-23",
        false, null, (end - start) * minute, (end - start) * minute, null, 130.0, 155, 32,
    )
    private fun event(type: String, min: Int, seq: Long, session: String = "run") =
        SessionEventEntity(session, seq, type, min * minute, 0, null)
    private val run = section("run", 0, 20)
    private val sensor = section("hr", 25, 70)
    private val timeline = TrainingLog(
        parts = listOf(TrainingPart("run", "gym", false, true, "warmup"), TrainingPart("hr", "gym", true, true, "main")),
        spans = listOf(
            TrainingSpan("1", "gym", "a", 25 * minute, 55 * minute, pulse = true),
            TrainingSpan("2", "gym", "b", 40 * minute, 70 * minute, pulse = true),
        ),
        events = listOf(event("START", 0, 1), event("STOP", 20, 2)),
    )

    @Test fun oneTrainingTwoOverlappingExercisesOneHeartRateAndNoDoubleCounting() {
        val speed = StoredCorrection(SessionCorrectionEntity("s", "run", "SPEED_KMH", "9", 0, null), 1)
        val activity = Activity.build(listOf(run, sensor), listOf(speed), StrengthData(workouts = listOf(workout)), timeline).single()
        assertEquals(70 * minute, activity.elapsedMs)
        assertEquals(65 * minute, activity.loadDurationMs)
        assertEquals(45 * minute, activity.strengthMs)
        assertEquals(5 * minute, activity.timing?.transition)
        assertEquals(20 * minute, activity.time?.runMs)
        assertEquals(3000.0, activity.distanceM)
        assertEquals(LocalDate.parse(day), activity.recordings.single().localDate)
        assertEquals(listOf("run"), activity.movements.map { it.id })
        val repeat = activity.asRoutine("Repeat", timeline)
        assertEquals(listOf("RUNNING", null, null), repeat.exercises.map { it.sport })
        assertTrue(repeat.exercises.all { it.pulse })
        assertEquals(2, repeat.asTemplate().items.size)
    }

    @Test fun repeatedMovementAndPausesKeepTheirOwnTimes() {
        val moves = listOf(run.copy(activeMs = 17 * minute), section("out", 70, 80))
        val log = timeline.copy(
            parts = timeline.parts + TrainingPart("out", "gym", false, false, "cooldown"),
            events = listOf(event("START", 0, 1), event("PAUSE", 8, 2), event("RESUME", 11, 3), event("STOP", 20, 4),
                event("START", 70, 1, "out"), event("STOP", 80, 2, "out")),
        )
        val training = Activity.build(moves, emptyList(), StrengthData(workouts = listOf(workout.copy(endUtcMs = 80 * minute))), log).single()
        assertEquals(27 * minute, training.time?.runMs)
        assertEquals(3 * minute, training.timing?.paused)
        assertEquals(72 * minute, training.loadDurationMs)
        assertEquals(listOf("warmup", "cooldown"), training.recordings.map { it.part?.role })
        assertEquals(27 * 60L, training.actualEndurance()?.activeSeconds)
    }

    @Test fun legacyOverlapAndSameIdStayIndependent() {
        val activities = Activity.build(listOf(run.copy(id = "gym")), emptyList(), StrengthData(workouts = listOf(workout)))
        assertEquals(2, activities.size)
        assertEquals(70 * minute, activities.single { it.hasStrength }.loadDurationMs)
    }

    @Test fun unionMatchesEveryMinuteForAllPositionsOfTwoParallelWindows() {
        for (start in 0..10) for (end in start..10) for (a in 0..10) for (b in a..10) {
            val windows = listOf(TrainingSpan("s", "gym", "a", start.toLong(), end.toLong()))
            val movement = listOf(Interval(a.toLong(), b.toLong()))
            val timing = TrainingTime.calculate(0, 10, windows, movement, movement)
            assertEquals((0 until 10).count { it in start until end || it in a until b }.toLong(), timing.sections)
            assertEquals(10L, timing.sections + timing.paused + timing.transition)
        }
    }

    @Test fun noStrengthOrFakeSetsFromTwoRuns() {
        val log = timeline.copy(spans = emptyList())
        val result = Activity.build(listOf(run), emptyList(), StrengthData(workouts = listOf(workout.copy(entries = emptyList()))), log).single()
        assertFalse(result.hasStrength)
        assertEquals(null, result.strengthMs)
    }

    @Test fun aRoutineMayHangWithAddedWeightAssistanceOrNeither() {
        for (load in listOf(null, 10_000L, -20_000L)) {
            val routine = Routine("Hang", listOf(RoutineExercise(exercise = "athlete:dead-hang", sets = 3, durationS = 30, loadMilli = load)))
            val decoded = RoutineExchange.parse(RoutineExchange.of(listOf(routine)).encode()).routines.single()
            decoded.checkCatalogue(Catalogue(emptyList()))
            assertEquals(SetValues(load, durationS = 30), decoded.asTemplate().items.single().values)
        }
    }

    @Test fun orderedExchangeValidatesEntireFileBeforeImport() {
        val routine = Routine("Studio", listOf(
            RoutineExercise(sport = "RUNNING", role = "warmup", program = "run 1200"),
            RoutineExercise(exercise = "athlete:bench-press", sets = 3, reps = 8, loadMilli = 42500),
            RoutineExercise(sport = "ROWING", role = "cooldown", pulse = false),
        ), listOf(day))
        val encoded = RoutineExchange.of(listOf(routine)).encode()
        val decoded = RoutineExchange.parse(encoded).routines.single()
        decoded.checkCatalogue(Catalogue(emptyList()))
        assertEquals(routine.copy(prefill = Prefill.LAST), decoded)
        assertEquals(42500L, decoded.asTemplate().items.single().values.loadMilli)
        assertFails { RoutineExchange.parse(encoded.replace("ROWING", "FAKE")) }
        assertFails { RoutineExchange.parse(encoded.replace(day, "2026-02-31")) }
        assertFails { RoutineExchange.parse(encoded.replace("athlete-training-routines", "unknown")) }
        assertFails { RoutineExchange.parse(encoded.replace("athlete:bench-press", "local:missing")).routines.single().checkCatalogue(Catalogue(emptyList())) }
        assertEquals("12.5", CorrectionField.SPEED_KMH.validate("12,5"))
        assertEquals(null, CorrectionField.POWER_W.validate("-50"))
    }
}
