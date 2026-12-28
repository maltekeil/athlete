package malteish.athlete.history

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlin.test.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.toData
import malteish.athlete.plan.StoredWeekUpdater
import malteish.athlete.strength.Catalogue
import org.junit.After
import org.junit.Test

class HistoryImportTest {
    private val db = Room.inMemoryDatabaseBuilder<AppDatabase>().setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
    private val store = HistoryStore(db, StoredWeekUpdater(db))
    private val run = """{"id":"run","sport":"running","date":"2020-05-01","startTime":"11:30:00","durationSeconds":3600,"distanceMeters":1234.5,"rpe":5,"outdoor":true}"""
    private val lift = """{"id":"lift","date":"2020-05-01","sport":"strength","startTime":"12:30:00","durationSeconds":600,"rpe":7,
        "exercises":[{"exercise":"athlete:bench-press","superset":1,"sets":[{"reps":8,"load":{"value":100,"unit":"lb"},"rir":2.5,"warmup":true},{"reps":6}]}]}"""
    private val note = """{"id":"note","date":"2020-04-30","endDate":"2020-05-02","note":"Text: \"test\""}"""
    private fun file(sessions: String, journal: String = "") =
        """{"format":"athlete-history","schemaVersion":1,"timeZone":"Europe/Berlin","sessions":[$sessions],"journal":[$journal]}"""

    @After fun close() = db.close()

    @Test fun mixedFileAndReimport() = runBlocking {
        val partial = """{"id":"skate","date":"2020-05-01","sport":"inline_skating","durationSeconds":3600}"""
        val source = file("$run,$lift,$partial", note)
        val preview = store.preview(source)
        assertEquals(2, preview.workouts)
        assertEquals(1, preview.incomplete)
        assertEquals(1, preview.journal)
        assertTrue(db.strengthDao().workouts().isEmpty())
        assertNull(store.archive.fingerprint("run"))
        store.save(preview)
        val session = preview.fresh.first().endurance!!.session
        assertEquals("2020-05-01T09:30:00Z", java.time.Instant.ofEpochMilli(session.startUtcMs).toString())
        assertEquals(1234.5, db.sessionDao().summary(session.id)?.distanceM)
        assertEquals(3600000L, db.sessionDao().summary(session.id)?.activeMs)
        val workout = db.strengthDao().all().toData().workouts.single()
        assertTrue(workout.manual)
        assertEquals("7", workout.corrections.single().value)
        val sets = workout.entries.single().sets
        assertEquals(listOf(8, 6), sets.map { it.values.reps })
        assertEquals(45359L, sets.first().values.loadMilli)
        assertTrue(sets.first().flags.warmup)
        assertEquals(2.5, sets.first().rir)
        val calendar = store.archive.calendar("2020-05-01", "2020-05-01").first()
        assertEquals(listOf("note", "skate"), calendar.map { it.id })
        assertContains(calendar.last().content!!, "inline_skating")
        assertContains(calendar.last().content!!, "3600")
        assertEquals(4, store.preview(source.replace("1234.5", "1234.50")).unchanged)
        assertEquals(4, store.save(preview).unchanged)
        db.sessionDao().deleteSession(session.id)
        assertEquals(1, store.preview(source).workouts)
    }

    @Test fun journalOnlyAndInclusiveRange() = runBlocking {
        store.save(store.preview(file("", note)))
        for (day in listOf("2020-04-30", "2020-05-02")) assertEquals("note", store.archive.calendar(day, day).first().single().id)
        assertTrue(store.archive.calendar("2020-05-03", "2020-05-31").first().isEmpty())
        assertTrue(db.strengthDao().workouts().isEmpty())
        store.archive.deleteCalendarEntry("note")
        assertNull(store.archive.fingerprint("note"))
    }

    @Test fun conflictAfterPreviewLeavesNoPartialImport() = runBlocking {
        val first = store.preview(file("$lift,$run", note))
        store.save(store.preview(file(run.replace("1234.5", "1000"))))
        assertTrue(assertFailsWith<HistoryError> { store.save(first) }.conflict)
        assertFailsWith<HistoryError> { store.preview(file(run)) }
        assertNull(store.archive.fingerprint("lift"))
        assertNull(store.archive.fingerprint("note"))
        assertTrue(db.strengthDao().workouts().isEmpty())
    }

    @Test fun failedInsertRollsBackNativeRecords() = runBlocking {
        val preview = store.preview(file("$lift,$run", note))
        val bad = preview.fresh.last().copy(row = preview.fresh.last().row.copy(sessionId = "missing"))
        assertFails { store.save(preview.copy(fresh = preview.fresh.dropLast(1) + bad)) }
        assertNull(db.sessionDao().session(preview.fresh[1].row.sessionId!!))
        assertTrue(db.strengthDao().workouts().isEmpty())
        assertNull(store.archive.fingerprint("lift"))
    }

    @Test fun invalidInputs() {
        for (source in listOf(
            file(""), file("$run,$run"), file(run, note.replaceFirst("note", "run")),
            file("", note.replace("2020-05-02", "2020-04-29")), file(run.replace("2020-05-01", "2020-02-30")),
            file(run).replace("Europe/Berlin", "Unknown/Place"),
            file(run.replace("2020-05-01", "2020-03-29").replace("11:30", "02:30")),
            file(run.replace("true", "\"true\"")), file(run.replace("true", "null")), file(run.replace("3600", "0")),
            file(run.replace("3600", "3600,\"durationSeconds\":1")), file(run.replace("outdoor", "outside")),
            file(lift.replace("athlete:bench-press", "local:missing")), file(lift.replace("reps", "distanceMeters")),
            file(lift.replace("2.5", "2.25")), file(lift.replace("100", "100.0001")), file(lift.replace("lb", "level")),
        )) assertFailsWith<HistoryError>(source) { readHistory(source, Catalogue(emptyList()), System.currentTimeMillis()) }
    }
}
