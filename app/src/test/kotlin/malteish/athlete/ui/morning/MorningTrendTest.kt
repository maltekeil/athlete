package malteish.athlete.ui.morning

import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import malteish.athlete.data.MorningListRow
import malteish.athlete.hrv.BaselinePosition
import malteish.athlete.hrv.PeriodChange
import malteish.athlete.hrv.UsualRange
import org.junit.Test

/** Synthetic measurements only; no personal data. */
class MorningTrendTest {
    private val zone: ZoneId = ZoneId.of("Europe/Berlin")
    private val day0: LocalDate = LocalDate.of(2027, 3, 1)

    private fun row(
        day: Long,
        ln: Double?,
        protocol: Int = 1,
        hour: Int = 7,
        validity: String = if (ln != null) "VALID" else "TOO_MANY_ARTIFACTS",
        restingHrValid: Boolean = ln != null,
        bpm: Double = 50.0,
    ) =
        day0.plusDays(day).let { d ->
            MorningListRow(
                id = "m$day-$hour",
                protocolVersion = protocol,
                posture = "LYING",
                state = "COMPLETE",
                startUtcMs = d.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli(),
                timeZone = zone.id,
                localDate = d.toString(),
                validity = validity,
                restingHrValid = restingHrValid,
                restingHrBpm = bpm,
                rmssdMs = ln?.let { kotlin.math.exp(it) } ?: 80.0,
                lnRmssd = ln,
                artifactPercent = 1.0,
            )
        }

    @Test
    fun restingHrIsShownDespiteTooManyArtefactsButNotWhenTooShort() {
        val rows = listOf(
            row(0, 4.0),
            // Too many artefacts for RMSSD, but complete with a minute in one piece: resting HR counts.
            row(1, null, restingHrValid = true),
            // No uninterrupted minute: neither.
            row(2, null, validity = "TOO_SHORT", restingHrValid = false),
        )
        val hr = buildTrend(rows, TrendMetric.RESTING_HR, zone, day0.plusDays(2))
        assertEquals(listOf("m0-7", "m1-7"), hr.valueRows.map { it.id })
        assertEquals(1, hr.invalidDays.size)
        val ln = buildTrend(rows, TrendMetric.LN_RMSSD, zone, day0.plusDays(2))
        assertEquals(listOf("m0-7"), ln.valueRows.map { it.id })
        assertEquals(2, ln.invalidDays.size)
        val rmssd = buildTrend(rows, TrendMetric.RMSSD, zone, day0.plusDays(2))
        assertEquals(1, rmssd.values.size, "a stored RMSSD of an invalid measurement is not drawn")
    }

    @Test
    fun invalidDaysAreShadedOnlyWithoutAnyValidMeasurement() {
        val rows = listOf(row(0, 4.0), row(1, null), row(2, null), row(2, 4.1, hour = 8))
        val t = buildTrend(rows, TrendMetric.LN_RMSSD, zone, day0.plusDays(2))
        assertEquals(2, t.values.size)
        assertEquals(1, t.invalidDays.size)
        val start = day0.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        assertEquals(start, t.invalidDays[0].startX)
        assertEquals(start + 86_400_000L, t.invalidDays[0].endX)
    }

    @Test
    fun protocolChangesAreMarkedAtTheFirstMeasurementOfTheNewProtocol() {
        val rows = listOf(row(0, 4.0), row(1, 4.0), row(2, null, protocol = 2), row(3, 4.0, protocol = 2))
        val t = buildTrend(rows, TrendMetric.RESTING_HR, zone, day0.plusDays(3))
        assertEquals(listOf(rows[2].startUtcMs), t.protocolChanges)
        assertTrue(t.baseline.isEmpty(), "the baseline belongs to ln RMSSD only")
    }

    @Test
    fun baselineLinesForLnRmssd() {
        val rows = (0L..20L).map { row(it, 4.0) } + (30L..36L).map { row(it, 4.2) }
        val t = buildTrend(rows, TrendMetric.LN_RMSSD, zone, day0.plusDays(36))
        val last = t.baseline.last()
        assertEquals(day0.plusDays(36), last.date)
        assertEquals(BaselinePosition.ABOVE, last.position)
        assertEquals(noon(day0.plusDays(36), zone), t.recentMean.last().x)
        assertEquals(4.2, t.recentMean.last().y, 1e-12)
        assertTrue(t.lower.isNotEmpty() && t.upper.isNotEmpty())
        // Days 21–29 have no recent mean: the line breaks there.
        assertTrue(t.recentMean.any { it.gapBefore })
    }

    @Test
    fun usualRestingHrComesFromTheWeeksBeforeAndOneProtocol() {
        // 21 mornings of 50, 52, 54 in turn: median 52, absolute deviations 2, 0, 2: spread 2.97, half width 4.45.
        val rows = (0L..20L).map { row(it, null, restingHrValid = true, bpm = 50.0 + 2 * (it % 3)) }
        val usual = usualRestingHr(rows + row(30, 4.0, bpm = 70.0), day0.plusDays(30), 1)!!
        assertEquals(52 - 1.5 * 1.4826 * 2, usual.lower, 1e-9)
        assertEquals(52 + 1.5 * 1.4826 * 2, usual.upper, 1e-9)
        assertNull(usualRestingHr(rows, day0.plusDays(26), 1), "only 20 values lie before the last seven days")
        assertEquals(usual, usualRestingHr(rows, day0.plusDays(66), 1), "day 0 is the first of the 60 reference days")
        assertNull(usualRestingHr(rows, day0.plusDays(67), 1), "day 0 has left the reference period")
        assertNull(usualRestingHr(rows, day0.plusDays(30), 2))
        assertNull(usualRestingHr(emptyList(), day0, 1))
    }

    @Test
    fun comparisonWithUsualFollowsTheNumbersShown() {
        val usual = UsualRange(47.6, 56.4) // shown as 48–56
        assertEquals(BaselinePosition.WITHIN, againstUsual(56.45, usual))
        assertEquals(BaselinePosition.ABOVE, againstUsual(56.5, usual))
        assertEquals(BaselinePosition.WITHIN, againstUsual(47.5, usual))
        assertEquals(BaselinePosition.BELOW, againstUsual(47.4, usual))
    }

    @Test
    fun restingHrTrendUsesTheNewestProtocolAndTheRestingHrRule() {
        val today = day0.plusDays(55)
        val rows = (0L..27L).map { row(it, null, restingHrValid = true, bpm = 58.0 + it % 2) } + (28L..55L).map { row(it, 4.0, bpm = 54.0 + it % 2) }
        val t = restingHrTrend(rows, today)!!
        assertEquals(54.5, t.recent.mean!!, 1e-9)
        assertEquals(PeriodChange.LOWER, t.earlier[0].change)
        assertNull(t.earlier[1].change)
        val changed = restingHrTrend(rows + row(56, 4.0, protocol = 2), day0.plusDays(56))!!
        assertEquals(1, changed.recent.count, "only the new protocol counts")
        assertNull(changed.earlier[0].change)
        assertNull(restingHrTrend(emptyList(), today))
    }

    @Test
    fun baselineRunsUpToToday() {
        val rows = (0L..3L).map { row(it, 4.0) }
        val t = buildTrend(rows, TrendMetric.LN_RMSSD, zone, day0.plusDays(10))
        assertEquals(day0.plusDays(10), t.baseline.last().date)
        assertEquals(0, t.baseline.last().recentCount)
    }
}
