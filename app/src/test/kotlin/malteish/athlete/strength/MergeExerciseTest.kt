package malteish.athlete.strength

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.RoutineRow
import malteish.athlete.data.toData
import malteish.athlete.data.toRows
import malteish.athlete.plan.MeasurementProfile
import malteish.athlete.plan.Routine
import malteish.athlete.plan.RoutineExercise
import org.junit.After
import org.junit.Test

class MergeExerciseTest {
    private val db = Room.inMemoryDatabaseBuilder<AppDatabase>().setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
    private val builtin = Catalogue(emptyList())
    private val target = builtin["athlete:wall-handstand"]!!

    @After fun close() = db.close()

    private fun own(id: String, profile: MeasurementProfile = MeasurementProfile.REPS, base: String? = null, convention: LoadConvention = LoadConvention.TOTAL) =
        Exercise("local:$id", mapOf("und" to id), profile, convention, variantOf = base, custom = true)

    private fun data() = StrengthData(
        exercises = listOf(own("handstand"), own("one-hand", base = "local:handstand"), own("other")),
        templates = listOf(Template("t", "T", createdUtcMs = 0, items = listOf(TemplateItem("local:handstand", null, 3), TemplateItem("athlete:squat", null, 3)))),
        workouts = listOf(Workout("w", WorkoutState.FINISHED, 0, 60_000, "UTC", "1970-01-01", entries = listOf(
            WorkoutEntry("a", "local:handstand", sets = listOf(LoggedSet("s", SetValues(reps = 4), confirmedUtcMs = 1))),
            WorkoutEntry("b", "local:other", sets = listOf(LoggedSet("u", SetValues(reps = 5), confirmedUtcMs = 2))),
        ), corrections = listOf(StrengthCorrection("c", "b", StrengthField.EXERCISE, "local:handstand", 3)))),
    )

    @Test fun everythingLoggedMovesAndTheOldExerciseIsArchived() = runBlocking {
        db.strengthDao().insertAll(data().toRows())
        db.unifiedDao().save(listOf(RoutineRow("r", null, Routine("R", listOf(
            RoutineExercise("local:handstand", sets = 3, note = "local:handstand"), RoutineExercise("athlete:squat", sets = 3),
        )).encode())))
        assertTrue(db.moveExercise(data().exercises.first(), target, 0))
        val after = db.strengthDao().all().toData()
        assertEquals(listOf(target.ref, target.ref), after.workouts.single().effectiveEntries().map { it.exerciseRef })
        assertEquals("local:other", after.workouts.single().entries[1].exerciseRef)
        assertEquals(listOf(target.ref, "athlete:squat"), after.templates.single().items.map { it.exerciseRef })
        val routine = Routine.decode(db.unifiedDao().routinesNaming(target.ref).single().content)
        assertEquals(listOf(target.ref, "athlete:squat"), routine.exercises.map { it.exercise })
        assertEquals("local:handstand", routine.exercises.first().note, "a note is the user's text")
        val exercises = after.exercises.associateBy { it.ref }
        assertTrue(exercises.getValue("local:handstand").archived)
        assertEquals(target.ref, exercises.getValue("local:one-hand").variantOf)
    }

    @Test fun anOwnTimedHangKeepsItsTimesAmongTheBuiltinHang() = runBlocking {
        val hang = builtin["athlete:dead-hang"]!!
        val mine = own("hang", MeasurementProfile.TIME)
        db.strengthDao().insertAll(StrengthData(exercises = listOf(mine), workouts = listOf(Workout("w", WorkoutState.FINISHED, 0, 60_000, "UTC", "1970-01-01", entries = listOf(
            WorkoutEntry("a", mine.ref, sets = listOf(LoggedSet("s", SetValues(durationS = 50), confirmedUtcMs = 1))),
            WorkoutEntry("b", hang.ref, sets = listOf(LoggedSet("t", SetValues(10_000, durationS = 30), confirmedUtcMs = 2))),
        )))).toRows())
        assertTrue(db.moveExercise(mine, hang, 0))
        val bests = personalBests(setsOf(hang.ref, db.strengthDao().all().toData().workouts)).durationByLoad
        assertEquals(mapOf(0L to 50L, 10_000L to 30L), bests.mapValues { it.value.value })
    }

    @Test fun mergingIntoItsOwnVariantLeavesNoCircle() = runBlocking {
        db.strengthDao().insertAll(data().toRows())
        assertTrue(db.moveExercise(data().exercises[0], data().exercises[1], 0))
        assertNull(db.strengthDao().exercises().first { it.ref == "local:one-hand" }.variantOf)
    }

    @Test fun onlyExercisesThatMeasureTheSameCanBeMerged() {
        assertTrue(canMerge(own("a"), target), "reps become attempts")
        assertFalse(canMerge(target, own("a")), "built-in exercises stay")
        assertFalse(canMerge(own("a"), own("b").copy(archived = true)))
        assertFalse(canMerge(own("a", MeasurementProfile.TIME), target))
        val hang = builtin["athlete:dead-hang"]!!
        assertTrue(canMerge(own("a", MeasurementProfile.TIME), hang), "a hold without a load is one with the body weight")
        assertTrue(canMerge(own("a", MeasurementProfile.BODYWEIGHT_TIME), hang))
        assertFalse(canMerge(own("a", MeasurementProfile.WEIGHT_TIME), hang), "its load may be the total")
        assertFalse(canMerge(own("a", MeasurementProfile.BODYWEIGHT_TIME), builtin["athlete:plank"]!!))
        val bench = builtin["athlete:bench-press"]!!
        assertTrue(canMerge(own("a", MeasurementProfile.WEIGHT_REPS), bench))
        assertFalse(canMerge(own("a", MeasurementProfile.WEIGHT_REPS, convention = LoadConvention.PER_SIDE), bench))
        assertFalse(canMerge(own("a", MeasurementProfile.BODYWEIGHT_REPS), bench), "added weight is not the weight moved")
        assertTrue(canMerge(own("a", convention = LoadConvention.PER_SIDE), bench), "without a load the convention says nothing")
    }
}
