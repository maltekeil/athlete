package malteish.athlete.plan

import androidx.room3.Room
import androidx.room3.useWriterConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import malteish.athlete.backup.DatabaseDump
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.HrSampleEntity
import malteish.athlete.data.LocationFixEntity
import malteish.athlete.data.RoutineRow
import malteish.athlete.data.SessionCorrectionEntity
import malteish.athlete.data.SessionEntity
import malteish.athlete.data.SessionEventEntity
import malteish.athlete.data.SettingEntity
import malteish.athlete.data.StrengthCorrectionEntity
import malteish.athlete.data.StrengthEntryEntity
import malteish.athlete.data.StrengthWorkoutEntity
import malteish.athlete.data.TrainingPart
import malteish.athlete.data.TrainingSpan
import malteish.athlete.data.timeEditKey
import malteish.athlete.data.toData
import malteish.athlete.data.toEntity
import malteish.athlete.data.trainingExtrasKey
import malteish.athlete.strength.LoggedSet
import malteish.athlete.strength.SetFlags
import malteish.athlete.strength.SetValues
import malteish.athlete.strength.effectiveEntries
import malteish.athlete.training.DayRepository
import org.junit.After
import org.junit.Test

class TrainingStructureTest {
    private val db = Room.inMemoryDatabaseBuilder<AppDatabase>().setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
    private val weeks = StoredWeekUpdater(db)
    private val gym = db.strengthDao()
    private val sessions = db.sessionDao()
    private val timeline = db.unifiedDao()
    private var raw = emptySet<String>()
    private val editor = TrainingStructureStore(db, weeks) { if (it in raw) 42 else 0 }
    private fun movement(id: String) = ActivityRef(ACTIVITY_ENDURANCE, id)
    private fun workout(id: String) = ActivityRef(ACTIVITY_STRENGTH, id)
    private fun date(time: Long) = Instant.ofEpochMilli(time).atZone(ZoneOffset.UTC).toLocalDate().toString()

    @After
    fun close() = db.close()

    private suspend fun source(ref: ActivityRef) = assertNotNull(editor.open(ref, false)).source
    private suspend fun join(ref: ActivityRef): Combination {
        val choices = assertNotNull(editor.open(ref, true))
        return Combination(choices.source, choices.neighbours.single())
    }

    private suspend fun record(id: String, start: Long, end: Long, owner: String? = null, pulse: Boolean = false) {
        sessions.insertSession(SessionEntity(id, "RUNNING", false, "FINISHED", start, end, "UTC", date(start), 99, end, null, null))
        sessions.insertEvents(listOf(
            SessionEventEntity(id, 1, "START", start, 0, null),
            SessionEventEntity(id, 99, "STOP", end, 1000000, null),
        ))
        if (owner != null) timeline.insertPart(TrainingPart(id, owner, pulse, true, "main"))
    }

    private suspend fun lift(id: String, start: Long, end: Long, vararg times: Long, manual: Boolean = false) {
        gym.insertWorkout(StrengthWorkoutEntity(id, "finished", start, end, "UTC", date(start), null, "note $id", null, manual))
        val entry = "entry-$id"
        gym.insertEntries(listOf(StrengthEntryEntity(entry, id, 0, "athlete:squat", null, "feet")))
        gym.insertSets(times.mapIndexed { i, t ->
            LoggedSet("$id-$i", SetValues(10_000, 10), confirmedUtcMs = t, addedLater = manual).toEntity(id, entry, i)
        })
        if (!manual) timeline.saveSpans(times.mapIndexed { i, t ->
            TrainingSpan("span-$id-$i", id, entry, times.getOrNull(i - 1) ?: start, t)
        })
    }

    @Test
    fun lateSensorStopExplainsWhyAnOlderTrainingCannotBeSplit() = runBlocking {
        lift("gym", 0, 60_000, 10_000, 35_000)
        record("pulse", 10_000, 60_034, owner = "gym", pulse = true)
        assertEquals(StructureProblem.OUTSIDE_PARENT, source(workout("gym")).problem)
        assertEquals(60_034L, sessions.session("pulse")?.endUtcMs)
    }

    private suspend fun activities(): List<Activity> {
        val rows = db.planDao().enduranceSnapshot()
        return Activity.build(rows.endurance, rows.corrections, gym.all().toData(), rows.log)
    }

    private suspend fun checkBackup() {
        val copy = File.createTempFile("structure", ".db").also { it.delete() }
        try {
            db.useWriterConnection { c -> c.usePrepared("VACUUM INTO ?") { st -> st.bindText(1, copy.path); st.step() } }
            BundledSQLiteDriver().open(copy.path).use { assertNull(DatabaseDump.restoreProblem(it, emptySet())) }
        } finally {
            copy.delete()
        }
    }

