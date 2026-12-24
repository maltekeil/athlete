package malteish.athlete.recording

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import malteish.athlete.data.SessionEntity
import malteish.athlete.data.SessionEventEntity
import malteish.athlete.hrv.HrvResult
import malteish.athlete.hrv.RawStatus
import malteish.athlete.hrv.RrInput
import malteish.athlete.hrv.RrNotification
import malteish.athlete.hrv.analyseHrv
import org.junit.Test

class SignalTableTest {
    private fun details(
        end: Long,
        hr: List<HrPoint> = emptyList(),
        active: List<Interval> = listOf(Interval(0, end)),
        events: List<SessionEventEntity> = emptyList(),
        hrv: HrvResult? = null,
        fixes: List<Fix> = emptyList(),
    ) = SessionDetails(
        SessionEntity("s", "RUNNING", true, "FINISHED", 0, end, "UTC", "1970-01-01", 100, end, null, null),
        events, active, active.totalMs(), end, end, hr, hrStats(hr, active), hr.size, hrv?.correction?.raw?.size ?: 0,
        fixes.size, TrackBuilder.fromStored(Sport.RUNNING, fixes, active).summary(), emptyList(), 0, hrv,
    )

    private fun SignalTable.csv(vararg selected: Int): List<String> =
        buildString { write(this, selected.toSet()) }.lines().filter { it.isNotEmpty() && !it.startsWith('#') }

    @Test fun pulseRespectsTheEditedEndAndGapsComeFromTheRecordBeforeSelection() {
        val d = details(
            end = 30000,
            hr = listOf(
                HrPoint(0, 100), HrPoint(5000, 101), HrPoint(7000, 0), HrPoint(9000, 90, false, false),
                HrPoint(11000, 104), HrPoint(15000, 110), HrPoint(27000, 111), HrPoint(31000, 190),
            ),
            active = listOf(Interval(0, 12000), Interval(25000, 30000)),
            events = listOf(
                SessionEventEntity("s", 1, "PAUSE", 12000, 0, null),
                SessionEventEntity("s", 2, "SENSOR_LOST", 31000, 0, null),
            ),
        )
        val raw = SignalTable.build(d, SignalSeries.HR, filtered = false, gapsOnly = false)
        val used = SignalTable.build(d, SignalSeries.HR, filtered = true, gapsOnly = false)
        assertEquals(7, raw.rows.count { it is SignalRow.Pulse })
        assertEquals(listOf(100, 101, 104, 111), used.rows.filterIsInstance<SignalRow.Pulse>().map { it.point.bpm })
        assertTrue(raw.csv().any { it.contains("NO_CONTACT,,90,false") })
        val gaps = SignalTable.build(d, SignalSeries.HR, filtered = true, gapsOnly = true)
        assertEquals(listOf("SPACING", "PAUSE"), gaps.rows.map { it.status })
        assertEquals(11000L, (gaps.rows.first() as SignalRow.Gap).untilMs)
        assertEquals(listOf("1970-01-01T00:00:12Z,PAUSE,,,"), gaps.csv(1).drop(1))
        assertEquals(3, used.csv(0, used.rows.lastIndex).size)
        assertFalse(used.csv(0, used.rows.lastIndex).any { it.contains("SPACING") })
    }

    @Test fun rawAndCorrectedBeatsKeepTheirOwnCountsAndStatuses() {
        val packets = (1L..80L).filterNot { it == 40L }.map {
            RrNotification(it * 1000, intArrayOf(if (it == 41L) 2048 else 1024))
        }
        val hrv = analyseHrv(RrInput(packets))
        val d = details(81000, hrv = hrv)
        val raw = SignalTable.build(d, SignalSeries.RR, filtered = false, gapsOnly = false)
        val corrected = SignalTable.build(d, SignalSeries.RR, filtered = true, gapsOnly = false)
        assertEquals(79, raw.rows.size)
        assertEquals(80, corrected.rows.size)
        assertEquals(2, corrected.rows.count { it.status == RawStatus.MISSED_SPLIT.name })
        assertTrue(raw.csv().any { it.contains("MISSED_SPLIT,,2000,2048,") })
        assertTrue(corrected.csv().any { it.contains("MISSED_SPLIT,,1000,,") })
        val windows = SignalTable.build(d, SignalSeries.HRV, filtered = true, gapsOnly = false)
        assertEquals(hrv.windows.size, windows.rows.size)
        assertTrue(windows.csv().first().contains("rmssd [ms]"))
        assertTrue(windows.rows.all { (it as SignalRow.Window).window.rmssdMs == 0.0 })
    }

    @Test fun explicitLossWithNoValuesStaysSelectableAndDoesNotMakeUpADuration() {
        val d = details(10000, events = listOf(SessionEventEntity("s", 1, "SENSOR_LOST", 3000, 0, null)))
        val gap = SignalTable.build(d, SignalSeries.RR, false, true).rows.single() as SignalRow.Gap
        assertNull(gap.untilMs)
        assertEquals(SignalBreak.SENSOR_LOST, gap.reason)
        assertTrue(SignalTable.build(d, SignalSeries.GPS, false, true).rows.isEmpty())
    }

    @Test fun gpsIdentifiesRejectedFixesAndTimeGapsResetRollingPace() {
        fun fix(t: Long, accuracy: Float = 5f) = Fix(t, 51.0, 9.0, accuracy, 4f, null, t, 89.2)
        val fixes = listOf(fix(1000), fix(1500, 75f), fix(2000), fix(8000), fix(11000))
        val d = details(10000, fixes = fixes)
        val raw = SignalTable.build(d, SignalSeries.GPS, false, false, fixes)
        val filtered = SignalTable.build(d, SignalSeries.GPS, true, false)
        assertEquals(4, raw.rows.count { it is SignalRow.Position })
        assertEquals(1, raw.rows.count { it.status == "REJECTED" })
        val kept = filtered.rows.filterIsInstance<SignalRow.Position>()
        assertEquals(listOf(null, 250.0, null), kept.map { it.pace })
        assertEquals(1, filtered.rows.count { it.gap })
        assertTrue(filtered.csv().any { it.endsWith(",250,,89.2") })
        assertFalse(raw.csv().any { it.contains("00:00:11") })
    }
}
