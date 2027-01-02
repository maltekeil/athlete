package malteish.athlete.ui.strength

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import malteish.athlete.R
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.RoutineRow
import malteish.athlete.plan.MeasurementProfile
import malteish.athlete.plan.Prefill
import malteish.athlete.plan.Routine
import malteish.athlete.plan.RoutineExchange
import malteish.athlete.plan.RoutineExercise
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.EffectiveSet
import malteish.athlete.strength.Exercise
import malteish.athlete.strength.LastTime
import malteish.athlete.strength.LoadConvention
import malteish.athlete.strength.LoggedSet
import malteish.athlete.strength.SetFlags
import malteish.athlete.strength.SetValues
import malteish.athlete.strength.TemplateItem
import malteish.athlete.strength.Workout
import malteish.athlete.strength.WorkoutState
import malteish.athlete.strength.asTemplate
import malteish.athlete.strength.checkCatalogue
import malteish.athlete.strength.effectiveEntries
import malteish.athlete.strength.entriesFrom
import malteish.athlete.strength.entriesForRepeat
import malteish.athlete.strength.fromTemplate
import org.junit.Test

class PlanTargetTest {
    private val catalogue = Catalogue(emptyList())

    /** The German texts of the app, so the test reads what the card shows. */
    private val german: Texts = run {
        val texts = listOf("strings.xml", "strings_unified.xml").flatMap { file ->
            val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/values-de/$file")).documentElement
            listOf("string", "item").flatMap { tag ->
                val nodes = root.getElementsByTagName(tag)
                (0 until nodes.length).map { nodes.item(it) }.map { node ->
                    val plural = node.parentNode.takeIf { tag == "item" }?.attributes?.getNamedItem("name")?.nodeValue?.plus(":").orEmpty()
                    plural + (node.attributes.getNamedItem("name") ?: node.attributes.getNamedItem("quantity")).nodeValue to node.textContent
                }
            }
        }.toMap()
        fun names(type: Class<*>) = type.fields.associate { it.getInt(null) to it.name }
        val strings = names(R.string::class.java)
        val plurals = names(R.plurals::class.java)
        val lookup: Texts = { id, args ->
            val key = strings[id] ?: (plurals.getValue(id) + if (args.first() == 1) ":one" else ":other")
            texts.getValue(key).format(Locale.GERMANY, *args)
        }
        lookup
    }

    private fun set(load: Long? = null, reps: Int? = null, seconds: Int? = null): EffectiveSet {
        val logged = LoggedSet("s", SetValues(load, reps, seconds), confirmedUtcMs = 0)
        return EffectiveSet(logged, 0, logged.values, null, SetFlags(), false, emptySet())
    }

    private fun last(vararg sets: EffectiveSet) = LastTime("old", "2026-01-01", sets.toList(), null)

    private fun target(profile: MeasurementProfile, values: SetValues, sets: Int = 3, side: LoadConvention = LoadConvention.TOTAL) =
        targetText(TemplateItem("local:x", sets = sets, values = values), Exercise("local:x", mapOf("und" to "X"), profile, side), Locale.GERMANY, german)

