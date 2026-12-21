package malteish.athlete.health

import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.*

class HealthTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val monday = LocalDate.of(2026, 12, 14)
    private fun day(n: Int) = monday.plusDays(n.toLong())
    private fun reading(n: Int, kg: Double, id: String = "$n", origin: String = Origins.SCALE) =
        Reading(Area.WEIGHT, origin, id, day(n), zone, kg)
    private val rule = Source(Area.WEIGHT, BEGINNING, Origins.SCALE, zone)
    private val week = listOf(reading(0, 80.0), reading(0, 81.0, "evening"),
        reading(2, 79.5), reading(3, 80.0), reading(6, 79.2))

    @Test fun exactExampleIncludesGapsAndMissingWeighIn() {
        val points = trend(week, Period(monday, day(9)), day(9))
        assertEquals(80.5, points[0].daily)
        assertNull(points[1].daily)
        assertNull(points[2].rolling)
        assertEquals(80.0, points[3].rolling)
        assertEquals(79.8, points[6].rolling!!, 1e-10)
        assertEquals(4, points[6].coverage)
        assertNull(points[7].daily)
        assertEquals(79.5666666667, points[7].rolling!!, 1e-9)
        assertEquals(3, points[7].coverage)
        assertNull(points[9].rolling)
        assertEquals(2, points[9].coverage)
    }

    @Test fun correctionsAndOriginsAreResolvedBeforeAveraging() {
        val next = rule.copy(since = day(5), origin = Origins.SCALE_OSS)
        val rows = week + reading(0, 82.0).copy(revision = 1) + reading(0, 82.0).copy(revision = 1) +
            reading(0, 61.0, "other", Origins.SCALE_OSS) + reading(5, 65.0) + reading(6, 79.5, origin = Origins.SCALE_OSS)
        val selected = leadingReadings(rows, listOf(next, rule))
        val points = trend(selected, Period.ending(day(6), 7), day(6))
        assertEquals(81.5, points[0].daily)
        assertNull(points[5].daily)
        assertEquals(79.5, points[6].daily)
        assertEquals(4, points[6].coverage)
        assertEquals(5, selected.size)
        assertTrue(leadingReadings(week, listOf(rule.copy(origin = Origins.OFF))).isEmpty())
    }

    @Test fun earlierWindowLoadsThirteenDaysAndComparisonRequiresBothWeeks() {
        val second = (7..13).map { reading(it, 80.0) }
        val visible = Period.ending(day(13), 1)
        assertEquals(monday, visible.withHistory().first)
        val point = trend(week + second, visible, day(13)).single()
        assertEquals(0.2, point.difference!!, 1e-9)
        assertNull(trend(second, visible, day(13)).single().difference)
        assertNull(trend(second, visible, day(12)).single().rolling)
        assertEquals(Period(day(7), day(13)), Period.calendarWeek(day(10)))
    }

    @Test fun aZeroIsAnObservationButNotAFiller() {
        val daily = listOf(0, 2, 4).map {
            Reading(Area.NUTRITION, Origins.CONNECTOR, "$it", day(it), zone, it.toDouble(), partial = (it == 2))
        }
        val points = trend(daily, Period(monday, day(6)), day(6))
        assertEquals(0.0, points[0].daily)
        assertNull(points[1].daily)
        assertTrue(points[2].partial)
        assertFalse(points[2].rollingPartial)
        assertFalse(points[6].partial)
        assertTrue(points[6].rollingPartial)
        assertEquals(2.0, points[6].rolling)
        assertEquals(3, points[6].coverage)
        assertEquals(300.0, displayValue(1255.2, "kJ", true), 1e-9)
        assertEquals("kcal/d", displayUnit("kJ/d", true))
    }

    @Test fun idsAreScopedToTheAreaAsWellAsOriginAndMetric() {
        val regular = week.first().copy(origin = Origins.OPEN_SCALE)
        val special = regular.copy(area = Area.CUSTOM)
        val fromFile = rule.copy(origin = Origins.OPEN_SCALE)
        assertEquals(listOf(regular, special), leadingReadings(listOf(regular, special, regular),
            listOf(fromFile, fromFile.copy(area = Area.CUSTOM))))
    }

    @Test fun aDifferentMetricCannotWeightTheSeries() {
        assertFailsWith<IllegalArgumentException> { trend(week + reading(0, 18.0).copy(area = Area.FAT),
            Period.ending(day(6), 7), day(6)) }
        assertNull(median(emptyList()))
        assertEquals(10.25, median(listOf(10.5, 10.0)))
        assertEquals(10.5, median(listOf(11.0, 10.5, 10.0)))
    }

    @Test fun daylightSavingDoesNotMoveDaysOrBiasAverages() {
        for ((stamp, hours) in listOf("2026-03-29" to 23L, "2026-10-25" to 25L)) {
            val date = LocalDate.parse(stamp)
            val bounds = Period(date, date)
            assertEquals(hours * 3600, bounds.endExclusive(zone).epochSecond - bounds.start(zone).epochSecond)
            val days = Period(date.minusDays(2), date.plusDays(2))
            val buckets = dayBuckets(Fetch(rule, days))
            assertEquals(listOf(2, 1, 2), buckets.map { it.period.length })
            assertEquals(days.dates, buckets.flatMap { it.period.dates })
            assertEquals(5, trend(days.dates.map { reading(0, 70.0).copy(date = it) }, days, days.last).last().coverage)
        }
    }

    @Test fun separateActiveRangesAndSourceCutover() {
        val last = day(60)
        val periods = fetches(listOf(rule, rule.copy(since = day(5), origin = Origins.SCALE_OSS)),
            setOf(Area.WEIGHT), Period(monday, day(6)), last, null)
        assertEquals(listOf(Period(day(-13), day(4)), Period(day(5), day(6)), Period(day(54), last)), periods.map { it.period })
        assertEquals(Origins.SCALE_OSS, periods.last().source.origin)
        assertEquals(Period(day(54), last), fetches(listOf(rule), setOf(Area.WEIGHT),
            Period(monday, day(6)), last, day(35)).single().period)
        assertTrue(fetches(listOf(rule), setOf(Area.NUTRITION), Period(monday, day(6)), last, null).isEmpty())
    }
}
