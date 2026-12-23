package malteish.athlete.ui.strength

import kotlin.test.assertEquals
import malteish.athlete.strength.EffectiveEntry
import malteish.athlete.strength.WorkoutEntry
import org.junit.Test

class WorkoutScreenTest {
    private val entries = listOf("pull", "dip", "muscle").map { id ->
        EffectiveEntry(WorkoutEntry(id, id), id, false, emptyList())
    }

    @Test
    fun enoughRoomForTheNextButtonWhenAPendingRowDisappearsAtTheEnd() {
        assertEquals(0, extraScrollSpace(120, contentEnd = 920, viewportEnd = 800))
        assertEquals(48, extraScrollSpace(120, contentEnd = 872, viewportEnd = 800))
        assertEquals(160, extraScrollSpace(120, contentEnd = 760, viewportEnd = 800))
        assertEquals(0, extraScrollSpace(-20, contentEnd = 760, viewportEnd = 800))
    }

    @Test
    fun previewDoesNotReplaceTheRunningPairOrReverseItsButtons() {
        val active = listOf("dip", "pull")
        val pair = listOf(entries[1], entries[0])
        assertEquals(pair, openExercises(entries, null, active))
        assertEquals(listOf(entries[2]), openExercises(entries, "muscle", active))
        assertEquals(pair, openExercises(entries, "pull", active))
        assertEquals(pair, openExercises(entries, "dip", active))
        assertEquals(listOf("pull", "dip", "muscle"), entries.map { it.entry.id })
    }

    @Test
    fun viewingAnotherExerciseDoesNotRequireSwitchingTheTimer() {
        val active = listOf("dip")
        assertEquals(listOf(entries[0]), openExercises(entries, "pull", active))
        assertEquals(listOf(entries[1]), openExercises(entries, null, active))
        assertEquals(listOf(entries[1]), openExercises(entries, "removed", active))
        assertEquals(listOf(entries[2]), openExercises(entries, "muscle", emptyList()))
        assertEquals(emptyList(), openExercises(emptyList(), "dip", emptyList()))
    }
}
