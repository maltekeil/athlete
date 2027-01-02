package malteish.athlete.plan

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.RoutineRow
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.Exercise
import malteish.athlete.strength.LoadConvention
import malteish.athlete.strength.moveExercise
import org.junit.After
import org.junit.Test

class TemplateVersionsTest {
    private val db = Room.inMemoryDatabaseBuilder<AppDatabase>().setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
    private val dao = db.unifiedDao()

    @After fun close() = db.close()

    private fun routine(reps: Int, dates: List<String> = emptyList(), exercise: String = "athlete:squat") =
        Routine("A", listOf(RoutineExercise(exercise, sets = 3, loadMilli = 32_500, reps = reps)), dates, Prefill.PLAN)

    private fun row(id: String, from: Long?, routine: Routine, until: Long? = null, next: String? = null) =
        RoutineRow(id, null, routine.encode(), null, from, until, next)

    private suspend fun train(version: String) = dao.save(listOf(RoutineRow("pin-$version", "w-$version", dao.routine(version)!!.content, version)))
    private suspend fun active() = dao.routines().first().filter { it.workoutId == null }.map { it.id }

    @Test fun anImportedVersionFollowsTheOldOneAndNeitherIsRewritten() = runBlocking {
        dao.saveTemplate(routine(6), null, always = true, "v1", 100)
        train("v1")
        dao.saveTemplate(routine(7), "v1", always = true, "v2", 200)
        dao.saveTemplate(routine(7), "v2", always = true, "v3", 300)
        assertEquals(row("v1", 100, routine(6), 200, "v2"), dao.routine("v1"))
        assertEquals(row("v2", 200, routine(7), 300, "v3"), dao.routine("v2"), "an import is always a version, even untrained or unchanged")
        assertEquals(row("v3", 300, routine(7)), dao.routine("v3"))
        assertEquals(listOf("v3"), active())
        assertEquals("v1", dao.snapshot("w-v1")?.versionId)
        assertEquals(routine(6).encode(), dao.snapshot("w-v1")?.content)
        dao.saveTemplate(routine(9), "v1", always = false, "late", 400)
        assertEquals(row("v1", 100, routine(6), 200, "v2"), dao.routine("v1"), "an archived version takes no change")
    }

    @Test fun editingATrainedTemplateMakesAVersionAndAnUntrainedOneChanges() = runBlocking {
        dao.saveTemplate(routine(6), null, always = false, "v1", 100)
        dao.saveTemplate(routine(7), "v1", always = false, "x", 110)
        assertEquals(row("v1", 100, routine(7)), dao.routine("v1"))
        train("v1")
        dao.saveTemplate(routine(7, listOf("2027-02-01")), "v1", always = false, "x", 120)
        assertEquals(row("v1", 100, routine(7, listOf("2027-02-01"))), dao.routine("v1"), "days are appointments, not the plan")
        dao.saveTemplate(routine(8), "v1", always = false, "v2", 200)
        assertEquals(row("v1", 100, routine(7, listOf("2027-02-01")), 200, "v2"), dao.routine("v1"))
        assertEquals(listOf("v2"), active())
    }

    @Test fun aTemplateFromBeforeVersionsIsKeptBecauseItMayHaveBeenTrained() = runBlocking {
        dao.save(listOf(row("old", null, routine(6)), row("gone", null, routine(5))))
        dao.saveTemplate(routine(7), "old", always = false, "v2", 200)
        dao.removeTemplate("gone", 210)
        assertEquals(row("old", null, routine(6), 200, "v2"), dao.routine("old"))
        assertEquals(row("gone", null, routine(5), 210), dao.routine("gone"))
    }

    @Test fun deletingKeepsOnlyWhatWasTrained() = runBlocking {
        dao.saveTemplate(routine(6), null, always = true, "v1", 100)
        train("v1")
        dao.saveTemplate(routine(7), "v1", always = true, "v2", 200)
        dao.removeTemplate("v2", 300)
        assertNull(dao.routine("v2"))
        assertEquals(row("v1", 100, routine(6), 200), dao.routine("v1"), "the successor nobody trained is gone")
        dao.saveTemplate(routine(8), null, always = true, "own", 400)
        train("own")
        dao.removeTemplate("own", 500)
        assertEquals(row("own", 400, routine(8), 500), dao.routine("own"))
        assertEquals(emptyList(), active())
    }

    @Test fun mergingExercisesRenamesThemInTheArchiveButKeepsTheTarget() = runBlocking {
        val own = Exercise("local:squat", mapOf("und" to "Squat"), MeasurementProfile.WEIGHT_REPS, LoadConvention.TOTAL, custom = true)
        dao.saveTemplate(routine(6, exercise = own.ref), null, always = true, "v1", 100)
        dao.saveTemplate(routine(7), "v1", always = true, "v2", 200)
        db.moveExercise(own, Catalogue(emptyList())["athlete:squat"]!!, 300)
        assertEquals(row("v1", 100, routine(6), 200, "v2"), dao.routine("v1"))
    }
}
