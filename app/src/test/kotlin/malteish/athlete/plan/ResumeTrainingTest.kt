package malteish.athlete.plan

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.PENDING_SET
import malteish.athlete.data.StrengthEntryEntity
import malteish.athlete.data.StrengthWorkoutEntity
import malteish.athlete.data.toData
import malteish.athlete.strength.prescriptions
import malteish.athlete.strength.templateMarker
import org.junit.After
import org.junit.Test

class ResumeTrainingTest {
    private val db = Room.inMemoryDatabaseBuilder<AppDatabase>().setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
    private val weeks = StoredWeekUpdater(db)

    @After
    fun close() = db.close()

    private suspend fun start(id: String = "gym", refs: List<String> = listOf("x", "y", "x")) {
        db.strengthDao().insertWorkout(StrengthWorkoutEntity(id, "active", 0, null, "UTC", "1970-01-01", null, null, null, false))
        refs.forEachIndexed { i, ref -> db.strengthDao().appendEntry(StrengthEntryEntity("$id-$i", id, 0, ref, null, null, sourceEntryId = templateMarker(i))) }
        db.awaitSet(id, 0)
    }

    private suspend fun stored(id: String = "gym") = db.strengthDao().all().toData().workouts.single { it.id == id }

    @Test
    fun continuingReopensTheSameTrainingAndCountsTheSummaryAsABreak() = runBlocking {
        start()
        db.timeSet("gym", "gym-0", 100)
        weeks.finishWorkout("gym", 150)
        assertEquals(150L, stored().endUtcMs)
        assertTrue(db.unifiedDao().open("gym").isEmpty())

        assertTrue(weeks.resumeWorkout("gym", 200))
        assertNull(stored().endUtcMs)
        assertEquals(3, stored().entries.size)
        assertEquals(listOf(PENDING_SET), db.unifiedDao().open("gym").map { it.entryId })

        db.timeSet("gym", "gym-1", 260)
        weeks.finishWorkout("gym", 300)
        val time = TrainingTime.calculate(0, 300, db.unifiedDao().history("gym"), emptyList(), emptyList())
        assertEquals(160L, time.strength)
        assertEquals(50L, time.paused)
        assertEquals(90L, time.transition)
    }

    @Test
    fun nothingIsReopenedWhileAnotherTrainingRuns() = runBlocking {
        start()
        weeks.finishWorkout("gym", 150)
        start("next", emptyList())
        assertFalse(weeks.resumeWorkout("gym", 200))
        assertEquals(150L, stored().endUtcMs)
    }

    @Test
    fun movedExercisesKeepTheTargetsOfTheirTemplate() = runBlocking {
        start()
        val targets = listOf("x", "y", "x")
        assertEquals(mapOf("gym-0" to 0, "gym-1" to 1, "gym-2" to 2), stored().prescriptions(targets))
        db.strengthDao().moveEntry("gym", "gym-2", 0)
        assertEquals(listOf("gym-2", "gym-0", "gym-1"), stored().entries.map { it.id })
        assertEquals(mapOf("gym-0" to 0, "gym-1" to 1, "gym-2" to 2), stored().prescriptions(targets))
        db.strengthDao().deleteEmptyEntry("gym-0")
        assertEquals(mapOf("gym-1" to 1, "gym-2" to 2), stored().prescriptions(targets))
    }
}
