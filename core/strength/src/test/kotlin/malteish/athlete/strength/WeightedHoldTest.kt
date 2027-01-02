package malteish.athlete.strength

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import malteish.athlete.plan.Catalog
import malteish.athlete.plan.InMemoryPlanRepository
import malteish.athlete.plan.MeasurementProfile.BODYWEIGHT_TIME
import malteish.athlete.plan.MeasurementProfile.TIME
import malteish.athlete.plan.MeasurementProfile.WEIGHT_TIME
import malteish.athlete.plan.PlanExchange
import malteish.athlete.plan.PreviewResult

/** Hanging and support holds: a time with the body weight, plus optional added weight or assistance. Invented values. */
class WeightedHoldTest {
    private val hang = "athlete:dead-hang"
    private val catalogue = Catalogue(emptyList())
    private val day = "2026-11-30"

    private fun workout(id: String, ref: String, vararg values: SetValues, corrections: List<StrengthCorrection> = emptyList()) = Workout(
        id, WorkoutState.FINISHED, Fixtures.T0, Fixtures.T0 + 600_000, "Europe/Berlin", day,
        entries = listOf(WorkoutEntry("$id-e", ref, sets = values.mapIndexed { i, v -> LoggedSet("$id-s$i", v, confirmedUtcMs = Fixtures.T0 + i) })),
        corrections = corrections,
    )

    private val mixed = workout("w", hang, SetValues(durationS = 60), SetValues(10_000, durationS = 30), SetValues(-20_000, durationS = 90), SetValues(0, durationS = 45))

    private fun import(text: String): StrengthData =
        importStrength(text, StrengthData(), 0).let { assertIs<StrengthImport.Ready>(it, (it as? StrengthImport.Invalid)?.errors.toString()).toAdd }

    @Test
    fun theHangsAndSupportHoldsTakeOptionalAddedWeight() {
        for (id in listOf("dead-hang", "active-hang", "one-arm-hang", "support-hold", "ring-support-hold")) {
            val profile = catalogue["athlete:$id"]!!.profile
            assertEquals(BODYWEIGHT_TIME, profile, id)
            for (load in listOf(null, 0L, 10_000L, -20_000L)) assertNull(problem(SetValues(load, durationS = 30), profile))
            assertEquals("missing:durationSeconds", problem(SetValues(10_000), profile))
            assertEquals("not_allowed:reps", problem(SetValues(reps = 3, durationS = 30), profile))
        }
    }

    @Test
    fun timesWithAndWithoutWeightDoNotReplaceEachOther() {
        val sets = setsOf(hang, listOf(mixed))
        assertEquals(mapOf(-20_000L to 90L, 0L to 60L, 10_000L to 30L), personalBests(sets).durationByLoad.mapValues { it.value.value })
        assertEquals(10_000, personalBests(sets).maxLoad!!.value)
        val shown = progress(sets).single()
        assertEquals(60, shown.maxUnloadedDurationS)
        assertEquals(10_000, shown.topLoadMilli)
        val loaded = progress(setsOf(hang, listOf(workout("x", hang, SetValues(10_000, durationS = 30))))).single()
        assertNull(loaded.maxUnloadedDurationS, "a loaded hold is no short hold without weight")
        val better = personalBests(setsOf(hang, listOf(mixed, workout("y", hang, SetValues(10_000, durationS = 35)))))
        assertEquals(listOf(60L, 35L), listOf(0L, 10_000L).map { better.durationByLoad.getValue(it).value })
    }

    @Test
    fun theNextSetKeepsTodaysWeightAndItsTime() {
        val last = lastTime(hang, listOf(mixed), null)!!
        assertEquals(SetValues(durationS = 60), prefill(0, last, null, emptyList()))
        val first = workout("t", hang, SetValues(10_000, durationS = 25)).effectiveEntries().single().sets
        assertEquals(SetValues(10_000, durationS = 30), prefill(1, last, null, first))
        assertEquals(SetValues(10_000, durationS = 25), prefill(3, last, null, first), "45 s without weight are no goal with 10 kg")
        val free = workout("f", hang, SetValues(durationS = 50)).effectiveEntries().single().sets
        assertEquals(SetValues(durationS = 45), prefill(3, last, null, free), "an empty load is none")
        val item = TemplateItem(hang, sets = 3, values = SetValues(10_000, durationS = 30))
        assertEquals(item.values, prefill(0, null, item, emptyList()))
        assertEquals(item.values, prefill(1, null, item, first), "the goal of a template stays")
    }

    @Test
    fun strengthDataKeepsPositiveNegativeAndMissingWeight() {
        val data = StrengthData(workouts = listOf(mixed), templates = listOf(
            Template("t", "T", createdUtcMs = 0, items = listOf(TemplateItem(hang, sets = 3, values = SetValues(10_000, durationS = 30)), TemplateItem(hang, sets = 2, values = SetValues(durationS = 40)))),
        ))
        assertEquals(data.canonical(), import(exportStrength(data, catalogue, 0)).canonical())
    }

