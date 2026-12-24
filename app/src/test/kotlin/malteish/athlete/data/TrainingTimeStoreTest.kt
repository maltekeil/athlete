package malteish.athlete.data

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import malteish.athlete.plan.Activity
import malteish.athlete.plan.StoredWeekUpdater
import malteish.athlete.strength.LoggedSet
import malteish.athlete.strength.SetFlags
import malteish.athlete.strength.SetValues
import malteish.athlete.strength.StrengthCorrection
import malteish.athlete.strength.StrengthField
import malteish.athlete.training.SubjectiveLoads
import org.junit.After
import org.junit.Test

class TrainingTimeStoreTest {
    private val db = Room.inMemoryDatabaseBuilder<AppDatabase>()
        .setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
    private val store = TrainingTimeStore(db)
    private val weeks = StoredWeekUpdater(db)
    private val hour = 3_600_000L

    @After fun close() = db.close()

    private suspend fun training(manual: Boolean = false) {
        val dao = db.strengthDao()
        dao.insertWorkout(StrengthWorkoutEntity("gym", "finished", 0, 12 * hour, "UTC", "1970-01-01", null, null, null, manual))
        dao.appendEntry(StrengthEntryEntity("entry", "gym", 0, "athlete:bench-press", null, null))
        dao.appendSet(LoggedSet("set", SetValues(40_000, 8), null, SetFlags(), 3 * hour).toEntity("gym", "entry", 0))
        dao.insertCorrections(listOf(StrengthCorrection("c", "gym", StrengthField.RPE, "6", 12 * hour).toEntity("gym")))
    }

    private suspend fun recording(attached: Boolean) {
        val dao = db.sessionDao()
        dao.insertSession(SessionEntity(
            "run", "RUNNING", true, "FINISHED", 0, 12 * hour, "UTC", "1970-01-01", 6, 12 * hour, null, null,
        ))
        dao.insertEvents(listOf(
            SessionEventEntity("run", 1, "START", 0, 0, null),
            SessionEventEntity("run", 3, "PAUSE", hour, 0, null),
            SessionEventEntity("run", 4, "RESUME", hour + hour / 2, 0, null),
            SessionEventEntity("run", 6, "STOP", 12 * hour, 0, null),
        ))
        dao.insertHr(listOf(
            HrSampleEntity("run", 2, 1_000, 0, 120, null, true),
            HrSampleEntity("run", 5, 3 * hour, 0, 170, null, true),
        ))
        if (attached) db.unifiedDao().insertPart(TrainingPart("run", "gym", false, true, "main"))
    }

    private suspend fun activity(): Activity {
        val snapshot = db.planDao().enduranceSnapshot()
        return Activity.build(snapshot.endurance, snapshot.corrections, db.strengthDao().all().toData(), snapshot.log).single()
    }

    @Test fun shorterParentRetainsSetRatingMovementUndoAndOriginalPulse() = runBlocking {
        training()
        recording(attached = true)
        val stale = store.load("gym", true)
        store.save(store.load("run", false), 4 * hour)
        assertFailsWith<IllegalStateException> { store.save(stale, 2 * hour) }
        val parent = store.load("gym", true)
        assertEquals(3 * hour, parent.lastSet)
        assertEquals(3 * hour, parent.lastPulse)
        assertEquals(4 * hour, parent.lastMovement)
        store.save(parent, 2 * hour)
        val result = activity()
        assertEquals(2 * hour, result.elapsedMs)
        assertEquals(90 * 60_000L, result.time?.runMs)
        assertEquals(540.0, SubjectiveLoads.of(result.rpe, result.loadDurationMs!!, result.rpeRatedUtcMs)?.au)
        assertEquals(12 * hour, result.rpeRatedUtcMs)
        assertEquals(1, db.strengthDao().sets().size)
        assertEquals(2, db.sessionDao().hrSamples("run").size)
        assertEquals(120, db.unifiedDao().pulse("gym").first().single().bpm)
        assertFalse(weeks.resumeWorkout("gym", 13 * hour))

        store.save(store.load("gym", true), 12 * hour)
        assertEquals(4 * hour, db.sessionDao().session("run")?.endUtcMs)
        assertEquals(170, db.sessionDao().summary("run")?.maxHr)
        assertTrue(db.unifiedDao().hasTimeEdit("gym"))
        store.save(store.load("run", false), 12 * hour)
        assertFalse(db.unifiedDao().hasTimeEdit("gym"))
        assertTrue(weeks.resumeWorkout("gym", 13 * hour))
    }

    @Test fun noGpsKeepsTheOnlyDistanceWhileRefreshingTheDuration() = runBlocking {
        recording(attached = false)
        val dao = db.sessionDao()
        dao.upsertSummary(SessionSummaryEntity("run", 2, 0, 12 * hour, 12 * hour - hour / 2, 1440.0, 145.0, 170, 0))
        store.save(store.load("run", false), 2 * hour)
        assertEquals(1440.0, dao.summary("run")?.distanceM)
        assertEquals(120, dao.summary("run")?.maxHr)
        assertEquals(2 * hour, activity().elapsedMs)
        assertEquals(12 * hour, dao.events("run").last().utcMs)
        weeks.deleteSession("run")
        assertNull(db.settingDao().get(timeEditKey("run", false)))
    }

    @Test fun manualStrengthCanBeExtendedAndRestored() = runBlocking {
        training(manual = true)
        store.save(store.load("gym", true), 13 * hour)
        assertEquals(13 * hour, activity().loadDurationMs)
        store.save(store.load("gym", true), 12 * hour)
        assertFalse(db.unifiedDao().hasTimeEdit("gym"))
        assertEquals(12 * hour, activity().loadDurationMs)
    }

    @Test fun manualExtensionWarnsOnlyBeyondTheNextStartButStillAllowsSaving() = runBlocking {
        training(manual = true)
        db.sessionDao().insertSession(SessionEntity(
            "gym", "RUNNING", false, "FINISHED", 13 * hour, 14 * hour, "UTC", "1970-01-01", 0, null, null, null,
        ))
        val edit = store.load("gym", true)
        assertEquals(13 * hour, edit.otherStart)
        assertFalse(edit.overlapsExtension(13 * hour))
        assertTrue(edit.overlapsExtension(13 * hour + 1))
        store.save(edit, 14 * hour)
        assertEquals(14 * hour, store.load("gym", true).window.end)
    }

    @Test fun deletingATrimmedTrainingCleansBothMarkers() = runBlocking {
        training()
        recording(attached = true)
        store.save(store.load("gym", true), 2 * hour)
        weeks.deleteWorkout("gym")
        assertNull(db.settingDao().get(timeEditKey("gym", true)))
        assertNull(db.settingDao().get(timeEditKey("run", false)))
        assertNull(db.sessionDao().session("run"))
    }
}
