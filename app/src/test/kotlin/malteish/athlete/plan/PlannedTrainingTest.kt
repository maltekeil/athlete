package malteish.athlete.plan

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.SessionEntity
import malteish.athlete.data.SessionEventEntity
import malteish.athlete.data.SessionSummaryEntity
import malteish.athlete.data.StrengthEntryEntity
import malteish.athlete.data.StrengthSetEntity
import malteish.athlete.data.TrainingPart
import malteish.athlete.data.toData
import malteish.athlete.recording.PartStart
import malteish.athlete.recording.startPart
import malteish.athlete.training.DayRepository
import org.junit.After
import org.junit.Test

/** A run started from the plan that continues as one training with strength exercises. */
class PlannedTrainingTest {
    private val db = Room.inMemoryDatabaseBuilder<AppDatabase>().setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
    private val weeks = StoredWeekUpdater(db)
    private var clock = ms("2027-02-03T17:00:00Z")
    private val store = PlanStore(db.planDao(), db.strengthDao(), DayRepository(db.dayDao(), weeks), db, weeks).also {
        it.now = { clock }
        weeks.now = { clock }
    }
    private val day = LocalDate.parse("2027-02-03")
    private val plan = """
        {"schemaVersion":1,"mode":"snapshot","planId":"weekly","baseRevision":null,"plan":{"name":"Weekly","timeZone":"Europe/Berlin",
         "sessions":[{"key":"run-1","title":"Tempo run","kind":"endurance","sport":"run","localDate":"2027-02-03"}],
         "quotas":[{"key":"easy-run","title":"Easy run","kind":"endurance","timesPerWeek":2,"sport":"run"},
                   {"key":"strength","title":"Strength","kind":"strength","timesPerWeek":2}]}}
    """.trimIndent()

    @After
    fun close() = db.close()

    private fun ms(text: String) = Instant.parse(text).toEpochMilli()
    private fun data(): PlanData = runBlocking { store.data.first() }
    private fun balance() = data().tracker.weeklyBalance("weekly", day)
    private fun counts() = balance().quotas.associate { it.quotaKey to it.count }
    private fun status() = balance().entries.single { it.sessionKey == "run-1" }.status

    private fun importPlan() = runBlocking {
        val preview = (store.preview(plan) as PreviewResult.Ready).preview
        assertTrue(store.apply(preview, emptyMap()) is ApplyResult.Applied)
    }

    private fun startRun(training: String, target: String): PartStart = runBlocking {
        val run = SessionEntity("run-$training", "RUNNING", false, "RECORDING", clock, null, "Europe/Berlin", day.toString(), 0, null, null, null)
        db.startPart(run, TrainingPart(run.id, training, false, false, "main"), isNew = true, PlanStore.linkRowFromJson("link-$training", training, KIND_STRENGTH, target, clock))
    }

    /** Twenty minutes of running, then one strength set, then the end of the training. */
    private fun runThenLift(training: String) = runBlocking {
        val run = "run-$training"
        val start = clock
        clock += 20 * 60_000
        db.sessionDao().insertEvents(listOf(SessionEventEntity(run, 1, "START", start, 0, null), SessionEventEntity(run, 2, "STOP", clock, 0, null)))
        weeks.finishSession(run, clock)
        db.sessionDao().upsertSummary(SessionSummaryEntity(run, 1, clock, clock - start, clock - start, 3000.0, null, null, 0))
        assertEquals(BalanceStatus.OPEN, status(), "nothing counts before the training is finished")
        assertEquals(0, counts()["easy-run"])
        db.strengthDao().insertEntries(listOf(StrengthEntryEntity("entry-$training", training, 0, "athlete:squat", null, null, null)))
        clock += 5 * 60_000
        db.strengthDao().insertSets(listOf(
            StrengthSetEntity("set-$training", training, "entry-$training", 0, 40_000, 8, null, null, null, false, false, false, clock, false),
        ))
        weeks.finishWorkout(training, clock)
    }

    @Test
    fun completesItsAppointmentOnce() = runBlocking {
        importPlan()
        assertEquals(PartStart.STARTED, startRun("one", store.pin("weekly", "run-1")!!.toJson()))
        runThenLift("one")
        assertEquals(BalanceStatus.COMPLETED, status())
        assertEquals(mapOf("easy-run" to 0, "strength" to 0), counts(), "an appointment never counts for a quota too")
        assertEquals("one", data().links.keys.single().id)
        // The same appointment is not started a second time, and nothing is written for it.
        assertEquals(PartStart.SESSION_TAKEN, startRun("two", store.pin("weekly", "run-1")!!.toJson()))
        assertNull(db.strengthDao().activeWorkout())
        assertNull(db.sessionDao().session("run-two"))
    }