    @Test
    fun earlierExchangesWithATimedExerciseStayImportable() {
        val correction = StrengthCorrection("c", "w-e", StrengthField.EXERCISE, hang, Fixtures.T0 + 10)
        val toHang = workout("w", "athlete:plank", SetValues(durationS = 30), corrections = listOf(correction))
        val toPlank = workout("v", hang, SetValues(durationS = 30), corrections = listOf(correction.copy(id = "d", targetId = "v-e", value = "athlete:plank")))
        // Logged after the change, while the card was already showing a hang.
        val loaded = toHang.copy(entries = listOf(toHang.entries.single().let { it.copy(sets = it.sets + LoggedSet("new", SetValues(10_000, durationS = 20), confirmedUtcMs = Fixtures.T0 + 20)) }))
        for (w in listOf(toHang, toPlank, loaded)) {
            val data = StrengthData(workouts = listOf(w))
            assertEquals(data.canonical(), import(exportStrength(data, catalogue, 0)).canonical())
        }
        val plank = StrengthData(workouts = listOf(workout("p", "athlete:plank", SetValues(10_000, durationS = 30))))
        assertIs<StrengthImport.Invalid>(importStrength(exportStrength(plank, catalogue, 0), StrengthData(), 0), "a plank still has no load")
    }

    @Test
    fun aChangeIsOnlyTakenBackWhenNoSetKeepsALoadWithoutItsField() {
        val change = StrengthCorrection("c", "w-e", StrengthField.EXERCISE, hang, 1)
        val free = workout("w", "athlete:plank", SetValues(durationS = 30), corrections = listOf(change))
        assertTrue(free.canRevoke("c", catalogue))
        val loaded = workout("w", "athlete:plank", SetValues(10_000, durationS = 30), corrections = listOf(change))
        assertFalse(loaded.canRevoke("c", catalogue))
        val emptied = loaded.copy(corrections = listOf(change, StrengthCorrection("l", "w-s0", StrengthField.LOAD, null, 2)))
        assertTrue(emptied.canRevoke("c", catalogue))
        val back = emptied.copy(corrections = listOf(change.copy(revokedUtcMs = 3), emptied.corrections[1]))
        assertFalse(back.canRevoke("l", catalogue), "the removed weight would come back to a plank")
        assertEquals(StrengthData(workouts = listOf(back)).canonical(), import(exportStrength(StrengthData(workouts = listOf(back)), catalogue, 0)).canonical())
        val broken = loaded.copy(corrections = listOf(change.copy(revokedUtcMs = 3)))
        assertIs<StrengthImport.Invalid>(importStrength(exportStrength(StrengthData(workouts = listOf(broken)), catalogue, 0), StrengthData(), 0))
    }

    @Test
    fun aHoldMergedIntoAWeightedOneStaysImportable() {
        val merged = workout("w", "athlete:weighted-plank", SetValues(durationS = 30), SetValues(-5_000, durationS = 20),
            corrections = listOf(StrengthCorrection("c", "w-e", StrengthField.EXERCISE, hang, 1)))
        val data = StrengthData(workouts = listOf(merged))
        assertEquals(data.canonical(), import(exportStrength(data, catalogue, 0)).canonical())
        assertFalse(merged.canRevoke("c", catalogue), "a weighted plank cannot hold assistance")
        val revoked = merged.copy(corrections = merged.corrections.map { it.copy(revokedUtcMs = 2) })
        assertIs<StrengthImport.Invalid>(importStrength(exportStrength(StrengthData(workouts = listOf(revoked)), catalogue, 0), StrengthData(), 0))
    }

    @Test
    fun onlyHoldsWithoutWeightBecomeAPlainTime() {
        assertTrue(canReassign(TIME, BODYWEIGHT_TIME, loaded = false))
        assertTrue(canReassign(BODYWEIGHT_TIME, TIME, loaded = false))
        assertFalse(canReassign(BODYWEIGHT_TIME, TIME, loaded = true))
        assertFalse(canReassign(WEIGHT_TIME, BODYWEIGHT_TIME, loaded = false))
    }

    @Test
    fun plansMayAddWeightOrLeaveItOut() {
        val catalog = Catalog(exercises = catalogue.planCatalog("en"))
        fun preview(load: String) = PlanExchange(InMemoryPlanRepository(), { catalog }).preview(
            """{"schemaVersion":1,"mode":"snapshot","planId":"test","baseRevision":null,"plan":{"name":"T","timeZone":"Europe/Berlin","sessions":[
            {"key":"a","title":"A","kind":"strength","localDate":"2027-01-04","sets":[{"key":"h","exercise":"$hang","sets":3,"durationSeconds":30$load}]}]}}""",
        )
        for (load in listOf("", ""","load":{"value":10,"unit":"kg"}""", ""","load":{"value":-20,"unit":"kg"}""")) {
            val result = preview(load)
            assertTrue(result is PreviewResult.Ready, "$load: ${(result as? PreviewResult.Rejected)?.errors}")
        }
    }

    @Test
    fun theCoachReportNamesTheAddedWeight() {
        val date = LocalDate.parse(day)
        val rows = CoachPeriod(listOf(mixed), date, date).report(catalogue, setOf(hang), false, "de").toCsv().trim().lines()
        assertTrue(rows[1].contains(",1,,,,,60,"), rows[1])
        assertTrue(rows[2].contains(",10,kg,Zusatzlast,,30,"), rows[2])
        assertTrue(rows[3].contains(",-20,kg,Zusatzlast,,90,"), rows[3])
    }
}
