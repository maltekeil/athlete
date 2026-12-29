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
import malteish.athlete.plan.PlanStore
import malteish.athlete.plan.Activity
import malteish.athlete.plan.performed
import malteish.athlete.plan.trainingWeek
import malteish.athlete.recording.Sport
import malteish.athlete.training.DayRepository
import malteish.athlete.strength.*
import org.junit.After
import org.junit.Test

class HistoryImportTest {
    private val db = Room.inMemoryDatabaseBuilder<AppDatabase>().setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
    private val weeks = StoredWeekUpdater(db)
    private val plans = PlanStore(db.planDao(), db.strengthDao(), DayRepository(db.dayDao(), weeks), db, weeks)
    private val store = HistoryStore(db, weeks, plans)
    private val run = """{"id":"run","sport":"running","date":"2020-05-01","startTime":"11:30:00","durationSeconds":3600,"distanceMeters":1234.5,"rpe":5,"outdoor":true}"""
    private val lift = """{"id":"lift","date":"2020-05-01","sport":"strength","startTime":"12:30:00","durationSeconds":600,"rpe":7,
        "exercises":[{"exercise":"athlete:bench-press","superset":1,"sets":[{"reps":8,"load":{"value":100,"unit":"lb"},"rir":2.5,"warmup":true},{"reps":6}]}]}"""
    private val note = """{"id":"note","date":"2020-04-30","endDate":"2020-05-02","note":"Text: \"test\""}"""
    private fun file(sessions: String, journal: String = "") =
        """{"format":"athlete-history","schemaVersion":1,"timeZone":"Europe/Berlin","sessions":[$sessions],"journal":[$journal]}"""

    @After fun close() = db.close()

    @Test fun mixedFileAndReimport() = runBlocking {
        val partial = """{"id":"skate","date":"2020-05-01","sport":"inline_skating","startTime":"09:00:00"}"""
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
        assertContains(calendar.last().content!!, "09:00:00")
        assertEquals(4, store.preview(source.replace("1234.5", "1234.50")).unchanged)
        assertEquals(4, store.save(preview).unchanged)
        db.sessionDao().deleteSession(session.id)
        assertEquals(1, store.preview(source).workouts)
    }

    @Test fun cyclingAndSkatingCountWithoutClockTimes() = runBlocking {
        val ride = """{"id":"ride","date":"2020-05-01","sport":"cycling","durationSeconds":3600,"rpe":4,"distanceMeters":18000}"""
        val skate = """{"id":"skate","date":"2020-05-01","sport":"inline_skating","durationSeconds":3600,"outdoor":true}"""
        val source = file("$ride,$skate")
        val legacy = store.preview(file(ride)).fresh.single().row
        store.archive.insert(listOf(legacy.copy(sessionId = null, content = ride)))
        val batch = store.preview(source)
        assertEquals(setOf("ride"), batch.upgrades)
        assertEquals(2, batch.workouts)
        assertEquals(0, batch.incomplete)
        store.save(batch)
        assertEquals(2, store.save(batch).unchanged)
        assertEquals(2, store.preview(source).unchanged)
        assertFalse(store.archive.isCalendarEntry("ride"))

        val plan = db.planDao()
        val activities = Activity.build(plan.endurance(), plan.sessionCorrections(), null)
        val week = trainingWeek(activities, java.time.LocalDate.parse("2020-05-01"))
        assertEquals(2, week.count)
        assertEquals(7200000L, week.totalMs)
        for (a in activities) {
            assertFalse(a.startKnown)
            assertEquals(3600000L, a.time?.aerobicMs)
            assertEquals(3600000L, a.loadDurationMs)
            val dao = db.sessionDao()
            assertEquals(3600000L, dao.summary(a.id)?.activeMs)
            assertNull(dao.session(a.id)!!.endUtcMs)
            assertTrue(dao.events(a.id).isEmpty())
            assertTrue(dao.overlapping(a.startUtcMs - 1, a.startUtcMs + 1).isEmpty())
        }
        val bike = activities.single { it.sport == Sport.CYCLING }
        assertEquals(4, bike.rpe)
        assertEquals(18000.0, bike.distanceM)
        assertNull(activities.single { it.sport == Sport.INLINE_SKATING }.distanceM)
    }

