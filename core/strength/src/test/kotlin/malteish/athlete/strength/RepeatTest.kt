package malteish.athlete.strength

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import malteish.athlete.strength.Fixtures.workout1
import malteish.athlete.strength.Fixtures.workout2

class RepeatTest {
    private var nextId = 0
    private fun start(source: Workout) = Workout(
        "today", WorkoutState.ACTIVE, Fixtures.T0 + 500_000_000L, null, "Europe/Berlin", "2026-12-06",
        entries = source.entriesForRepeat { "new-${nextId++}" },
    )

    @Test
    fun repeatUsesTheChosenEntryEvenWhenANewerSessionHasTheSameExercise() {
        val newer = workout2.copy(corrections = emptyList())
        val current = start(workout1)
        val entries = current.effectiveEntries()
        val history = listOf(current, workout1, newer)
        assertTrue(entries.all { it.sets.isEmpty() && it.entry.note == null && it.entry.id != it.entry.sourceEntryId })
        assertEquals(listOf(1, 1, null, null), entries.map { it.entry.supersetGroup })
        val bench = entries.first().comparison(history, current)!!
        assertEquals(workout1.id, bench.workoutId)
        assertEquals(workout1.entries.first().note, bench.note)
        assertEquals(4, bench.sets.size)
        assertEquals(SetValues(20_000, 10), prefill(0, bench, null, emptyList()))
        assertEquals(SetValues(42_500, 8), prefill(1, bench, null, emptyList()))
        assertEquals(SetFlags(warmup = true), bench.suggestedFlags(0))
        assertEquals(SetFlags(drop = true), bench.suggestedFlags(3))
        assertEquals(SetFlags(), bench.suggestedFlags(4))
        assertEquals(7, entries[1].comparison(history, current)!!.sets[1].values.reps)
        val fallback = entries.first().comparison(listOf(newer), current)!!
        assertFalse(fallback.selected)
        assertEquals(newer.id, fallback.workoutId)
        assertNull(entries.first().comparison(listOf(current), current))
    }

    @Test
    fun anExerciseWithoutASetComesBackWithTheValuesOfTheLastTimeItWasDone() {
        val again = start(workout1)
        val skipped = again.copy(id = "skipped", state = WorkoutState.FINISHED, endUtcMs = again.startUtcMs + 1_000, entries = again.entries.mapIndexed { i, e ->
            if (i == 0) e.copy(note = "shoulder")
            else e.copy(sets = listOf(LoggedSet("done-$i", SetValues(50_000, 5), confirmedUtcMs = again.startUtcMs)))
        })
        val next = start(skipped).copy(id = "next", startUtcMs = skipped.startUtcMs + 2_000)
        assertEquals(workout1.entries.map { it.exerciseRef }, next.entries.map { it.exerciseRef })
        assertEquals(again.entries.map { it.supersetGroup }, next.entries.map { it.supersetGroup })
        val bench = next.effectiveEntries().first().comparison(listOf(next, skipped, workout1), next)!!
        assertEquals(workout1.id, bench.workoutId)
        assertEquals(SetValues(20_000, 10), prefill(0, bench, null, emptyList()))
        assertEquals(skipped.id, next.effectiveEntries()[1].comparison(listOf(next, skipped, workout1), next)!!.workoutId)
        // Removing it during the training is what takes it out of the next one.
        val removed = start(skipped.copy(entries = skipped.entries.drop(1)))
        assertEquals(workout1.entries.drop(1).map { it.exerciseRef }, removed.entries.map { it.exerciseRef })
        assertNull(removed.entries.first().supersetGroup)
    }

    @Test
    fun correctedExerciseAndSeparateBlocksSurviveSkippedExercisesAndFurtherEdits() {
        assertEquals("athlete:incline-dumbbell-press", start(workout2).entries.single().exerciseRef)
        val first = workout1.entries.first()
        val source = workout1.copy(entries = listOf(
            first, workout1.entries[1].copy(sets = emptyList()), workout2.entries.single(),
        ))
        val current = start(source)
        assertEquals(listOf(1, 1, null), current.entries.map { it.supersetGroup })
        val second = current.effectiveEntries().last()
        assertEquals(45_000L, second.comparison(listOf(source), current)!!.sets.first().values.loadMilli)
        val finished = current.copy(
            state = WorkoutState.FINISHED, endUtcMs = current.startUtcMs + 1_000,
            entries = listOf(current.entries.last().copy(sets = listOf(
                LoggedSet("today-set", SetValues(47_500, 5), confirmedUtcMs = current.startUtcMs),
            ))),
        )
        val next = start(finished).copy(id = "next", startUtcMs = finished.startUtcMs + 2_000)
        val comparison = next.effectiveEntries().single().comparison(listOf(source, finished), next)
        assertEquals(SetValues(47_500, 5), prefill(0, comparison, null, emptyList()))
    }
}
