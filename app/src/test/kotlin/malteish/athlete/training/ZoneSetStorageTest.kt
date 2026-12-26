package malteish.athlete.training

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import malteish.athlete.recording.Sport

class ZoneSetStorageTest {
    @Test
    fun ownBoundariesSurviveStorage() {
        val manual = ZoneSet("z", Sport.RUNNING, LocalDate.of(2027, 1, 1), ZoneAnchor.MANUAL, boundsBpm = listOf(120, 140, 155, 170), source = "test")
        val percent = manual.copy(anchor = ZoneAnchor.PERCENT_MAX, maxBpm = 190, maxSource = MaxSource.ENTERED, boundsBpm = emptyList(), percents = listOf(72.5, 85.0))
        for (set in listOf(manual, percent)) assertEquals(set, set.toEntity("z", 1).toZoneSet())
    }
}
