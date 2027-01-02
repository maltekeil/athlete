package malteish.athlete.ui.strength

import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import malteish.athlete.plan.MeasurementProfile
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.EffectiveEntry
import malteish.athlete.strength.EffectiveSet
import malteish.athlete.strength.Exercise
import malteish.athlete.strength.LastTime
import malteish.athlete.strength.LoadConvention
import malteish.athlete.strength.LoggedSet
import malteish.athlete.strength.SetFlags
import malteish.athlete.strength.SetValues
import malteish.athlete.strength.WorkoutEntry
import malteish.athlete.ui.ListOrder
import org.junit.Test

class WorkoutScreenTest {
    private val sauna = Exercise("local:sauna", mapOf("und" to "Sauna"), MeasurementProfile.TIME, LoadConvention.TOTAL)

    private fun timedSet(id: String, seconds: Int): EffectiveSet {
        val set = LoggedSet(id, SetValues(durationS = seconds), confirmedUtcMs = 0)
        return EffectiveSet(set, 0, set.values, null, SetFlags(), false, emptySet())
    }

    @Test
    fun saunaStartsAtFifteenMinutesThenRepeatsTodaysLastSavedDuration() {
        val last = LastTime("old", "2026-01-01", listOf(timedSet("old", 720)), null)
        val first = SetDraft.of(sauna.suggestedValues(last, null, emptyList()), Locale.GERMANY, exercise = sauna)
        assertTrue(first.minutes)
        assertEquals("15", first.duration)
        assertEquals(900, first.values().durationS)
        val shorter = first.stepDuration(-1).stepDuration(-1)
        assertEquals(780, shorter.values().durationS)
        assertEquals(840, shorter.stepDuration(1).values().durationS)
        val today = listOf(timedSet("1", 780), timedSet("2", 780), timedSet("3", 600).copy(withdrawn = true))
        assertEquals(780, sauna.suggestedValues(last, null, today)?.durationS)
        assertEquals(720, sauna.copy(names = mapOf("und" to "Plank")).suggestedValues(last, null, today)?.durationS)
        assertTrue(SetDraft.of(SetValues(durationS = 240), Locale.US, exercise = sauna).minutes)
    }

    @Test
    fun minutesRoundTripWithoutTruncatingSecondsOrOverflowing() {
        fun duration(seconds: Int) = SetDraft.of(SetValues(durationS = seconds), Locale.US)
        assertFalse(duration(240).minutes)
        assertTrue(duration(300).minutes)
        assertEquals("5", duration(300).duration)
        assertEquals("300", duration(300).withDurationUnit(false)?.duration)
        assertEquals(305, duration(305).values().durationS)
        assertEquals(null, duration(305).withDurationUnit(true))
        assertEquals(310, duration(305).stepDuration(1).values().durationS)
        assertFalse(duration(300).copy(duration = Int.MAX_VALUE.toString()).valid(MeasurementProfile.TIME))
    }

    @Test
    fun durationButtonsCrossFiveMinutesInBothDirections() {
        val short = SetDraft.of(SetValues(durationS = 295), Locale.GERMANY)
        val five = short.stepDuration(1)
        assertTrue(five.minutes)
        assertEquals("5", five.duration)
        assertEquals(300, five.values().durationS)
        val six = five.stepDuration(1)
        assertEquals("6", six.duration)
        assertEquals(360, six.values().durationS)
        assertEquals(five, six.stepDuration(-1))
        assertEquals(short, five.stepDuration(-1))
        assertEquals(short, SetDraft.of(SetValues(durationS = 300), Locale.US).stepDuration(-1))
    }

    @Test
    fun durationButtonsRespectChosenUnitsAndSaunaBelowFiveMinutes() {
        val five = SetDraft.of(SetValues(durationS = 300), Locale.US)
        val seconds = checkNotNull(five.withDurationUnit(false))
        assertEquals(305, seconds.stepDuration(1).values().durationS)
        assertEquals(seconds, seconds.stepDuration(-1).stepDuration(1))
        val minutes = checkNotNull(seconds.withDurationUnit(true))
        val saunaFive = SetDraft.of(SetValues(durationS = 300), Locale.US, exercise = sauna)
        for (draft in listOf(minutes, saunaFive)) {
            val four = draft.stepDuration(-1)
            assertTrue(four.minutes)
            assertEquals(240, four.values().durationS)
            assertEquals(180, four.stepDuration(-1).values().durationS)
        }
    }