    @Test
    fun splittingAndJoiningKeepManualPositionsForTheCorrectCopiesOfCards() = runBlocking {
        lift("w", 0, 200, 30, 70)
        record("a", 90, 130, "w")
        record("b", 140, 180, "w")
        val exercise = TrainingRow.Sets("entry-w")
        val a = TrainingRow.Moved("a")
        val b = TrainingRow.Moved("b")
        db.reorderTraining("w", listOf(b, exercise, a))
        assertTrue(editor.split(source(workout("w")).divide(30)))
        val (left, right) = activities()
        val copy = TrainingRow.Sets(right.workout!!.entries.single().id)
        assertEquals(listOf(exercise), left.rows())
        assertEquals(listOf(b, copy, a), right.rows())
        assertTrue(editor.merge(join(workout("w"))))
        assertEquals(listOf(exercise, b, copy, a), activities().single().rows())
        assertEquals(setOf("w"), db.planDao().enduranceSnapshot().log.orders.keys)
        checkBackup()
    }

    @Test
    fun sharedExerciseKeepsItsNotesAndCorrectionsButEachSetAndPulseSampleExistsOnce() = runBlocking {
        lift("w", 0, 100, 30, 60)
        record("pulse", 10, 70, "w", pulse = true)
        sessions.insertHr(listOf(25L, 30L, 45L).map { HrSampleEntity("pulse", it, it, it, 135, byteArrayOf(12, 3), true) })
        gym.insertCorrections(listOf(
            StrengthCorrectionEntity("exercise", "w", "entry-w", "exercise", "athlete:row", 200, null),
            StrengthCorrectionEntity("reps", "w", "w-1", "reps", "12", 201, null),
        ))
        val preview = source(workout("w")).divide(30)
        assertNull(preview.problem)
        assertEquals(1, gym.workouts().size)
        assertTrue(editor.split(preview))
        assertFalse(editor.split(preview))
        val workouts = gym.all().toData().workouts.sortedBy { it.startUtcMs }
        assertEquals(listOf("note w", null), workouts.map { it.note })
        val entries = workouts.map { it.effectiveEntries().single() }
        assertTrue(entries.all { it.entry.note == "feet" && it.exerciseRef == "athlete:row" })
        assertEquals(listOf(10, 12), entries.map { it.sets.single().values.reps })
        assertEquals(listOf("w-0", "w-1"), entries.map { it.sets.single().set.id })
        val channels = workouts.map { timeline.partsOf(it.id).single() }
        assertTrue(channels.all { it.pulseOnly })
        assertEquals(listOf(listOf(25L), listOf(30L, 45L)), channels.map { p -> sessions.hrSamples(p.sessionId).map { it.seq } })
        assertEquals(60L, activities().sumOf { it.exerciseMs })
        assertTrue(editor.merge(join(workout("w"))))
        assertEquals(2, gym.sets().size)
        assertEquals(60L, activities().single().exerciseMs)
        checkBackup()
    }

    @Test
    fun splittingAtResumeAcrossMidnightKeepsOriginalEventsAndSamplesAndRebuildsBothSummaries() = runBlocking {
        val at = 86_400_000L
        record("run", at - 6000, at + 4000)
        sessions.insertEvents(listOf(
            SessionEventEntity("run", 30, "PAUSE", at - 2000, 4000, null),
            SessionEventEntity("run", 40, "RESUME", at, 6000, null),
        ))
        sessions.insertHr(listOf(-4000L, 0L, 1100L).mapIndexed { i, d ->
            HrSampleEntity("run", listOf(25L, 44L, 46L)[i], at + d, 0, 120 + i, byteArrayOf(1, 2), true)
        })
        sessions.insertFixes(listOf(-4500L, 1200L).mapIndexed { i, d ->
            LocationFixEntity("run", 24L + i * 30, at + d, 0, at + d, 52.0, 13.0, null, null, 2f, null, null, null, null, "gps")
        })
        sessions.insertCorrections(listOf(SessionCorrectionEntity("note", "run", "NOTE", "rain", at, null)))
        assertEquals(StructureProblem.NO_ACTIVE, source(movement("run")).divide(at - 1000).problem)
        assertTrue(editor.split(source(movement("run")).divide(at)))
        val rows = timeline.finishedRefs().map { assertNotNull(sessions.session(it.id)) }
        assertEquals(listOf("1970-01-01", "1970-01-02"), rows.map { it.localDate })
        assertEquals(listOf(4000L, 4000L), rows.map { sessions.summary(it.id)?.activeMs })
        assertEquals(listOf(24L, 54L), rows.flatMap { sessions.locationFixes(it.id) }.map { it.seq })
        val hr = rows.flatMap { sessions.hrSamples(it.id) }
        assertEquals(listOf(25L, 44L, 46L), hr.map { it.seq })
        assertTrue(hr.all { it.rr1024!!.contentEquals(byteArrayOf(1, 2)) })
        val events = rows.flatMap { sessions.events(it.id) }
        assertEquals(2, events.count { it.detail == "split.v1" })
        assertEquals(listOf(1L, 30L, 40L, 99L), events.filter { it.detail == null }.map { it.seq })
        assertEquals("rain", rows.flatMap { sessions.corrections(it.id) }.single().row.value)
        assertTrue(editor.merge(join(movement("run"))))
        assertEquals(8000L, activities().single().exerciseMs)
        assertEquals(2, activities().single().movements.size)
        checkBackup()
    }

