package malteish.athlete.recording

import kotlin.test.assertEquals
import malteish.athlete.data.SessionCorrectionEntity
import malteish.athlete.data.SessionEntity
import malteish.athlete.data.SessionEventEntity
import malteish.athlete.data.StoredCorrection
import org.junit.Test

class MachineSummaryTest {
    private val session = SessionEntity(
        "indoor", "RUNNING", false, "FINISHED", 0, 12_000, "UTC", "1970-01-01", 6, 12_000, null, null,
    )

    private fun event(seq: Long, at: Long, type: EventType, detail: String? = null) =
        SessionEventEntity(session.id, seq, type.name, at, at * 1_000_000, detail)

    private val events = listOf(
        event(1, 0, EventType.START),
        event(2, 4_000, EventType.MACHINE_SAMPLE, MachineSample(MachineSource.TREADMILL, 2.0, 8.0).encode()),
        event(3, 5_000, EventType.PAUSE, "training"),
        event(4, 7_000, EventType.RESUME, "training"),
        event(5, 11_000, EventType.MACHINE_SAMPLE, MachineSample(MachineSource.TREADMILL, 2.0, 16.0).encode()),
        event(6, 12_000, EventType.STOP),
    )

    private fun correction(field: CorrectionField, value: String, seq: Long, revoked: Boolean = false) =
        StoredCorrection(SessionCorrectionEntity("c$seq", session.id, field.name, value, 13_000, if (revoked) 14_000 else null), seq)

    private fun summary(rows: List<SessionEventEntity>, vararg corrections: StoredCorrection) =
        SessionSummaries.summaryOf(session, rows, emptyList(), emptyList(), corrections.toList(), 15_000)

    @Test fun machineTotalsDoNotAddIntervalsOrGetCountedTwice() {
        val result = summary(events)
        assertEquals(10_000L, result.activeMs)
        assertEquals(16.0, result.distanceM)
        assertEquals(4, events.mapNotNull { it.toTimed() }.size)
    }

    @Test fun correctedDistanceWinsThenMachineThenSpeedTimesActiveTime() {
        val speed = correction(CorrectionField.SPEED_KMH, "10.8", 1)
        assertEquals(30.0, summary(events.filter { it.type != EventType.MACHINE_SAMPLE.name }, speed).distanceM)
        assertEquals(16.0, summary(events, speed).distanceM)
        assertEquals(20.0, summary(events, speed, correction(CorrectionField.DISTANCE_M, "20", 2)).distanceM)
        assertEquals(16.0, summary(events, speed, correction(CorrectionField.DISTANCE_M, "20", 2, revoked = true)).distanceM)
    }
}