    @Test
    fun typingPreservesUnitsAndStepDoesNotRoundOrOverflow() {
        val typed = SetDraft(duration = "3").copy(duration = "30").copy(duration = "300")
        assertFalse(typed.minutes)
        assertEquals(300, typed.values().durationS)
        assertEquals(360, typed.stepDuration(1).values().durationS)
        val remainder = typed.copy(duration = "301")
        assertEquals(306, remainder.stepDuration(1).values().durationS)
        assertEquals(296, remainder.stepDuration(-1).values().durationS)
        val max = typed.copy(duration = Int.MAX_VALUE.toString())
        assertEquals(max, max.stepDuration(1))
        val inMinutes = SetDraft.of(SetValues(durationS = 300), Locale.US).copy(duration = "1")
        assertEquals(120, inMinutes.stepDuration(1).values().durationS)
    }

    @Test
    fun foldedCardsShowLastLoggedValuesUnlessCircuitShortcutsAreEnabled() {
        val first = timedSet("a", 900)
        val second = timedSet("b", 780)
        val entry = EffectiveEntry(WorkoutEntry("1", sauna.ref), sauna.ref, false, listOf(first, second))
        assertEquals(second, entry.foldedReceipt(quickSets = false))
        assertEquals(null, entry.foldedReceipt(quickSets = true))
        assertEquals(first, entry.copy(sets = listOf(first, second.copy(withdrawn = true))).foldedReceipt(false))
        assertEquals(null, entry.copy(sets = listOf(first.copy(withdrawn = true))).foldedReceipt(false))
    }

    @Test
    fun enoughRoomForTheNextButtonWhenAPendingRowDisappearsAtTheEnd() {
        assertEquals(0, extraScrollSpace(120, contentEnd = 920, viewportEnd = 800))
        assertEquals(48, extraScrollSpace(120, contentEnd = 872, viewportEnd = 800))
        assertEquals(160, extraScrollSpace(120, contentEnd = 760, viewportEnd = 800))
        assertEquals(0, extraScrollSpace(-20, contentEnd = 760, viewportEnd = 800))
    }

    @Test
    fun weightAndRepsStackBeforeTheyGetTooNarrow() {
        // The card leaves 60 dp of a phone's width to margins.
        assertTrue(setFieldsSideBySide(448f - 60, 1f))
        assertTrue(setFieldsSideBySide(411f - 60, 1f))
        assertTrue(setFieldsSideBySide(411f - 60, 1.15f))
        assertFalse(setFieldsSideBySide(411f - 60, 1.3f))
        assertFalse(setFieldsSideBySide(340f - 60, 1f))
    }

