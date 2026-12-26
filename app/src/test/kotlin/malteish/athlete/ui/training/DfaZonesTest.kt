package malteish.athlete.ui.training

import java.time.LocalDate
import kotlin.test.assertEquals
import malteish.athlete.recording.Sport
import malteish.athlete.training.FiveZoneScheme
import malteish.athlete.training.HrZones
import malteish.athlete.training.MaxSource
import malteish.athlete.training.ZoneAnchor
import malteish.athlete.training.ZoneSet
import malteish.athlete.training.toEntity
import malteish.athlete.training.toZoneSet
import org.junit.Test

class DfaZonesTest {
    private val today = LocalDate.of(2027, 1, 10)

    @Test
    fun adoptedZonesApplyFromTodayAndKeepRestAndMaximum() {
        val before = ZoneSet(
            "a", Sport.RUNNING, today, ZoneAnchor.HEART_RATE_RESERVE, restBpm = 50, maxBpm = 190,
            maxSource = MaxSource.ENTERED, scheme = FiveZoneScheme.KARVONEN_HRR, source = "test",
        )
        val adopted = dfaZoneSet(before, HrZones.aroundThresholds(before, 140, 165), Sport.RUNNING, today, "DFA", null)
        val stored = adopted.toEntity("b", 1).toZoneSet()!!
        assertEquals(adopted.copy(id = "b"), stored)
        assertEquals(listOf(129, 141, 153, 166), stored.boundsBpm)
        assertEquals(listOf<Any?>(140, 165, 50, 190, MaxSource.ENTERED), listOf(stored.threshold1Bpm, stored.threshold2Bpm, stored.restBpm, stored.maxBpm, stored.maxSource))
        assertEquals(stored, HrZones.validOn(listOf(before, stored), Sport.RUNNING, today))
        assertEquals(before.copy(validFrom = today.minusDays(9)), HrZones.validOn(listOf(before.copy(validFrom = today.minusDays(9)), stored), Sport.RUNNING, today.minusDays(1)))
        // The same ramp gives the same zones again, also when only one threshold was found.
        assertEquals(stored.boundsBpm, HrZones.aroundThresholds(stored, 140, null).boundsBpm)
    }
}
