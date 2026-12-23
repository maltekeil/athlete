package malteish.athlete.plan

import kotlin.test.assertEquals
import malteish.athlete.data.PENDING_SET
import malteish.athlete.data.TrainingSpan
import malteish.athlete.recording.Interval
import org.junit.Test

class SetTimesTest {
    private var next = 0
    private fun id() = "s${next++}"
    private var spans = listOf(TrainingSpan("first", "gym", PENDING_SET, 0))

    private fun apply(edit: SpanEdit) {
        val saved = edit.save.associateBy { it.id }
        val known = spans.map { it.id }.toSet()
        spans = spans.filter { it.id !in edit.remove }.map { saved[it.id] ?: it } + edit.save.filter { it.id !in known }
    }

    private fun confirm(entry: String, now: Long, movementEnds: List<Long> = emptyList()) =
        apply(SetTimes.confirm(spans, "gym", entry, SetTimes.boundary(0, spans, movementEnds), now, ::id))

    private fun times() = spans.filter { it.endMs != null && it.entryId != null }
        .groupBy { it.entryId!! }.mapValues { (_, s) -> s.sumOf { it.endMs!! - it.startMs } }

    private val waiting get() = spans.single { it.endMs == null }

    @Test
    fun aCircuitOfThreeSharesTheTimeInTheOrderOfItsSets() {
        confirm("a", 60); confirm("b", 100); confirm("c", 150)
        confirm("b", 210); confirm("a", 230); confirm("c", 300)
        assertEquals(mapOf("a" to 80L, "b" to 100L, "c" to 120L), times())
        assertEquals(300L, waiting.startMs)
    }

    @Test
    fun setsEnteredTogetherStillAddUpToTheTimeThatPassed() {
        confirm("a", 90); confirm("a", 91); confirm("b", 92)
        assertEquals(mapOf("a" to 91L, "b" to 1L), times())
        assertEquals(92L, times().values.sum())
    }

    @Test
    fun pausesBelongToNoExerciseAndEndTheTimeBeforeThem() {
        confirm("a", 50)
        // Pausing drops the waiting span: nobody knows whose the time since the last set was.
        spans = spans.filter { it.entryId != PENDING_SET } + TrainingSpan("pause", "gym", null, 70)
        confirm("b", 80)
        assertEquals(mapOf("a" to 50L), times())
        spans = spans.map { if (it.id == "pause") it.copy(endMs = 100) else it } + TrainingSpan("again", "gym", PENDING_SET, 100)
        confirm("b", 130)
        assertEquals(mapOf("a" to 50L, "b" to 30L), times())
        val total = TrainingTime.calculate(0, 150, spans, emptyList(), emptyList())
        assertEquals(80L, total.strength)
        assertEquals(30L, total.paused)
    }

    @Test
    fun aMovementBetweenTwoSetsIsABoundary() {
        confirm("a", 50)
        spans = spans.filter { it.entryId != PENDING_SET }
        confirm("b", 130, movementEnds = listOf(100))
        assertEquals(mapOf("a" to 50L, "b" to 30L), times())
        val move = listOf(Interval(60, 100))
        assertEquals(120L, TrainingTime.calculate(0, 130, spans, move, move).sections)
    }

    @Test
    fun aSetTakenBackReturnsItsTimeAndARestoredOneClaimsItAgain() {
        confirm("a", 50); confirm("b", 90)
        apply(SetTimes.withdraw(spans, "b", 90))
        assertEquals(mapOf("a" to 50L), times())
        assertEquals(50L, waiting.startMs)
        apply(SetTimes.restore(spans, "b", 90, ::id))
        assertEquals(mapOf("a" to 50L, "b" to 40L), times())
        // Taking back an older set leaves the timeline alone.
        apply(SetTimes.withdraw(spans, "a", 50))
        assertEquals(mapOf("a" to 50L, "b" to 40L), times())
    }

    @Test
    fun aSetTakenBackAfterAPauseLosesItsTimeWithoutReachingAcrossThePause() {
        confirm("a", 50); confirm("b", 90)
        spans = spans.filter { it.entryId != PENDING_SET } + TrainingSpan("pause", "gym", null, 100)
        apply(SetTimes.withdraw(spans, "b", 90))
        assertEquals(mapOf("a" to 50L), times())
        spans = spans.map { if (it.id == "pause") it.copy(endMs = 130) else it } + TrainingSpan("again", "gym", PENDING_SET, 130)
        // The same after continuing: the waiting time still starts at the end of the pause.
        apply(SetTimes.withdraw(spans, "a", 50))
        assertEquals(emptyMap(), times())
        assertEquals(130L, waiting.startMs)
        confirm("c", 150)
        assertEquals(mapOf("c" to 20L), times())
    }

    @Test
    fun waitingTimeCountsForNothingAndPulseCarriesOn() {
        spans = listOf(TrainingSpan("first", "gym", PENDING_SET, 0, pulse = true))
        assertEquals(0L, TrainingTime.calculate(0, 40, spans, emptyList(), emptyList()).sections)
        confirm("a", 50)
        assertEquals(true, waiting.pulse)
        assertEquals(true, spans.first { it.entryId == "a" }.pulse)
    }

    @Test
    fun aTrainingStartedByAnOlderVersionKeepsItsNamedSpan() {
        spans = listOf(TrainingSpan("old", "gym", "a", 10))
        confirm("b", 60)
        assertEquals(mapOf("a" to 50L), times())
        confirm("b", 80)
        assertEquals(mapOf("a" to 50L, "b" to 20L), times())
    }
}