    @Test fun everyProfileNamesItsTarget() {
        assertEquals("5 × 6 mit 32,5 kg", target(MeasurementProfile.WEIGHT_REPS, SetValues(32_500, 6), 5))
        assertEquals("3 × 9 mit 14 kg je Seite", target(MeasurementProfile.WEIGHT_REPS, SetValues(14_000, 9), side = LoadConvention.PER_SIDE))
        assertEquals("3 × 6 mit +7,5 kg", target(MeasurementProfile.BODYWEIGHT_REPS, SetValues(7_500, 6)))
        assertEquals("3 × 6 mit -15 kg", target(MeasurementProfile.BODYWEIGHT_REPS, SetValues(-15_000, 6)))
        assertEquals("3 × 6", target(MeasurementProfile.BODYWEIGHT_REPS, SetValues(reps = 6)))
        assertEquals("3 × 11", target(MeasurementProfile.REPS, SetValues(reps = 11)))
        assertEquals("3 × 0:40 min", target(MeasurementProfile.TIME, SetValues(durationS = 40)))
        assertEquals("1 × 1:00:00 h", target(MeasurementProfile.TIME, SetValues(durationS = 3600), 1))
        assertEquals("3 × 0:30 min mit 12 kg je Seite", target(MeasurementProfile.WEIGHT_TIME, SetValues(12_000, durationS = 30), side = LoadConvention.PER_SIDE))
        assertEquals("3 × 25 m mit 24 kg", target(MeasurementProfile.DISTANCE_WEIGHT, SetValues(24_000, distanceM = 25)))
        assertEquals("3 × 400 m · 1:50 min", target(MeasurementProfile.DISTANCE_TIME, SetValues(distanceM = 400, durationS = 110)))
        assertEquals("3 × 12 mit Stufe 7", target(MeasurementProfile.MACHINE_LEVEL, SetValues(7_000, 12), side = LoadConvention.PER_SIDE))
        assertEquals("2 × 4 Versuche · 0:20 min", target(MeasurementProfile.ATTEMPTS_TIME, SetValues(reps = 4, durationS = 20), 2))
        assertEquals("2 × 1 Versuch", target(MeasurementProfile.ATTEMPTS_TIME, SetValues(reps = 1), 2))
        assertEquals("3 Sätze", target(MeasurementProfile.WEIGHT_REPS, SetValues()))
        assertEquals("1 Satz mit 40 kg", target(MeasurementProfile.WEIGHT_REPS, SetValues(40_000), 1))
    }

    @Test fun planComesBeforeHistoryForTheFirstSetOnly() {
        val bench = catalogue["athlete:bench-press"]!!
        val item = TemplateItem(bench.ref, sets = 4, values = SetValues(32_500, 6))
        val history = last(set(22_500, 11), set(25_000, 9))
        assertEquals(SetValues(32_500, 6), bench.suggestedValues(history, item, emptyList(), plan = true))
        assertEquals(SetValues(32_500, 6), bench.suggestedValues(null, item, emptyList(), plan = true))
        assertEquals(SetValues(22_500, 11), bench.suggestedValues(history, item, emptyList()), "an own template keeps last time's values")
        assertEquals(SetValues(32_500, 6), bench.suggestedValues(null, item, emptyList()))
        assertEquals(SetValues(30_000, 5), bench.suggestedValues(history, item, listOf(set(30_000, 5)), plan = true), "the changed load stays")
        assertEquals(SetValues(32_500, 6), bench.suggestedValues(history, item, listOf(set(30_000, 5).copy(withdrawn = true)), plan = true))
    }

    @Test fun openFieldsComeFromLastTimeButNoAddedWeightMeansNone() {
        val bench = catalogue["athlete:bench-press"]!!
        val pullUp = catalogue["athlete:pull-up"]!!
        val history = last(set(22_500, 11))
        assertEquals(SetValues(22_500, 6), bench.suggestedValues(history, TemplateItem(bench.ref, sets = 3, values = SetValues(reps = 6)), emptyList(), plan = true))
        assertEquals(SetValues(reps = 6), pullUp.suggestedValues(history, TemplateItem(pullUp.ref, sets = 3, values = SetValues(reps = 6)), emptyList(), plan = true))
        assertEquals(SetValues(22_500, 11), bench.suggestedValues(history, TemplateItem(bench.ref, sets = 3), emptyList(), plan = true), "sets alone are no values")
    }

    @Test fun timesFollowThePlanInEverySet() {
        val hang = catalogue["athlete:dead-hang"]!!
        val item = TemplateItem(hang.ref, sets = 3, values = SetValues(durationS = 40))
        val history = last(set(seconds = 25), set(seconds = 20))
        assertEquals(40, hang.suggestedValues(history, item, emptyList(), plan = true)?.durationS)
        assertEquals(40, hang.suggestedValues(history, item, listOf(set(seconds = 33)), plan = true)?.durationS)
        assertEquals(20, hang.suggestedValues(history, item, listOf(set(seconds = 33)))?.durationS)
        val sauna = catalogue["athlete:sauna"]!!
        val heat = TemplateItem(sauna.ref, sets = 2, values = SetValues(durationS = 600))
        assertEquals(600, sauna.suggestedValues(history, heat, emptyList(), plan = true)?.durationS)
        assertEquals(900, sauna.suggestedValues(history, heat, emptyList())?.durationS)
        assertEquals(480, sauna.suggestedValues(history, heat, listOf(set(seconds = 480)), plan = true)?.durationS)
    }

