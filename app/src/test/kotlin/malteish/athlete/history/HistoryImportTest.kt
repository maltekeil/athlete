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
import malteish.athlete.plan.movement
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

    private val varied = """{"format":"athlete-history","schemaVersion":1,"timeZone":"Europe/Berlin",
        "exercises":[{"ref":"local:sauna","name":"Sauna","profile":"time"}],
        "activities":[{"name":"Eisbaden","countsAsTraining":false},{"name":"Sauna","countsAsTraining":false}],
        "sessions":[
          {"id":"climb","date":"2020-05-01","sport":"other","sportName":"Klettern","note":"Am Fels"},
          {"id":"swim","date":"2020-05-01","sport":"other","sportName":"Schwimmen","durationSeconds":1800,"rpe":4},
          {"id":"ice","date":"2020-05-01","sport":"other","sportName":"Eisbaden","durationSeconds":60,"rpe":9},
          {"id":"warm","date":"2020-05-02","sport":"strength","exercises":[{"exercise":"local:sauna","sets":[{"durationSeconds":900}]}]},
          {"id":"gym","date":"2020-05-02","sport":"strength","exercises":[
            {"exercise":"athlete:bench-press","sets":[{"reps":5,"load":{"value":60,"unit":"kg"}}]},
            {"exercise":"local:sauna","sets":[{"durationSeconds":900}]}]}]}"""

    private suspend fun allActivities() = db.planDao().enduranceSnapshot().let {
        Activity.build(it.endurance, it.corrections, db.strengthDao().all().toData(), it.log)
    }

    @Test fun namedActivitiesCountByTheirSwitchAndNeedNoDuration() = runBlocking {
        val preview = store.preview(varied)
        assertEquals(listOf("Eisbaden", "Sauna", "Klettern", "Schwimmen"), preview.activities.map { it.name })
        assertEquals(5, preview.workouts)
        assertEquals(0, preview.incomplete)
        store.save(preview)
        assertTrue(store.preview(varied).run { fresh.isEmpty() && activities.isEmpty() })

        val all = allActivities()
        assertEquals(5, all.count { it.performed })
        fun named(ref: String) = all.single { it.activity == ref }
        val climb = named("local:klettern")
        assertEquals("Am Fels", climb.note)
        assertTrue(climb.untimed)
        assertNull(climb.loadDurationMs)
        assertEquals("local:klettern", climb.movement)
        assertFalse(named("athlete:ice-bath").training)

        val warm = all.single { it.workout?.entries?.size == 1 }
        val gym = all.single { it.workout?.entries?.size == 2 }
        assertFalse(warm.hasStrength || warm.training)
        assertTrue(gym.hasStrength && gym.training)

        val day = java.time.LocalDate.parse("2020-05-02")
        val week = trainingWeek(all, day)
        assertEquals(setOf(climb.id, named("local:schwimmen").id, gym.id), week.trainings.map { it.id }.toSet())
        assertEquals(1800000L, week.totalMs)
        // Counts toward weekly quotas: neither the ice bath nor the sauna on its own.
        assertEquals(week.trainings.map { it.id }.toSet(), db.planDao().activities().map { it.id }.toSet())
        val load = malteish.athlete.ui.training.loadSources(all, malteish.athlete.ui.training.LoadSeries.SUBJECTIVE, emptyMap())
        assertFalse(load.any { it.activity.activity == "athlete:ice-bath" || it.activity.id == warm.id })

        val catalogue = Catalogue(db.strengthDao().all().toData().exercises)
        val period = malteish.athlete.ui.ComparisonPeriod(day.minusDays(6), day)
        val totals = malteish.athlete.ui.periodTotals(period, all, catalogue).values
        assertEquals(3.0, totals.getValue(malteish.athlete.ui.PeriodMetric.TRAININGS).total)
        assertEquals(1.0, totals.getValue(malteish.athlete.ui.PeriodMetric.WITH_STRENGTH).total)
        assertEquals(1.0, totals.getValue(malteish.athlete.ui.PeriodMetric.WORKING_SETS).total)
        // The climb without a duration does not hide the time of the swim.
        assertEquals(malteish.athlete.ui.PeriodValue(30.0, 1, 2), totals.getValue(malteish.athlete.ui.PeriodMetric.OTHER_CARDIO))
        assertFalse(malteish.athlete.ui.strengthTrends(all, catalogue, day).any { it.exercise.ref == "local:sauna" })
        assertEquals("local:schwimmen", malteish.athlete.ui.movementTrend(all, day)?.key)
    }

    @Test fun aStoredActivityKeepsItsSwitchAndName() = runBlocking {
        db.activityTypeDao().save(malteish.athlete.data.ActivityType("local:baden", "eisbaden", training = true, createdUtcMs = 1))
        val preview = store.preview(varied)
        assertFalse("Eisbaden" in preview.activities.map { it.name })
        // Named by hand between preview and saving: check again instead of storing it twice.
        db.activityTypeDao().save(malteish.athlete.data.ActivityType("local:wand", "Klettern", createdUtcMs = 1))
        assertTrue(assertFailsWith<HistoryError> { store.save(preview) }.conflict)
        store.save(store.preview(varied))
        val all = allActivities()
        assertTrue(all.single { it.activity == "local:baden" }.training)
        assertEquals(1, all.count { it.activity == "local:wand" })
    }

    @Test fun anEntryWithoutDurationLeavesTheCalendarOnReimport() = runBlocking {
        val source = file("""{"id":"climb","date":"2020-05-01","sport":"other","sportName":"Klettern"}""")
        val item = store.preview(source).fresh.single().row
        store.archive.insert(listOf(item.copy(sessionId = null, content = "{}")))
        val upgrade = store.preview(source)
        assertEquals(setOf("climb"), upgrade.upgrades)
        store.save(upgrade)
        assertFalse(store.archive.isCalendarEntry("climb"))
        assertEquals(1, allActivities().size)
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

    @Test fun hangsImportWithAndWithoutAddedWeight() = runBlocking {
        fun set(load: String) = """{"durationSeconds":30$load}"""
        fun kg(value: Int) = ""","load":{"value":$value,"unit":"kg"}"""
        store.save(store.preview(file("""{"id":"h","date":"2020-05-01","sport":"strength","exercises":[
            {"exercise":"athlete:dead-hang","sets":[${set("")},${set(kg(10))},${set(kg(-20))}]}]}""")))
        val sets = db.strengthDao().all().toData().workouts.single().entries.single().sets
        assertEquals(listOf(null, 10_000L, -20_000L).map { SetValues(it, durationS = 30) }, sets.map { it.values })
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

    @Test fun definitionsMayNameFamilyCategoryAndMuscles() = runBlocking {
        val rich = custom.replace("\"profile\":\"reps\"", "\"profile\":\"attempts_time\",\"variantOf\":\"athlete:muscle-up\",\"category\":\"skill\"," +
            "\"primaryMuscles\":[\"lats\"],\"secondaryMuscles\":[\"triceps\",\"abs\"]").replace("{\"reps\":4}", "{\"reps\":4,\"durationSeconds\":9}")
        store.save(store.preview(rich))
        val data = db.strengthDao().all().toData()
        val exercise = data.exercises.single()
        assertEquals("athlete:muscle-up", exercise.variantOf)
        assertEquals(ExerciseCategory.SKILL, exercise.category)
        assertEquals(listOf(Muscle.LATS), exercise.primaryMuscles)
        assertEquals(listOf(Muscle.TRICEPS, Muscle.ABS), exercise.secondaryMuscles)
        assertEquals(9, data.workouts.single().entries.single().sets.first().values.durationS)
        for (invalid in listOf(
            rich.replace("athlete:muscle-up", "athlete:missing"), rich.replace("athlete:muscle-up", "local:handstand"),
            rich.replace("[\"lats\"]", "[\"wing\"]"), rich.replace("\"skill\"", "\"hobby\""),
        )) assertFailsWith<HistoryError> { store.preview(invalid) }
    }

    @Test fun saunaAndIceBathAreBuiltInAndNoTraining() = runBlocking {
        val source = """{"format":"athlete-history","schemaVersion":1,"timeZone":"Europe/Berlin","sessions":[
            {"id":"ice","date":"2020-05-01","sport":"strength","exercises":[{"exercise":"athlete:ice-bath","sets":[{"durationSeconds":60}]}]},
            {"id":"gym","date":"2020-05-02","sport":"strength","exercises":[
                {"exercise":"athlete:squat","sets":[{"reps":5}]},{"exercise":"athlete:sauna","sets":[{"durationSeconds":900}]}]},
            {"id":"named","date":"2020-05-03","sport":"other","sportName":"Eisbaden","durationSeconds":60}]}"""
        val preview = store.preview(source)
        assertEquals("athlete:ice-bath", preview.activities.single().ref)
        store.save(preview.copy(activities = emptyList(), fresh = preview.fresh.take(2)))
        val days = Activity.build(emptyList(), emptyList(), db.strengthDao().all().toData()).associateBy { it.localDate.dayOfMonth }
        assertFalse(days.getValue(1).training)
        assertFalse(days.getValue(1).hasStrength)
        assertTrue(days.getValue(2).training)
        assertTrue(days.getValue(2).hasStrength)
        assertEquals(1, db.planDao().activities().size)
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

    @Test fun csvExampleAndReimport() = runBlocking {
        val text = java.io.File("../tools/history/trainingsverlauf.csv").readText()
        val draft = store.csv(text).copy(zone = "Europe/Berlin")
        val key = CsvKey("Paddeln", false)
        assertNull(draft.choices[key])
        val preview = store.preview(draft.copy(choices = draft.choices + (key to key.create()), outdoor = setOf(2)))
        assertEquals(4, preview.workouts)
        assertEquals(1, preview.journal)
        assertNull(db.dayDao().day("2026-05-04"))
        assertTrue(db.strengthDao().workouts().isEmpty())
        store.save(preview)
        val entries = db.strengthDao().all().toData().workouts.single().entries
        assertEquals(listOf(3, 2), entries.map { it.sets.size })
        assertEquals(52500L, entries.first().sets[1].values.loadMilli)
        assertEquals("Letzter Satz schwer", entries.first().note)
        assertEquals("Gut geschlafen", db.dayDao().day("2026-05-04")?.note)
        val ride = preview.fresh.firstNotNullOf { it.endurance }.session
        assertTrue(ride.outdoor)
        assertEquals(42500.0, db.sessionDao().summary(ride.id)?.distanceM)
        assertEquals(7200000L, db.sessionDao().summary(ride.id)?.activeMs)
        val again = store.preview(store.csv(text).copy(zone = draft.zone, outdoor = setOf(2)))
        assertEquals(4, again.unchanged)
        assertEquals(0, again.journal)
    }

    @Test fun csvEscapingAndInvalidCells() {
        val header = "\uFEFFÜbung;Datum;Kategorie;Übungskommentar;Dauer_min\r\n"
        val row = "Laufen;03.05.2020;Ausdauer;\"a;\"\"b\"\"\r\nc\";0,5"
        val parsed = parseHistoryCsv(header + row).single() as CsvRow
        assertEquals("a;\"b\"\nc", parsed.note)
        assertEquals(30, parsed.seconds)
        for (invalid in listOf(row + ";", row.replace("03.05", "31.02"), row.replace("0,5", "0.001"),
            row.replace("c\"", "c"), row.replace("Ausdauer", "X"))) {
            assertContains(assertFailsWith<HistoryError> { parseHistoryCsv(header + invalid) }.location, "CSV 2")
        }
        val pairs = (1..11).joinToString("") { ";Gewicht_kg_$it;Wdh_$it" }
        val sets = "Datum;Übung;Kategorie$pairs\n2020-05-04;Test;Kraft" + ";40;8".repeat(11)
        assertEquals(11, (parseHistoryCsv(sets).single() as CsvRow).sets.size)
        assertFailsWith<HistoryError> { parseHistoryCsv(sets.replaceFirst(";40;8", ";;")) }
    }

    @Test fun csvCustomExerciseAndConflictingNotes() = runBlocking {
        val text = "Datum;Übung;Kategorie;Tageskommentar;Gewicht_kg_1;Wdh_1\n" +
            "2020-05-05;Test;Kraft;A;4;8\n2020-05-05;Test;Kraft;B;5;7"
        val day = "2020-05-05"
        val key = CsvKey("Test", true)
        val target = key.create(malteish.athlete.plan.MeasurementProfile.WEIGHT_REPS, true)
        val draft = store.csv(text).copy(choices = mapOf(key to target))
        assertFailsWith<HistoryError> { store.preview(draft) }
        val edited = draft.copy(notes = mapOf(day to "A + B"), groups = mapOf(2 to "A", 3 to "B"))
        val preview = store.preview(edited)
        assertEquals(2, preview.workouts)
        db.dayDao().putDay(malteish.athlete.data.DayEntryEntity(day, "pause", "C", 1))
        assertFailsWith<HistoryError> { store.save(preview) }
        assertTrue(db.strengthDao().workouts().isEmpty())
        val reload = store.csv(text)
        assertNull(reload.notes[day])
        store.save(store.preview(edited.copy(previous = reload.previous)))
        assertEquals("pause", db.dayDao().day(day)?.pause)
        assertEquals(target, store.csv(text).choices[key])
    }

    @Test fun csvIdenticalRowsStaySeparate() = runBlocking {
        val text = "Datum;Übung;Kategorie\n" + "2020-05-06;Radfahren;Ausdauer\n".repeat(2)
        val preview = store.preview(store.csv(text))
        assertEquals(2, preview.workouts)
        assertEquals(0, preview.incomplete)
        store.save(preview)
        assertEquals(2, store.preview(store.csv(text)).unchanged)
    }

    @Test fun csvClockChangesAndConflictsIdentifyRow() = runBlocking {
        val header = "Datum;Übung;Kategorie;Uhrzeit;Dauer_min\n"
        for (day in listOf("2020-03-29", "2020-10-25")) {
            val draft = store.csv(header + "$day;Laufen;Ausdauer;02:30;20").copy(zone = "Europe/Berlin")
            assertContains(assertFailsWith<HistoryError> { store.preview(draft) }.location, "CSV 2")
        }
        val text = header + "2020-06-10;Radfahren;Ausdauer;00:00;30"
        store.save(store.preview(store.csv(text)))
        val changed = store.csv(text.dropLast(2) + "40")
        val error = assertFailsWith<HistoryError> { store.preview(changed) }
        assertTrue(error.conflict)
        assertContains(error.location, "CSV 2")
    }

    @Test fun csvDayNotesWithoutExerciseColumns() = runBlocking {
        val text = "Datum;Tageskommentar\n04.05.2020;Ruhetag\n2020-05-04;Ruhetag"
        val draft = store.csv(text)
        assertTrue(draft.rows.isEmpty())
        assertTrue(draft.choices.isEmpty())
        val batch = store.preview(draft)
        assertEquals(1, batch.journal)
        assertEquals(0, batch.workouts)
        assertEquals(0, batch.incomplete)
        assertTrue(batch.fresh.isEmpty())
        assertNull(db.dayDao().day("2020-05-04"))
        store.save(batch)
        val day = assertNotNull(db.dayDao().day("2020-05-04"))
        assertEquals("Ruhetag", day.note)
        assertNull(day.pause)
        val repeat = store.preview(store.csv(text))
        assertEquals(0, repeat.journal)
        assertEquals(1, repeat.unchanged)
        assertEquals(listOf("2020-05"), store.archive.months().first())
        assertEquals(day, store.archive.dayNotes("2020-05-01", "2020-05-31").first().single())
        assertTrue(store.archive.calendar("2020-05-01", "2020-05-31").first().isEmpty())
    }

    @Test fun csvStandaloneNotesAndTrainingShareTheDay() = runBlocking {
        val header = "Datum;Übung;Kategorie;Dauer_min;Tageskommentar\n"
        val text = header + "2020-05-04;;;;Frei\n2020-05-05;;;;Fit\n2020-05-05;Laufen;Ausdauer;20;Fit"
        val batch = store.preview(store.csv(text))
        assertEquals(1, batch.workouts)
        assertEquals(2, batch.journal)
        store.save(batch)
        assertEquals("Frei", db.dayDao().day("2020-05-04")?.note)
        assertEquals("Fit", db.dayDao().day("2020-05-05")?.note)
        for (bad in listOf("2020-05-04;;;20;Frei", "2020-05-04;;Kraft;;Frei", "2020-05-04;;;;", "31.02.2020;;;;Frei")) {
            assertFailsWith<HistoryError> { store.csv(header + bad) }
        }
        assertFailsWith<HistoryError> { store.preview(store.csv("Datum;Tageskommentar\n2020-05-04;Anders")) }
        Unit
    }
}
