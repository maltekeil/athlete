package malteish.athlete.health

import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.*
import kotlinx.coroutines.test.runTest
import malteish.athlete.plan.Evaluation
import malteish.athlete.plan.EvaluationOptions
import org.junit.Test

class HealthReportTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val first = LocalDate.of(2026, 12, 14)
    private val last = first.plusDays(7)
    private val options = EvaluationOptions(first, last)
    private val rules = listOf(
        Source(Area.WEIGHT, BEGINNING, Origins.SCALE, zone),
        Source(Area.NUTRITION, BEGINNING, Origins.WAISTLINE, zone),
        Source(Area.CUSTOM, BEGINNING, Origins.LOCAL, zone),
    ).map { it.entity() }
    private val readings = buildList {
        for ((i, value) in listOf(99.0, 98.0, 80.0, 81.0, 79.5, 80.0, 79.2).withIndex()) {
            val day = first.plusDays(listOf(-2L, -1, 0, 0, 2, 3, 6)[i])
            add(Reading(Area.WEIGHT, Origins.SCALE, "id$i", day, zone, value))
        }
        add(Reading(Area.WEIGHT, Origins.OPEN_SCALE, "same", first, zone, 55.0))
        add(Reading(Area.CUSTOM, Origins.LOCAL, "private", first, zone, 7.0, "private label", "cm"))
        add(Reading(Area.NUTRITION, Origins.WAISTLINE, "first", first, zone, 123.0, partial = true))
        add(Reading(Area.NUTRITION, Origins.WAISTLINE, "other", first, zone, 12.0, "private ingredient", "ml"))
        add(Reading(Area.NUTRITION, Origins.WAISTLINE, "burn", first, zone, 200.0, "burned-kilojoules", "kJ"))
    }.map { it.entity() }

    @Test fun noSectionOrTargetsWithoutSeparateOptIn() = runTest {
        val all = report(options.copy(body = true, nutrition = true, healthTargets = true), last, rules, readings) {
            Targets().with(MetricTarget(first.toString(), 77.0)).encode()
        }
        assertEquals(2, all.size)
        fun text(o: EvaluationOptions) = Evaluation.write(o, emptyList(), emptyList(), emptyList(), 50L, all)
        assertEquals(Evaluation.write(options, emptyList(), emptyList(), emptyList(), 50L), text(options))
        val body = text(options.copy(body = true))
        assertTrue("weight" in body && "kilojoules" !in body && "target" !in body && "private" !in body)
        val nutrition = text(options.copy(nutrition = true, healthTargets = true))
        assertTrue("weight" !in nutrition && "kilojoules" in nutrition && "partial" in nutrition && "77.0" in nutrition)
        assertFalse("private" in nutrition || "burned" in nutrition || "waistline" in nutrition)
        assertTrue(report(options, last, rules, readings) { fail() }.isEmpty())
    }

    @Test fun reportsPartialWeeklyTotalsEvenIfTheSelectedDayIsComplete() = runTest {
        val extra = (1..2).map { day ->
            Reading(Area.NUTRITION, Origins.WAISTLINE, "extra$day", first.plusDays(day.toLong()), zone, 323.0).entity()
        }
        val selected = options.copy(nutrition = true)
        val series = report(selected, last, rules, readings + extra) { fail() }
        val third = series.single().days[2]
        assertFalse(third.partial)
        assertTrue(third.rollingPartial)
        assertTrue("rollingPartial" in Evaluation.write(selected, emptyList(), emptyList(), emptyList(), 50L, series))
    }

    @Test fun periodBoundaryProtectsPreviousDaysButInternalChunkBoundariesDoNotBreakTrend() = runTest {
        val series = report(options.copy(body = true), last, rules, readings) { fail() }.single()
        assertEquals(80.5, series.days.first().value)
        assertNull(series.days.first().rolling)
        assertEquals(1, series.days.first().coverage)
        assertEquals(79.8, series.days[6].rolling!!, 1e-8)
        assertNull(series.days[7].value)
        assertEquals(3, series.days[7].coverage)
        val extra = readings.first().copy(day = first.minusDays(359).toString(), id = "extra")
        val extended = report(options.copy(from = first.minusDays(359), body = true), last, rules, readings + extra) { fail() }
        assertEquals(series.days.last(), extended.single().days.last())
    }
}
