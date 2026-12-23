package malteish.athlete.ui.strength

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.EffectiveEntry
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
    fun onlyTheFirstExerciseIsOpenInANewTraining() {
        val entries = listOf("pull", "dip").map { EffectiveEntry(WorkoutEntry(it, it), it, false, emptyList()) }
        assertEquals(listOf("pull"), initiallyOpen(entries))
        assertEquals(emptyList(), initiallyOpen(emptyList()))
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
