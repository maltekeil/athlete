package malteish.athlete.health

import java.time.LocalDate
import kotlin.test.*

class TargetsTest {
    private val d = LocalDate.of(2026, 12, 1)
    private fun time(n: Long) = d.plusDays(n).toString()

    @Test fun changesStopAndLapseOnTheChosenLocalDate() {
        val plan = Targets().with(MetricTarget(time(0), 81.0))
            .with(MetricTarget(time(10), 80.0, time(18))).with(MetricTarget(time(4), null))
        assertEquals(plan, Targets.decode(plan.encode()))
        assertNull(plan.on(d.minusDays(1)))
        assertEquals(81.0, plan.on(d.plusDays(3))?.value)
        assertNull(plan.on(d.plusDays(4)))
        assertEquals(80.0, plan.on(d.plusDays(18))?.value)
        assertNull(plan.on(d.plusDays(19)))
        assertEquals(79.0, plan.with(MetricTarget(time(10), 79.0)).on(d.plusDays(12))?.value)
        assertFails { MetricTarget(time(10), 82.0, time(9)) }
        assertFails { MetricTarget(time(10), Double.NaN) }
    }

    @Test fun goalsCannotCrossUnitsOrAreas() {
        val key = Targets.key(Area.CUSTOM, "Waist", "mm")
        assertNotEquals(key, Targets.key(Area.CUSTOM, "Waist", "cm"))
        assertNotEquals(key, Targets.key(Area.NUTRITION, "Waist", "mm"))
        assertNotEquals(key, Targets.key(Area.CUSTOM, "Waist2", "mm"))
        assertFalse(key.contains("Waist"))
    }
}
