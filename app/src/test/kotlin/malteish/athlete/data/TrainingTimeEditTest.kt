package malteish.athlete.data

import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import org.junit.Test

class TrainingTimeEditTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val hour = 3_600_000L
    private val start = Instant.parse("2025-12-01T22:00:00Z").toEpochMilli()
    private val old = TimeWindow(start, start + 12 * hour + 789)
    private val now = start + 48 * hour
    private val edit = TimeEdit("training", true, old, zone, false)

    @Test fun twelveHoursToTwoAcrossMidnightAndBackWithoutRounding() {
        val duration = timeFromInput(start, zone, "2", "00", null)!!
        assertEquals(duration, timeFromInput(start, zone, "01", "00", "2025-12-02"))
        assertEquals(start + 2 * hour, duration)
        val changed = old.select(duration)
        val restored = TimeWindow.read(start, duration, changed.encode())
        assertEquals(changed, restored)
        assertEquals(old, restored.select(restored.original))
        assertNull(old.encode())
        assertFailsWith<IllegalArgumentException> { TimeWindow.read(start + 1, duration, changed.encode()) }
    }

    @Test fun parentAndMovementHaveIndependentUndo() {
        val movement = old.copy(start = start + hour)
        val earlier = movement.select(start + 4 * hour)
        val limited = earlier.under(start + 2 * hour)
        val loaded = TimeWindow.read(movement.start, limited.end, limited.encode())
        assertEquals(start + 2 * hour, loaded.end)
        assertEquals(earlier, loaded.under(null))
        assertEquals(movement, loaded.under(null).select(loaded.original))
        assertEquals(movement, movement.under(start + 3 * hour).under(null))
    }

    @Test fun lateMovementsBlockTheCutButSetsAndPulseOnlyStreamsSurvive() {
        val later = old.copy(start = start + 4 * hour)
        val part = PartTime("movement", later, pulseOnly = false)
        val workout = edit.copy(lastSet = start + 5 * hour, parts = listOf(part))
        assertEquals(TimeProblem.LATER_MOVEMENT, workout.problem(start + 4 * hour, now))
        assertNull(workout.problem(start + 4 * hour + 1, now))
        assertNull(workout.copy(parts = listOf(part.copy(pulseOnly = true))).problem(start + 2 * hour, now))
        assertEquals(later.start, later.under(start + 2 * hour).end)
        assertEquals(later, later.under(start + 2 * hour).under(null))
    }

    @Test fun manualMayExtendButNotIntoFutureAndPartStaysWithinTraining() {
        assertEquals(TimeProblem.EMPTY, edit.problem(start, now))
        assertEquals(TimeProblem.RECORDED, edit.problem(start + 13 * hour, now))
        val manual = edit.copy(manual = true)
        assertNull(manual.problem(start + 13 * hour, now))
        assertEquals(TimeProblem.TOO_LONG, manual.problem(start + 25 * hour, now))
        assertEquals(TimeProblem.FUTURE, manual.problem(start + 13 * hour, start + 12 * hour))
        val part = edit.copy(strength = false, owner = "parent", parentEnd = start + 2 * hour)
        assertEquals(TimeProblem.AFTER_PARENT, part.problem(start + 3 * hour, now))
    }

    @Test fun skipAndRepeatedHourRequireUnambiguousDuration() {
        assertNull(timeFromInput(start, zone, "2", "30", "2025-03-30"))
        assertNull(timeFromInput(start, zone, "2", "30", "2025-10-26"))
        assertNull(timeFromInput(start, zone, "2", "60", null))
        assertNull(timeFromInput(start, zone, "99", "00", "2025-12-01"))
        val before = Instant.parse("2025-03-30T00:30:00Z").toEpochMilli()
        assertEquals(timeFromInput(before, zone, "1", "00", null), timeFromInput(before, zone, "3", "30", "2025-03-30"))
    }
}
