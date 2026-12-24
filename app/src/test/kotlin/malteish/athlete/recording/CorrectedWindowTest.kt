package malteish.athlete.recording

import kotlin.test.assertEquals
import malteish.athlete.data.HrSampleEntity
import malteish.athlete.data.SessionCorrectionEntity
import malteish.athlete.data.SessionEntity
import malteish.athlete.data.SessionEventEntity
import malteish.athlete.data.StoredCorrection
import org.junit.Test

class CorrectedWindowTest {
    private val hour = 3_600_000L
    private val original = SessionEntity(
        "running", "RUNNING", false, "FINISHED", 0, 12 * hour, "UTC", "1970-01-01", 8, 12 * hour, null, null,
    )

    private fun event(seq: Long, at: Long, type: EventType, detail: String? = null) =
        SessionEventEntity(original.id, seq, type.name, at, at * 1_000_000, detail)

    private val events = listOf(
        event(1, 0, EventType.START),
        event(3, hour, EventType.PAUSE),
        event(4, hour + hour / 2, EventType.RESUME),
        event(5, hour * 2, EventType.MACHINE_SAMPLE, MachineSample(MachineSource.TREADMILL, 2.0, 1000.0).encode()),
        event(7, hour * 11, EventType.MACHINE_SAMPLE, MachineSample(MachineSource.TREADMILL, 2.0, 2000.0).encode()),
        event(8, hour * 12, EventType.STOP),
    )

    private val pulse = listOf(
        HrSampleEntity(original.id, 2, 1_000, 0, 130, null, true),
        HrSampleEntity(original.id, 6, 3 * hour, 0, 180, null, true),
    )

    private fun summary(end: Long) = SessionSummaries.summaryOf(
        original.copy(endUtcMs = end), events, pulse, emptyList(), emptyList(), 13 * hour,
    )

    @Test fun forgottenEndTrimsPulseMachineAndElapsedWithoutLosingPauses() {
        val trimmed = summary(2 * hour)
        assertEquals(2 * hour, trimmed.elapsedMs)
        assertEquals(hour + hour / 2, trimmed.activeMs)
        assertEquals(130, trimmed.maxHr)
        assertEquals(1000.0, trimmed.distanceM)
        assertEquals(hour, summary(hour + 1).activeMs)
        val restored = summary(12 * hour)
        assertEquals(180, restored.maxHr)
        assertEquals(2000.0, restored.distanceM)
        assertEquals(12 * hour - hour / 2, restored.activeMs)
    }

    @Test fun extendedManualSessionUsesItsNewDurationAndPreservesEnteredDistance() {
        val distance = SessionCorrectionEntity("c", original.id, CorrectionField.DISTANCE_M.name, "13500", 0, null)
        val manual = original.copy(manual = true, endUtcMs = 13 * hour)
        val result = SessionSummaries.summaryOf(
            manual, listOf(events.first(), events.last()), emptyList(), emptyList(), listOf(StoredCorrection(distance, 1)), 14 * hour,
        )
        assertEquals(13 * hour, result.elapsedMs)
        assertEquals(13 * hour, result.activeMs)
        assertEquals(13500.0, result.distanceM)
    }
}