    @Test
    fun mixedTrainingMovesWholeRecordingsWithRawFilesAndExtrasAndAddsOnlyTheGapAsPause() = runBlocking {
        lift("same", 100, 200, 190)
        record("same", 0, 80)
        raw = setOf("same")
        val key = trainingExtrasKey("same", false)
        val extras = """{"jumps":4}"""
        db.settingDao().put(SettingEntity(key, extras))
        assertEquals(StructureProblem.RAW, source(movement("same")).divide(40).problem)
        assertTrue(editor.merge(join(workout("same"))))
        assertNull(db.settingDao().get(key))
        assertEquals(extras, db.settingDao().get(trainingExtrasKey("same", true)))
        assertEquals(TrainingTime(170, 90, 20, 10), activities().single().timing)
        assertNull(editor.open(movement("same"), false))
        val source = source(workout("same"))
        assertTrue(editor.split(source.divide(80)))
        assertEquals(170L, activities().sumOf { it.exerciseMs })
        assertEquals(1, sessions.sessionCount())
        assertEquals("same", timeline.part("same")?.workoutId)
        checkBackup()
    }

    @Test
    fun manualSetsNeedAnExplicitOrderAndTimeAndLegacyStrengthTimeSurvivesMerge() = runBlocking {
        lift("manual", 0, 200, 1000, 1001, manual = true)
        val source = source(workout("manual"))
        assertEquals(StructureProblem.BAD_CUT, source.divide(90).problem)
        assertTrue(editor.split(source.divide(90, after = 1)))
        assertEquals(listOf(90L, 110L), activities().map { it.exerciseMs })
        assertTrue(editor.merge(join(workout("manual"))))
        assertEquals(200L, activities().single().strengthMs)
        assertEquals(listOf(1000L, 1001L), gym.sets().map { it.confirmedUtcMs }.sorted())
        checkBackup()
    }

    @Test
    fun stalePreviewOverlapDropSequenceAndTimeChangesAreRejectedWithoutWrites() = runBlocking {
        lift("w", 0, 200, 30, 80)
        record("overlap", 190, 300)
        val preview = source(workout("w")).divide(30)
        gym.setWorkoutNote("w", "new")
        assertFalse(editor.split(preview))
        val overlap = join(workout("w"))
        assertEquals(StructureProblem.OVERLAP, overlap.problem)
        assertFalse(editor.merge(overlap))
        gym.insertCorrections(listOf(StrengthCorrectionEntity("drop", "w", "w-1", "flags", SetFlags(drop = true).encode(), 301, null)))
        assertEquals(StructureProblem.DROP, source(workout("w")).divide(30).problem)
        db.settingDao().put(SettingEntity(timeEditKey("w", true), "0:250:200"))
        db.settingDao().put(SettingEntity(timeEditKey("overlap", false), "190:350:300"))
        assertEquals(StructureProblem.TIME_EDIT, source(workout("w")).problem)
        assertEquals(StructureProblem.TIME_EDIT, source(movement("overlap")).problem)
        assertEquals("new", gym.workout("w")?.note)
        assertEquals(2, timeline.count())
    }

    @Test
    fun aFailureAfterMovingTheSamplesRollsBackBothRecordings() = runBlocking {
        record("w", 0, 130)
        sessions.insertHr(listOf(HrSampleEntity("w", 7, 100, 100, 110, null, null)))
        val preview = source(movement("w")).divide(70)
        assertNull(preview.problem)
        db.useWriterConnection { c ->
            c.usePrepared("""
                CREATE TRIGGER reject_boundary BEFORE INSERT ON session_event WHEN NEW.detail='split.v1'
                BEGIN SELECT RAISE(ABORT, 'test write failure'); END
            """.trimIndent()) { it.step() }
        }
        assertTrue(runCatching { editor.split(preview) }.isFailure)
        assertEquals(1, sessions.sessionCount())
        assertEquals(130L, sessions.session("w")?.endUtcMs)
        assertEquals(7L, sessions.hrSamples("w").single().seq)
        assertEquals(listOf("START", "STOP"), sessions.events("w").map { it.type })
    }

