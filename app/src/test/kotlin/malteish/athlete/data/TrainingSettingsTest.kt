package malteish.athlete.data

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import malteish.athlete.plan.ApplyResult
import malteish.athlete.plan.KIND_ENDURANCE
import malteish.athlete.plan.LinkResult
import malteish.athlete.plan.PlanStore
import malteish.athlete.plan.PreviewResult
import malteish.athlete.plan.Routine
import malteish.athlete.plan.RoutineExercise
import malteish.athlete.plan.Step
import malteish.athlete.plan.StepType
import malteish.athlete.plan.StoredWeekUpdater
import malteish.athlete.recording.MachineSample
import malteish.athlete.recording.MachineSource
import malteish.athlete.training.DayRepository
import malteish.athlete.training.RunEntry
import malteish.athlete.training.RunMeasure
import malteish.athlete.training.Running
import malteish.athlete.training.TrainingLimit
import malteish.athlete.ui.plan.limitWeeks
import malteish.athlete.ui.plan.mondayWeek
import malteish.athlete.ui.strength.SavedRoutine
import org.junit.After
import org.junit.Test

class TrainingSettingsTest {
    private val db = Room.inMemoryDatabaseBuilder<AppDatabase>().setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
    private val day = LocalDate.parse("2027-02-03")
    private val now = Instant.parse("2027-02-03T11:00:00Z").toEpochMilli()
    private val weeks = StoredWeekUpdater(db).also { it.now = { now } }
    private val run = SessionEntity("same", "RUNNING", false, "FINISHED", now - 60_000, now, "UTC", day.toString(), 0, null, null, null, true)
    private val rule = TrainingLimit("one", RunMeasure.MINUTES, 5, day, day.plusDays(2), "Test • \"abc\"\n123")
    private val extras = TrainingExtras(0, 100, "road / gravel")

    @After
    fun close() = db.close()

    @Test
    fun optionalValuesSurviveStorageAndWrongDatesDoNotLoad() {
        assertEquals(listOf(rule), decodeLimits(encodeLimits(listOf(rule))))
        assertFails { decodeLimits(encodeLimits(listOf(rule, rule))) }
        assertFails { decodeLimits(encodeLimits(listOf(rule)).replace("2027-02-05", "2027-02-01")) }
        assertFails { TrainingExtras.decode("""{"jumps":-1}""") }
        assertEquals(extras, TrainingExtras.decode(extras.encode()))
        assertEquals(TrainingExtras(jumps = 0), TrainingExtras.decode("""{"jumps":0}"""))
        assertNull(TrainingExtras().encode())
    }

    @Test
    fun deletingOnlyTheRightKindRemovesItsExtras() = runBlocking {
        val settings = db.settingDao()
        weeks.insertManualSession(run, emptyList(), emptyList())
        weeks.insertManualWorkout(StrengthWorkoutEntity("same", "finished", now - 120_000, now, "UTC", day.toString(), null, null, null, true))
        val session = trainingExtrasKey("same", false)
        val workout = trainingExtrasKey("same", true)
        settings.put(SettingEntity(session, extras.encode()!!))
        settings.put(SettingEntity(workout, extras.encode()!!))
        settings.put(SettingEntity(LIMITS_KEY, encodeLimits(listOf(rule))))
        weeks.deleteSession("same")
        assertNull(settings.get(session))
        assertEquals(extras, TrainingExtras.decode(settings.get(workout)))
        weeks.deleteWorkout("same")
        assertNull(settings.get(workout))
        assertEquals(listOf(rule), decodeLimits(settings.get(LIMITS_KEY)))
    }

    @Test
    fun aCachedSpeedEstimateNeedsAnIndependentDistanceSource() = runBlocking {
        val dao = db.sessionDao()
        val speed = SessionCorrectionEntity("speed", run.id, "SPEED_KMH", "9", now, null)
        weeks.insertManualSession(run, emptyList(), listOf(speed))
        assertEquals(SpeedEntry(run.id, null), dao.speedEntriesWithoutDistance().first().single())
        dao.insertCorrections(listOf(speed.copy(id = "entered", field = "DISTANCE_M", value = "150")))
        assertTrue(dao.speedEntriesWithoutDistance().first().isEmpty())
        dao.revokeCorrection("entered", now)
        val measured = MachineSample(MachineSource.TREADMILL, 2.5, 150.0).encode()
        dao.insertEvents(listOf(
            SessionEventEntity(run.id, 1, "MACHINE_SAMPLE", now, 0, measured),
            SessionEventEntity(run.id, 2, "MACHINE_SAMPLE", now + 1, 0, "after the corrected end"),
        ))
        assertEquals(SpeedEntry(run.id, measured), dao.speedEntriesWithoutDistance().first().single())
    }

    @Test
    fun planPreviewReplacesOneAppointmentAndRespondsToLateLinksAndPauseDays() = runBlocking {
        val store = PlanStore(db.planDao(), db.strengthDao(), DayRepository(db.dayDao(), weeks), db, weeks).also { it.now = { now } }
        val text = """{"schemaVersion":1,"mode":"snapshot","planId":"weekly","baseRevision":null,
          "plan":{"name":"Weekly","timeZone":"Etc/UTC","sessions":[{"key":"test-run","title":"Run",
          "kind":"endurance","sport":"run","localDate":"$day"}]}}"""
        val preview = (store.preview(text) as PreviewResult.Ready).preview
        assertTrue(store.apply(preview, emptyMap()) is ApplyResult.Applied)
        val session = store.data.first().plans.single().sessions.single()
        val draft = session.copy(steps = listOf(Step("part", StepType.INTERVAL, "run", 300)))
        val rows = listOf(SavedRoutine("t", null, Routine("T", listOf(RoutineExercise(sport = "RUNNING", program = "run 60")), listOf(day.plusDays(1).toString()))))
        suspend fun report(paused: Set<String> = emptySet(), logged: List<RunEntry> = emptyList()) =
            limitWeeks(store.data.first(), listOf(rule), mondayWeek(day), day, logged, emptyList(), rows, paused, "weekly", draft).single()
        val result = report()
        assertTrue(result.conflict)
        assertFalse(result.includingPlan.incomplete)
        assertEquals(6.0, result.includingPlan.value)
        assertFalse(report(setOf(day.plusDays(1).toString())).conflict)
        weeks.insertManualSession(run, emptyList(), emptyList())
        assertEquals(LinkResult.LINKED, store.link(run.id, KIND_ENDURANCE, store.pin("weekly", session.key)!!))
        val logged = listOf(RunEntry(day, Running(60_000, 150.0)))
        assertEquals(2.0, report(logged = logged).includingPlan.value)
        assertTrue(store.unlink(KIND_ENDURANCE, run.id))
        assertEquals(7.0, report(logged = logged).includingPlan.value)
    }
}