    @Test
    fun countsOnceForItsQuotaAlsoInAStoredWeekAndKeepsItsVolumes() = runBlocking {
        importPlan()
        assertEquals(PartStart.STARTED, startRun("one", store.pinQuota("weekly", "easy-run", day, CountedBy.STARTED)!!.toJson()))
        runThenLift("one")
        assertEquals(mapOf("easy-run" to 1, "strength" to 0), counts())
        val log = db.planDao().enduranceSnapshot()
        val activities = Activity.build(log.endurance, log.corrections, db.strengthDao().all().toData(), log.log)
        val training = activities.single()
        assertEquals(1, training.movements.size)
        assertTrue(training.hasStrength)
        assertEquals(20 * 60_000L, training.time?.runMs)
        assertEquals(20 * 60L, training.actualEndurance()?.activeSeconds)
        assertEquals(1, trainingWeek(activities, day).count)
        clock = ms("2027-02-09T12:00:00Z")
        store.closeWeeks()
        assertEquals(mapOf("easy-run" to 1, "strength" to 0), counts())
        assertTrue(balance().quotas.all { it.stored })
    }

    @Test
    fun canBeAssignedAgainAfterItWasTakenOff() = runBlocking {
        importPlan()
        startRun("one", store.pin("weekly", "run-1")!!.toJson())
        runThenLift("one")
        assertTrue(store.unlink(KIND_STRENGTH, "one"))
        assertEquals(BalanceStatus.OPEN, status())
        assertEquals(mapOf("easy-run" to 0, "strength" to 0), counts(), "nothing counts by itself")
        assertEquals(LinkResult.LINKED, store.link("one", KIND_STRENGTH, store.pin("weekly", "run-1")!!))
        assertEquals(BalanceStatus.COMPLETED, status())
        // The same for a quota, also once the week is over and stored.
        store.unlink(KIND_STRENGTH, "one")
        assertTrue(store.linkQuota("one", KIND_STRENGTH, store.pinQuota("weekly", "easy-run", day, CountedBy.ASSIGNED)!!))
        assertEquals(mapOf("easy-run" to 1, "strength" to 0), counts())
        clock = ms("2027-02-09T12:00:00Z")
        store.closeWeeks()
        store.unlink(KIND_STRENGTH, "one")
        assertEquals(mapOf("easy-run" to 0, "strength" to 0), counts())
        assertTrue(store.linkQuota("one", KIND_STRENGTH, store.pinQuota("weekly", "easy-run", day, CountedBy.ASSIGNED)!!))
        assertEquals(mapOf("easy-run" to 1, "strength" to 0), counts())
        assertTrue(balance().quotas.all { it.stored })
    }

    /** docs/formats/evaluation-format.md: a quota names a combined training as `strength`, the activity is a `training`. */
    @Test
    fun theEvaluationExportNamesItsQuotaTrainingById() = runBlocking {
        importPlan()
        startRun("one", store.pinQuota("weekly", "easy-run", day, CountedBy.STARTED)!!.toJson())
        runThenLift("one")
        val b = balance()
        val training = EvalActivity("one", "training", day, "Europe/Berlin", 0, sections = listOf(EvalActivity("run-one", "endurance", day, "Europe/Berlin", 0)))
        val week = EvalWeek("weekly", LocalDate.parse(b.weekStart), b.completed, b.planned, emptyList(), quotas = b.quotas, weekEnd = LocalDate.parse(b.weekEnd))
        val doc = Json.parseToJsonElement(Evaluation.write(EvaluationOptions(day, day), listOf(training), listOf(week), emptyList(), 0)).jsonObject
        fun JsonElement.text(key: String) = jsonObject.getValue(key).jsonPrimitive.content
        val item = doc.getValue("activities").jsonArray.single()
        val reference = doc.getValue("planWeeks").jsonArray.single().jsonObject.getValue("quotas").jsonArray
            .single { it.text("quotaKey") == "easy-run" }.jsonObject.getValue("activities").jsonArray.single()
        assertEquals("training", item.text("kind"))
        assertEquals("strength", reference.text("kind"))
        assertEquals(item.text("id"), reference.text("id"))
    }
}
