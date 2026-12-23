package malteish.athlete.recording

import kotlin.test.assertFalse
import kotlin.test.assertTrue
import malteish.athlete.data.PENDING_SET
import malteish.athlete.data.TrainingSpan
import org.junit.Test

class StrengthPulseTest {
    private val pull = TrainingSpan("1", "workout", "pull", 1, pulse = true)
    private val dip = TrainingSpan("2", "workout", "dip", 2)
    private val pause = TrainingSpan("3", "workout", null, 3)
    private val on = StrengthPulseChoice("workout", true)
    private val off = StrengthPulseChoice("workout", false)

    @Test
    fun manualChoiceSurvivesEverySetAndTheTimeBetween() {
        for (spans in listOf(listOf(pull), listOf(pull, dip), listOf(dip), emptyList())) {
            assertTrue(wantsStrengthPulse("workout", spans, on))
            assertFalse(wantsStrengthPulse("workout", spans, off))
        }
    }

    @Test
    fun theStrapKeepsRecordingWhileTheNextSetIsAwaited() {
        assertTrue(wantsStrengthPulse("workout", listOf(TrainingSpan("4", "workout", PENDING_SET, 4, pulse = true)), null))
        assertFalse(wantsStrengthPulse("workout", listOf(TrainingSpan("4", "workout", PENDING_SET, 4)), null))
    }

    @Test
    fun fullPauseTemporarilySuspendsMeasuringWithoutChangingTheChoice() {
        assertFalse(wantsStrengthPulse("workout", listOf(pause), on))
        assertTrue(wantsStrengthPulse("workout", listOf(dip), on))
    }

    @Test
    fun anotherWorkoutStartsWithItsOwnDefaults() {
        assertFalse(wantsStrengthPulse("next", emptyList(), on))
        assertFalse(wantsStrengthPulse("workout", listOf(dip), null))
        assertTrue(wantsStrengthPulse("workout", listOf(dip, pull), null))
        assertTrue(wantsStrengthPulse("next", listOf(pull.copy(workoutId = "next")), off))
    }
}
