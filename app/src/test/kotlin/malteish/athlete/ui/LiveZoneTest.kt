package malteish.athlete.ui

import java.time.LocalDate
import malteish.athlete.recording.LiveState
import malteish.athlete.recording.Sport
import malteish.athlete.sensor.SensorConnection
import malteish.athlete.sensor.SensorStatus
import malteish.athlete.sensor.SensorStream
import malteish.athlete.training.HrZones
import malteish.athlete.training.ZoneAnchor
import malteish.athlete.training.ZoneResult
import malteish.athlete.training.ZoneSet
import malteish.athlete.training.Zones
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class LiveZoneTest {
    private val zones = Zones(listOf(120.0, 140.0, 160.0, 180.0), upperInclusive = false)

    @Test
    fun zoneTwoUsesTheSameLimitsForTheDisplayAndTheDifference() {
        fun reading(bpm: Int) = liveZoneReading(zones, DEFAULT_TARGET_ZONE, bpm)
        assertEquals(LiveZoneReading(0, -1), reading(119))
        assertEquals(LiveZoneReading(1, 0), reading(120))
        assertEquals(LiveZoneReading(1, 0), reading(139))
        assertEquals(LiveZoneReading(2, 1), reading(140))
        assertEquals(LiveZoneReading(4, 41), reading(180))
    }

    @Test
    fun upperLimitsFractionsAndOpenEndsUseWholeBeats() {
        val upper = Zones(listOf(120.0, 139.99), upperInclusive = true)
        assertEquals(LiveZoneReading(0, -1), liveZoneReading(upper, 1, 120))
        assertEquals(LiveZoneReading(1, 0), liveZoneReading(upper, 1, 121))
        assertEquals(LiveZoneReading(2, 1), liveZoneReading(upper, 1, 140))
        assertEquals(LiveZoneReading(0, 0), liveZoneReading(upper, 0, 90))
        val two = Zones(listOf(125.0), upperInclusive = true)
        assertEquals(LiveZoneReading(1, 0), liveZoneReading(two, 1, 190))
        assertEquals(LiveZoneReading(0, -1), liveZoneReading(two, 1, 125))
        assertNull(liveZoneReading(two, 4, 160))
    }

    @Test
    fun noTargetForAnEmptyWholeBpmRange() {
        val narrow = Zones(listOf(120.1, 120.5), upperInclusive = false)
        assertFalse(narrow.canTarget(1))
        assertNull(liveZoneReading(narrow, 1, 121))
    }

    @Test
    fun aLostOrStaleSignalCannotHoldTheLastZone() {
        val live = LiveState(heartRate = 135, heartRateUtcMs = 10_000L, averageBpm = 130, peakBpm = 150)
        val sensor = SensorStatus(connection = SensorConnection.STREAMING, streams = setOf(SensorStream.HR))
        fun reading(at: Long, status: SensorStatus = sensor) = liveZoneReading(zones, 1, liveHeartRate(live, status) { at })
        assertEquals(LiveZoneReading(1, 0), reading(14_999L))
        assertNull(reading(15_000L))
        assertNull(reading(10_100L, sensor.copy(contact = false)))
        assertNull(reading(10_100L, sensor.copy(connection = SensorConnection.RECONNECTING)))
        assertNull(liveZoneReading(zones, 1, 0))
    }

    @Test
    fun theSessionDayAndSportDetermineTheSetEvenAfterTravel() {
        val live = LiveState(sport = Sport.OTHER, localDate = "2026-12-21")
        val day = LocalDate.of(2026, 12, 21)
        val set = ZoneSet("a", Sport.OTHER, day, ZoneAnchor.THRESHOLDS, 120, 140, source = "test")
        val otherSets = listOf(set.copy(id = "b", sport = Sport.RUNNING), set.copy(id = "c", validFrom = day.plusDays(1)))
        assertEquals(day, liveStartDate(live))
        assertNull(HrZones.validOn(otherSets, live.sport, liveStartDate(live)))
        assertEquals(set, HrZones.validOn(otherSets + set, live.sport, liveStartDate(live)))
    }

    @Test
    fun aDifferentTargetDoesNotRelabelFrielZones() {
        val set = ZoneSet("a", Sport.RUNNING, LocalDate.of(2026, 12, 21), ZoneAnchor.FRIEL_LTHR, threshold2Bpm = 150, source = "test")
        val friel = (HrZones.zones(set) as ZoneResult.Ok).zones
        val reading = requireNotNull(liveZoneReading(friel, 5, 160))
        assertEquals("5c", friel.label(reading.current))
        assertEquals(1, reading.offsetBpm)
    }
}
