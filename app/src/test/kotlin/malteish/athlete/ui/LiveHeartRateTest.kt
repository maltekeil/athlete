package malteish.athlete.ui

import malteish.athlete.recording.ActivePulse
import malteish.athlete.recording.HrPoint
import malteish.athlete.recording.Interval
import malteish.athlete.recording.LiveState
import malteish.athlete.sensor.SensorConnection
import malteish.athlete.sensor.SensorStatus
import malteish.athlete.sensor.SensorStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveHeartRateTest {
    @Test
    fun activePulseExcludesPausesAndInvalidReadingsAndContinuesAfterRestore() {
        val totals = ActivePulse()
        val first = listOf(Interval(1000L, 3000L))
        totals.add(HrPoint(1500L, 190, valid = false), first)
        totals.add(HrPoint(3000L, 185), first)
        assertNull(totals.average)
        assertNull(totals.peak)
        totals.add(HrPoint(1000L, 120), first)
        val resumed = first + Interval(5000L, Long.MAX_VALUE)
        totals.add(HrPoint(4000L, 180), resumed)
        totals.add(HrPoint(5100L, 141), resumed)
        assertEquals(131, totals.average)
        assertEquals(141, totals.peak)
    }

    private val streaming = SensorStatus(connection = SensorConnection.STREAMING, streams = setOf(SensorStream.HR))
    private val sample = LiveState(heartRate = 138, heartRateUtcMs = 10_000)

    @Test
    fun aFreshPulseWithoutContactReportingCanBeDisplayed() {
        assertEquals(138, liveHeartRate(sample, streaming) { 10_100 })
    }

    @Test
    fun readingsBetweenScreenTicksStayVisibleUntilReplacedOrStale() {
        var clock = 10_000L
        var live = sample
        fun displayed() = liveHeartRate(live, streaming) { clock }
        for (bpm in listOf(65, 64, 64, 65)) {
            clock += 700 // Notification after the last whole-second UI tick.
            live = live.copy(heartRate = bpm, heartRateUtcMs = clock)
            assertEquals(bpm, displayed())
            clock += 300
            assertEquals(bpm, displayed())
        }
        clock += 4_699
        assertEquals(65, displayed())
        clock++
        assertNull(displayed())
    }

    @Test
    fun staleUnavailableAndContactLossReadingsAreHidden() {
        assertNull(liveHeartRate(sample, streaming) { 15_000 })
        assertNull(liveHeartRate(sample, streaming.copy(connection = SensorConnection.RECONNECTING)) { 10_100 })
        assertNull(liveHeartRate(sample, streaming.copy(contact = false)) { 10_100 })
        assertNull(liveHeartRate(sample.copy(contact = false), streaming) { 10_100 })
        assertNull(liveHeartRate(sample.copy(heartRate = 0), streaming) { 10_100 })
    }
}