    @Test fun anExplicitMidnightIsStillAClockTime() = runBlocking {
        store.save(store.preview(file(run.replace("11:30:00", "00:00:00"))))
        val row = db.planDao().endurance().single()
        assertTrue(row.startKnown)
        assertEquals(row.startUtcMs + 3600000L, row.endUtcMs)
        assertEquals(2, db.sessionDao().events(row.id).size)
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

    private val custom = """
        {"format":"athlete-history","schemaVersion":1,"timeZone":"Europe/Berlin",
         "exercises":[{"ref":"local:handstand","name":"Handstand","profile":"reps"}],
         "sessions":[{"id":"gym","date":"2020-05-01","sport":"strength","rpe":6,
             "exercises":[{"exercise":"local:handstand","sets":[{"reps":4},{"reps":3}]}]}]}
    """.trimIndent()

    @Test fun dateOnlyCountsWithoutInventingTimeAndRoundTrips() = runBlocking {
        val batch = store.preview(custom)
        assertEquals(1, batch.newExercises.size)
        assertTrue(db.strengthDao().exercises().isEmpty())
        store.save(batch)
        val data = db.strengthDao().all().toData()
        val catalogue = Catalogue(data.exercises)
        val activity = Activity.build(emptyList(), emptyList(), data).single()
        assertTrue(activity.performed)
        assertNull(activity.loadDurationMs)
        assertNull(activity.elapsedMs)
        assertEquals(1, malteish.athlete.plan.trainingWeek(listOf(activity), activity.localDate).count)
        val day = malteish.athlete.ui.strengthTrends(listOf(activity), catalogue, activity.localDate).single().days.single()
        assertFalse(day.startKnown)
        assertEquals(7, day.totalReps)
        assertEquals(2, day.workingSets)
        val json = exportStrength(data, catalogue, System.currentTimeMillis())
        assertFalse(json.contains("\"start\""))
        val imported = assertIs<StrengthImport.Ready>(importStrength(json, StrengthData(), System.currentTimeMillis()))
        assertEquals(data.canonical(), imported.toAdd.canonical())
        val duplicate = store.preview(custom)
        assertEquals(1, duplicate.unchanged)
        assertTrue(duplicate.newExercises.isEmpty())
        assertTrue(store.archive.calendar("2020-05-01", "2020-05-01").first().isEmpty())
    }

    @Test fun localDefinitionsAreCheckedAgainBeforeWriting() = runBlocking {
        val preview = store.preview(custom)
        val other = custom.replace("Handstand", "Other").replace("\"gym\"", "\"other\"")
        store.save(store.preview(other))
        assertTrue(assertFailsWith<HistoryError> { store.save(preview) }.conflict)
        assertTrue(assertFailsWith<HistoryError> { store.preview(custom) }.conflict)
        assertNull(store.archive.fingerprint("gym"))
        assertEquals(1, db.strengthDao().workouts().size)
        assertEquals(1, db.strengthDao().exercises().size)
    }

    @Test fun upgradesLegacyCalendarRecordWithoutDuplication() = runBlocking {
        val original = store.preview(custom).fresh.single()
        store.archive.insert(listOf(original.row.copy(workoutId = null, content = "{}")))
        val upgrade = store.preview(custom)
        assertEquals(setOf("gym"), upgrade.upgrades)
        store.save(upgrade)
        assertFalse(store.archive.isCalendarEntry("gym"))
        assertEquals(1, store.preview(custom).unchanged)
        assertEquals(1, db.strengthDao().workouts().size)
    }

    @Test fun partialTimesAndMissingSets() = runBlocking {
        val sessions = """{"id":"only-day","date":"2020-05-01","sport":"strength"},
            {"id":"duration","date":"2020-05-02","sport":"strength","durationSeconds":3600},
            {"id":"start","date":"2020-05-03","sport":"strength","startTime":"09:00:00"}"""
        store.save(store.preview(file(sessions)))
        val data = db.strengthDao().all().toData()
        val activities = Activity.build(emptyList(), emptyList(), data)
        assertEquals(3, activities.count { it.performed })
        assertEquals(listOf(null, 3600000L, null), activities.map { it.loadDurationMs })
        assertEquals(listOf(false, false, true), activities.map { it.workout?.startKnown })
        val json = exportStrength(data, Catalogue(emptyList()), System.currentTimeMillis())
        val imported = assertIs<StrengthImport.Ready>(importStrength(json, StrengthData(), System.currentTimeMillis()))
        assertEquals(data.canonical(), imported.toAdd.canonical())
    }

    @Test fun rejectUnusableDefinitions() = runBlocking {
        for (invalid in listOf(
            custom.replace("local:", "athlete:"), custom.replace("\"profile\":\"reps\"", "\"profile\":\"time\""),
            custom.replace("Handstand", " "), custom.replace("profile", "loadConvention"),
            custom.replace("\"exercises\":[{\"ref\"", "\"exercises\":[{\"ref\":\"local:handstand\",\"name\":\"Handstand\",\"profile\":\"reps\"},{\"ref\""),
        )) assertFailsWith<HistoryError> { store.preview(invalid) }
        assertTrue(db.strengthDao().exercises().isEmpty())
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
