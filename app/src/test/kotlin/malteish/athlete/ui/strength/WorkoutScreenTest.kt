package malteish.athlete.ui.strength

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.EffectiveEntry
import malteish.athlete.strength.EffectiveSet
import malteish.athlete.strength.LoggedSet
import malteish.athlete.strength.SetFlags
import malteish.athlete.strength.SetValues
import malteish.athlete.strength.WorkoutEntry
import org.junit.Test

class WorkoutScreenTest {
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
    fun movementsAreFoundTogetherWithExercises() {
        val catalogue = Catalogue(emptyList())
        val movements = listOf(Choice("RUNNING", "Laufen"), Choice("ROWING", "Rudergerät"))
        fun find(query: String) = choices(catalogue.search(query, "de"), movements, query, "de").map { it.key }
        assertTrue("RUNNING" in find("lauf"))
        assertFalse("ROWING" in find("lauf"))
        val all = find("")
        assertTrue(all.containsAll(listOf("RUNNING", "ROWING", "athlete:bench-press")))
        assertTrue("ROWING" in find("ruder"))
    }
}