    @Test
    fun lapMarkStaysAtTheEndOfItsPartAndLaterCumulativeDistancesPreventAnEarlierCut() = runBlocking {
        record("w", 0, 100000)
        sessions.insertEvents(listOf(
            SessionEventEntity("w", 20, "LAP", 30000, 30000, "100.0"),
            SessionEventEntity("w", 40, "LAP", 70000, 70000, "200.0"),
        ))
        val source = source(movement("w"))
        assertEquals(StructureProblem.LAPS, source.divide(30000).problem)
        assertTrue(editor.split(source.divide(70000)))
        assertEquals(listOf(20L, 40L), sessions.events("w").filter { it.type == "LAP" }.map { it.seq })
        val second = timeline.finishedRefs().last().id
        assertTrue(sessions.events(second).none { it.type == "LAP" })
    }

    @Test
    fun trainingsOfTwoTemplateVersionsStayApartEvenIfBothAskForTheSame() = runBlocking {
        lift("a", 0, 100, 30)
        lift("b", 110, 200, 150)
        val content = Routine("Push", listOf(RoutineExercise("athlete:squat"))).encode()
        timeline.save(listOf(RoutineRow("copy-a", "a", content, versionId = "v1"), RoutineRow("copy-b", "b", content, versionId = "v2")))
        assertEquals(StructureProblem.TWO_TEMPLATES, join(workout("a")).problem)
        timeline.removeSnapshot("b")
        timeline.save(listOf(RoutineRow("copy-b", "b", content, versionId = "v1")))
        val same = join(workout("a"))
        assertEquals(null, same.problem)
        assertTrue(editor.merge(same))
        assertEquals("v1", db.unifiedDao().routinesNaming("athlete:squat").single().versionId)
    }

    @Test
    fun aStoredAutomaticQuotaFollowsTheChosenPartAndBothPinnedTargetsSurviveAConflict() = runBlocking {
        var clock = Instant.parse("2027-01-27T12:00:00Z").toEpochMilli()
        weeks.now = { clock }
        val plans = PlanStore(db.planDao(), gym, DayRepository(db.dayDao(), weeks), db, weeks).also { it.now = { clock } }
        val plan = """
            {"schemaVersion":1,"mode":"snapshot","planId":"weekly","baseRevision":null,"plan":{"name":"Weekly","timeZone":"Etc/UTC",
            "sessions":[{"key":"run","title":"Run","kind":"endurance","sport":"run","localDate":"2027-02-03"}],
            "quotas":[{"key":"easy","title":"Easy","kind":"endurance","timesPerWeek":2,"sport":"run"}]}}
        """.trimIndent()
        assertTrue(plans.apply((plans.preview(plan) as PreviewResult.Ready).preview, emptyMap()) is ApplyResult.Applied)
        val start = Instant.parse("2027-02-03T08:00:00Z").toEpochMilli()
        record("run", start, start + 120000)
        clock = Instant.parse("2027-02-09T12:00:00Z").toEpochMilli()
        plans.closeWeeks()
        suspend fun counted() = db.planDao().weeks().flatMap { closedWeekFromJson(it.content).counts }.single().activity
        assertEquals(movement("run"), counted())
        val division = source(movement("run")).divide(start + 60000, planSecond = true)
        assertTrue(editor.split(division))
        val next = movement(timeline.finishedRefs().last().id)
        assertEquals(next, counted())
        val links = db.planDao().links()
        assertEquals(1, links.count { it.revokedUtcMs == null })
        assertEquals(1, links.distinctBy { it.target }.size)
        assertEquals(LinkResult.LINKED, plans.link("run", ACTIVITY_ENDURANCE, plans.pin("weekly", "run")!!))
        val before = db.planDao().links()
        val conflict = join(movement("run"))
        assertEquals(StructureProblem.TWO_PLANS, conflict.problem)
        assertFalse(editor.merge(conflict))
        assertEquals(before, db.planDao().links())
        plans.unlink(ACTIVITY_ENDURANCE, "run")
        assertTrue(editor.merge(join(next)))
        val owner = workout(gym.workouts().single().id)
        assertEquals(owner, counted())
        assertTrue(db.planDao().links().all { it.activityKind == owner.kind && it.activityId == owner.id })
        assertEquals(before.map { it.target }, db.planDao().links().map { it.target })
        checkBackup()
    }
}