    @Test fun instructionAndOwnNoteStaySeparate() {
        val routine = Routine("Plan", listOf(RoutineExercise("athlete:bench-press", sets = 3, reps = 6, note = "Slowly")), prefill = Prefill.PLAN)
        val pinned = Routine.decode(routine.encode())
        val item = pinned.asTemplate().items.single()
        val started = Workout("w", WorkoutState.ACTIVE, 0, null, "UTC", "1970-01-01", entries = entriesFrom(pinned.asTemplate()) { "e" })
        assertNull(started.entries.single().note, "the instruction never becomes the user's note")
        val noted = started.copy(entries = started.entries.map { it.copy(note = "Felt good") })
        assertEquals("Felt good" to "Slowly", noted.effectiveEntries().single().entry.note to item.note)
        assertTrue(noted.entries.single().fromTemplate)
        assertFalse(noted.copy(state = WorkoutState.FINISHED).entriesForRepeat { "r" }.single().fromTemplate, "a repeated training has no target")
    }

    @Test fun filesAreReadAsPlansUnlessTheySayOtherwise() {
        fun file(field: String) = """{"format":"athlete-training-routines","version":2,"routines":[{"name":"A",$field"exercises":[{"exercise":"athlete:squat","sets":3}]}]}"""
        fun read(field: String) = RoutineExchange.parse(file(field)).routines.single()
        assertEquals(Prefill.PLAN, read("").prefill)
        assertEquals(Prefill.PLAN, read(""""prefill":"plan",""").prefill)
        assertEquals(Prefill.LAST, read(""""prefill":"last",""").prefill)
        val own = Routine("Own", listOf(RoutineExercise("athlete:squat", sets = 3)))
        assertEquals(Prefill.LAST, RoutineExchange.parse(RoutineExchange.of(listOf(own)).encode()).routines.single().prefill)
        assertNull(Routine.decode(own.encode()).prefill)
        read("").checkCatalogue(catalogue)
    }

    @Test fun replacingTouchesOnlyTheChosenTemplateAndNoPinnedCopy() {
        val db = Room.inMemoryDatabaseBuilder<AppDatabase>().setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
        try {
            runBlocking {
                fun routine(name: String, reps: Int, dates: List<String> = emptyList()) = Routine(name, listOf(RoutineExercise("athlete:squat", sets = 3, reps = reps)), dates)
                val dao = db.unifiedDao()
                suspend fun stored() = dao.routines().first().map { SavedRoutine(it.id, it.workoutId, Routine.decode(it.content)) }
                dao.save(listOf(
                    RoutineRow("older", null, routine("A", 1).encode()), RoutineRow("newer", null, routine("A", 2, listOf("2027-02-01")).encode()),
                    RoutineRow("pinned", "training", routine("A", 2).encode()), RoutineRow("b", null, routine("B", 3).encode()),
                ))
                val imported = listOf(routine("A ", 7), routine("B", 8), routine("C", 9), routine("B", 10))
                val matches = replaceable(imported, stored())
                assertEquals(listOf("newer", "b", null, null), matches.map { it?.id }, "a stored template is replaced once")
                dao.saveTemplates(listOf(
                    RoutineRow("newer", null, imported[0].replacing(matches[0]!!.routine).encode()), RoutineRow("copy", null, imported[1].encode()),
                ))
                val after = stored().associate { it.id to it.routine }
                assertEquals(mapOf("older" to 1, "newer" to 7, "pinned" to 2, "b" to 3, "copy" to 8), after.mapValues { it.value.exercises.single().reps })
                assertEquals(listOf("2027-02-01"), after.getValue("newer").dates, "days chosen in the app stay")
                assertEquals(listOf("2027-03-01"), routine("A", 7, listOf("2027-03-01")).replacing(after.getValue("newer")).dates)
            }
        } finally {
            db.close()
        }
    }
}