    @Test
    fun draggingPutsAnExerciseInThePlaceOfAnother() {
        val ids = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "c", "a", "d"), moved(ids, "a", "c"))
        assertEquals(listOf("d", "a", "b", "c"), moved(ids, "d", "a"))
        assertEquals(ids, moved(ids, "b", "b"))
    }

    @Test
    fun copiedInputIsNotConsumedByRestoringADifferentSet() {
        val first = SetDraft(load = "40", reps = "8")
        val next = SetDraft(load = "52,5", reps = "6")
        val remaining = SetInput(listOf(first, next).map { PendingSet(it, copied = true) }).remove(0)
        assertTrue(remaining.showList)
        assertEquals(listOf(next), remaining.restore("earlier").rows.map { it.draft })
        val undo = remaining.undo("last", first)
        assertEquals(listOf(first, next), undo.restore("earlier").rows.map { it.draft })
        assertEquals(remaining, undo.restore("last"))
        assertEquals(remaining, undo.remove(0))
    }

    @Test
    fun aQuickSecondTapWaitsUntilTheCardShowsTheStoredSet() {
        val drawn = SetInput(listOf("40", "45", "50").map { PendingSet(SetDraft(load = it, reps = "8"), copied = true) })
        val current = drawn.remove(0)
        val before = EffectiveEntry(WorkoutEntry("1", "bench"), "bench", false, emptyList())
        val set = LoggedSet("a", SetValues(), confirmedUtcMs = 0)
        val after = before.copy(sets = listOf(EffectiveSet(set, 0, set.values, null, SetFlags(), false, emptySet())))
        assertTrue(before.upToDate(drawn, drawn, stored = null))
        // Values, log or both can lag behind the save.
        assertFalse(before.upToDate(drawn, current, stored = "a"))
        assertFalse(before.upToDate(current, current, stored = "a"))
        assertFalse(after.upToDate(drawn, current, stored = "a"))
        assertTrue(after.upToDate(current, current, stored = "a"))
        assertEquals("45", current.rows.first().draft.load)
    }

    @Test
    fun undoPreservesTheNextInputAndMatchesIdenticalSetsById() {
        val set = SetDraft(reps = "5")
        val typing = SetInput().edit(0, SetDraft(load = "42,"))
        val undo = typing.undo("b", set).undo("a", set)
        assertTrue(undo.showList)
        val edited = undo.edit(0, set.copy(reps = "4")).restore("b")
        assertEquals(listOf("4", ""), edited.rows.map { it.draft.reps })
        assertEquals(typing, edited.restore("a"))
        assertEquals(typing, edited.remove(0))
        val single = SetInput().undo("a", set)
        assertFalse(single.showList)
        assertEquals(single, single.undo("a", set))
        assertEquals(SetInput(), single.restore("a"))
    }

    @Test
    fun onlyTheFirstExerciseIsOpenInANewTraining() {
        val entries = listOf("pull", "dip").map { EffectiveEntry(WorkoutEntry(it, it), it, false, emptyList()) }
        assertEquals(listOf("pull"), initiallyOpen(entries))
        assertEquals(emptyList(), initiallyOpen(emptyList()))
    }

    @Test
    fun valuesTypedForOneExerciseAreNotOfferedForAnother() {
        val bench = EffectiveEntry(WorkoutEntry("1", "athlete:bench-press"), "athlete:bench-press", false, emptyList())
        val changed = bench.copy(exerciseRef = "athlete:squat", exerciseCorrected = true)
        val drafts = mapOf(bench.draftKey to "typed")
        assertEquals(null, drafts[changed.draftKey])
        assertEquals("typed", drafts[changed.copy(exerciseRef = "athlete:bench-press").draftKey])
    }

    @Test
    fun anExerciseWithoutSetsIsOnlyExchangedForOneMeasuredAlike() {
        val catalogue = Catalogue(emptyList())
        for (ref in listOf("athlete:bench-press", "athlete:side-plank")) {
            val empty = EffectiveEntry(WorkoutEntry("1", ref), ref, false, emptyList())
            assertEquals(catalogue[ref]!!.profile, empty.exchangeProfile(catalogue))
        }
    }

    @Test
    fun aHangWithAddedWeightIsNotExchangedForAPlainTime() {
        val catalogue = Catalogue(emptyList())
        val plank = catalogue["athlete:plank"]!!
        val support = catalogue["athlete:support-hold"]!!
        fun entry(ref: String, set: EffectiveSet) = EffectiveEntry(WorkoutEntry("1", ref, sets = listOf(set.set)), ref, false, listOf(set))
        val free = timedSet("s", 30)
        val loaded = free.copy(values = free.values.copy(loadMilli = 10_000), withdrawn = true)
        assertTrue(entry("athlete:dead-hang", free).canBecome(plank, catalogue))
        assertFalse(entry("athlete:dead-hang", loaded).canBecome(plank, catalogue))
        assertTrue(entry("athlete:dead-hang", loaded).canBecome(support, catalogue))
        assertTrue(entry("athlete:plank", free).canBecome(support, catalogue))
        assertFalse(entry("athlete:plank", free).canBecome(catalogue["athlete:pull-up"]!!, catalogue))
    }

    @Test
    fun addedWeightOfAHangIsTypedLikeThatOfAPullUp() {
        val profile = MeasurementProfile.BODYWEIGHT_TIME
        for ((text, load) in listOf("" to null, "10" to 10_000L, "-20,5" to -20_500L)) {
            val draft = SetDraft(load = text, duration = "30")
            assertTrue(draft.valid(profile), text)
            assertEquals(SetValues(load, durationS = 30), draft.values())
            assertEquals(text, SetDraft.of(draft.values(), Locale.GERMAN).load)
        }
        assertFalse(SetDraft(load = "-20", duration = "30").valid(MeasurementProfile.WEIGHT_TIME))
    }

    @Test
    fun variantsAreFoldedUnderTheirFamily() {
        val own = Exercise("local:my-squat", mapOf("und" to "Meine Kniebeuge"), MeasurementProfile.REPS, LoadConvention.TOTAL, variantOf = "athlete:front-squat", custom = true)
        val catalogue = Catalogue(listOf(own))
        val all = choices(catalogue.active("de"), listOf(Choice("RUNNING", "Laufen")), "", "de")
        val closed = familyRows(all, catalogue, emptyList())
        assertEquals(all.size, closed.sumOf { 1 + it.variants }, "nothing is lost")
        assertFalse(closed.any { it.nested || it.choice.key == "athlete:front-squat" })
        val open = familyRows(all, catalogue, listOf("athlete:squat"))
        val squat = open.indexOfFirst { it.choice.key == "athlete:squat" }
        val nested = open.drop(squat + 1).takeWhile { it.nested }.map { it.choice.key }
        assertEquals(open[squat].variants, nested.size)
        assertTrue(nested.containsAll(listOf("athlete:front-squat", "local:my-squat")))
        val filtered = familyRows(all.filter { it.key != "athlete:squat" }, catalogue, emptyList())
        assertTrue(filtered.any { it.choice.key == "athlete:front-squat" }, "without its head a variant stands alone")
    }

    @Test
    fun movementsAreFoundTogetherWithExercises() {
        val catalogue = Catalogue(emptyList())
        val movements = listOf(Choice("RUNNING", "Laufen"), Choice("ROWING", "Rudergerät"), Choice("WALKING", "Gehen/Wandern"))
        fun find(query: String) = choices(catalogue.search(query, "de"), movements, query, "de").map { it.key }
        assertTrue("WALKING" in find("gehen"))
        assertTrue("athlete:bench-press" in find("bankdrücken"))
        assertTrue("RUNNING" in find("lauf"))
        assertFalse("ROWING" in find("lauf"))
        val all = find("")
        assertTrue(all.containsAll(listOf("RUNNING", "ROWING", "athlete:bench-press")))
        assertTrue("ROWING" in find("ruder"))
    }

    @Test
    fun searchMatchesWordsAcrossBothLanguagesAndIncludesArchivedHistory() {
        val exercise = sauna.copy(names = mapOf("de" to "Sauna im Garten", "en" to "Outdoor sauna"), archived = true)
        val choice = Choice(exercise.ref, exercise.name("de"), exercise)
        assertTrue(choice.matches(listOf("GART", "out")))
        assertTrue(choice.matches(listOf("local:sauna")))
        assertFalse(choice.matches(listOf("garten", "bank")))
    }

    @Test
    fun exerciseOrdersUseNumericScoresAndLocalizedGroupsWithMissingGroupsLast() {
        val list = listOf(Choice("b", "Bank"), Choice("a", "Arm"), Choice("c", "Curl"))
        val scores = mapOf("b" to 12L, "a" to 2L, "c" to 2L)
        val groups = mapOf("a" to "Rücken", "c" to "Arme")
        fun keys(order: ListOrder) = orderedChoices(list, "de", order, groups, scores).map { it.key }.joinToString("")
        assertEquals("abc", keys(ListOrder.AZ))
        assertEquals("cba", keys(ListOrder.ZA))
        assertEquals("bac", keys(ListOrder.NEWEST))
        assertEquals("acb", keys(ListOrder.OLDEST))
        assertEquals("bac", keys(ListOrder.FREQUENT))
        assertEquals("acb", keys(ListOrder.RARE))
        assertEquals("cab", keys(ListOrder.MUSCLE))
        assertEquals("cab", keys(ListOrder.CATEGORY))
    }
}
