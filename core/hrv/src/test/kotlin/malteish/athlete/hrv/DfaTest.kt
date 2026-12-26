package malteish.athlete.hrv

import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class DfaTest {
    private val ticks = IntArray(240) { i -> 512 + ((17 * i + i * i % 97) % 11 - 5) + i % 8 - 4 }

    private fun notifications(beats: Int = ticks.size): List<RrNotification> {
        var t = 0.0
        return List(beats) { i ->
            val tick = ticks[i % ticks.size]
            t += rr1024ToMs(tick)
            RrNotification(t.roundToLong(), intArrayOf(tick), true)
        }
    }

    @Test
    fun independentReferenceUsesDenseEliminationAndPythonLinearRegression() {
        // Recreate both numbers with docs/research/dfa-reference.py.
        val w = Dfa.analyse(RrInput(notifications()), 0L, 120_000L).windows.single()
        assertEquals(60_000L, w.midMs)
        assertEquals(240, w.beatCount)
        assertEquals(DfaQuality.GOOD, w.quality)
        assertEquals(0.0, w.artifactPercent)
        assertEquals(120.18093646847875, assertNotNull(w.meanBpm), 1e-8)
        assertEquals(0.7081589905486732, assertNotNull(w.alpha), 1e-8)
        val wave = DoubleArray(251) { i -> 560 - i * .4 + 8 * sin(i * .83) + 3 * sin(i * .19) }
        assertEquals(0.8172043851629672, assertNotNull(Dfa.alpha1(wave)), 1e-8)
        assertEquals(0.8172043851629672, assertNotNull(Dfa.alpha1(DoubleArray(251) { wave[it] + 100.0 })), 1e-8)
    }

    @Test
    fun missingOrDegenerateDataProduceNoNumber() {
        assertNull(Dfa.alpha1(DoubleArray(199) { (it + 400).toDouble() }))
        assertNull(Dfa.alpha1(DoubleArray(240) { 500.0 }))
        assertNull(Dfa.alpha1(DoubleArray(240) { Double.NaN }))
        val empty = RrInput(emptyList())
        assertTrue(Dfa.analyse(empty, 0, 119_999).windows.isEmpty())
        assertEquals(DfaQuality.GAP, Dfa.analyse(empty, 0, 120_000).windows.single().quality)
        assertFailsWith<IllegalArgumentException> { Dfa.analyse(empty, 0, Dfa.MAX_RANGE_MS + 1) }
        assertFailsWith<IllegalArgumentException> { Dfa.analyse(empty, 120_000, 0) }
    }

    @Test
    fun strideIsFiveSecondsAndPausesBreakWindows() {
        val n = notifications(290)
        val windows = Dfa.analyse(RrInput(n), 0, 135_000).windows
        assertEquals(listOf(60_000L, 65_000L, 70_000L, 75_000L), windows.map { it.midMs })
        val paused = RrInput(n, listOf(Span(0, 50_000), Span(52_000, 135_000)))
        assertTrue(Dfa.analyse(paused, 0, 135_000).windows.all { it.quality == DfaQuality.GAP })
        val lost = n + RrNotification(60_000, intArrayOf(), false)
        assertTrue(Dfa.analyse(RrInput(lost), 0, 135_000).windows.all { it.quality == DfaQuality.GAP })
    }

    @Test
    fun liveCurveGrowsWindowByWindowAndMatchesTheLaterAnalysis() {
        // 25 minutes with a pause, an ectopic beat and arrivals in steps as during a recording.
        val n = notifications(3_000).toMutableList()
        n[700] = RrNotification(n[700].utcMs, intArrayOf(620), true)
        val end = n.last().utcMs
        val active = listOf(Span(0, 700_000), Span(760_000, Long.MAX_VALUE))
        val live = LiveDfa(0L)
        var known = emptyList<DfaWindow>()
        for (now in 3_000L..end + 7_000L step 7_000L) {
            val arrived = n.filter { it.utcMs in live.neededFromMs..now }
            if (arrived.isEmpty()) continue
            live.update(RrInput(arrived, active), arrived.last().utcMs)
            assertEquals(known, live.windows.take(known.size))
            known = live.windows
        }
        val later = Dfa.analyse(RrInput(n, active), 0L, end - LiveDfa.SETTLE_MS).windows
        assertEquals(later.map { it.midMs }, known.map { it.midMs })
        assertEquals(later.map { it.quality }, known.map { it.quality })
        assertTrue(known.any { it.quality == DfaQuality.GAP } && known.count { it.alpha != null } > 100)
        for ((a, b) in later.zip(known)) if (a.alpha != null) assertEquals(a.alpha, assertNotNull(b.alpha), 0.02)
    }

    @Test
    fun liveCurveWaitsForTheBeatsAfterAWindowAndOpensLateComplete() {
        val n = notifications(1_000)
        val live = LiveDfa(0L)
        live.update(RrInput(n), 124_999L)
        assertTrue(live.windows.isEmpty())
        live.update(RrInput(n), 125_000L)
        assertEquals(listOf(60_000L), live.windows.map { it.midMs })
        live.update(RrInput(n), 300_000L)
        assertEquals(36, live.windows.size)
    }

    @Test
    fun continuingAfterWeeksAddsOneEmptyWindowAndStaysOnTheGrid() {
        val month = 30 * 86_400_000L + 1_234
        val n = notifications(1_000)
        val later = n.map { RrNotification(it.utcMs + month, it.rr1024, true) }
        val end = later.last().utcMs
        val active = listOf(Span(0, n.last().utcMs + 1), Span(month, Long.MAX_VALUE))
        for (stepwise in listOf(false, true)) {
            val live = LiveDfa(0L)
            if (stepwise) live.update(RrInput(n, active), n.last().utcMs)
            live.update(RrInput(n + later, active), end)
            assertTrue(live.windows.size < 250)
            assertEquals(1, live.windows.count { it.artifactPercent == null })
            assertTrue(live.windows.all { it.midMs % Dfa.STEP_MS == 0L })
            assertEquals(live.windows.map { it.midMs }.distinct().sorted(), live.windows.map { it.midMs })
            assertNotNull(live.windows.last().alpha)
            assertTrue(end - LiveDfa.SETTLE_MS - (live.windows.last().midMs + Dfa.WINDOW_MS / 2) in 0 until Dfa.STEP_MS)
        }
    }

    @Test
    fun aCancelledUpdateLeavesTheCurveUntouched() {
        val n = notifications(1_000)
        val live = LiveDfa(0L)
        var left = 10
        assertFailsWith<IllegalStateException> { live.update(RrInput(n), 300_000L) { check(left-- > 0) } }
        assertTrue(live.windows.isEmpty())
        live.update(RrInput(n), 300_000L)
        assertEquals(36, live.windows.size)
    }

    @Test
    fun exerciseThresholdsDoNotChangeMorningCorrection() {
        val n = notifications().toMutableList()
        // 8% above the surrounding intervals. The ordinary 20% beat-change floor does not flag it.
        n[100] = RrNotification(n[100].utcMs, intArrayOf(556), true)
        val input = RrInput(n)
        assertEquals(0, correctRr(input).correctedRawCount)
        val w = Dfa.analyse(input, 0, 120_000).windows.single()
        assertTrue(assertNotNull(w.artifactPercent) > 0.0)
        assertEquals(0.20, RrCorrectionParams().minBeatChange)
        assertEquals(0.10, RrCorrectionParams().minMedianDeviation)
    }

    private fun fixture(changed: Int, beats: Int = 200): DfaWindow {
        val raw = List(beats) { i ->
            val status = if (i < changed) RawStatus.LONG_REPLACED else RawStatus.KEPT
            RawBeat(i * 120_000L / beats, 120_000.0 / beats + (i % 5 - 2), status, 0)
        }
        val segment = Segment(0, raw.map { NnBeat(it.timeMs, it.rrMs, it.status) })
        val correction = RrCorrection(RrCorrectionParams(), raw, listOf(segment))
        return Dfa.windows(correction, 0, 120_000).single()
    }

    @Test
    fun correctionFractionIsBasedOnRawIntervalsAndBoundariesAreInclusive() {
        assertEquals(DfaQuality.GOOD, fixture(5).quality)
        assertEquals(DfaQuality.CAUTION, fixture(6).quality)
        assertEquals(3.0, fixture(6).artifactPercent)
        assertEquals(DfaQuality.CAUTION, fixture(10).quality)
        assertNotNull(fixture(10).alpha)
        assertEquals(DfaQuality.NOISY, fixture(11).quality)
        assertNull(fixture(11).alpha)
        assertEquals(DfaQuality.SHORT, fixture(0, 199).quality)
    }

    private fun ramp() = List(51) { i -> DfaWindow(
        60_000L + i * Dfa.STEP_MS, 240, 0.0, 120.0 + i, 1.0 - i * 0.0125, DfaQuality.GOOD,
    ) }

    @Test
    fun bothCrossingsAreEstimatedSeparatelyAndNeverExtrapolated() {
        val r = ramp()
        val a = Dfa.estimate(r, Dfa.FIRST)
        assertEquals(140.0, assertNotNull(a.bpm), 1e-8)
        assertEquals(1.0, assertNotNull(a.rSquared), 1e-8)
        assertEquals(160.0, assertNotNull(Dfa.estimate(r, Dfa.SECOND).bpm), 1e-8)
        assertEquals(DfaProblem.NOT_REACHED, Dfa.estimate(r.take(30), Dfa.SECOND).problem)
        assertNull(Dfa.estimate(r.take(21), Dfa.FIRST).bpm)
    }

    @Test
    fun ambiguousCrossingsGapsUnreliableOrFlatRampsAreRejected() {
        val r = ramp()
        val multiple = r.mapIndexed { i, w -> if (i == 32) w.copy(alpha = .8) else w }
        assertEquals(DfaProblem.AMBIGUOUS, Dfa.estimate(multiple, Dfa.FIRST).problem)
        val visible = multiple.mapIndexed { i, w -> if (i == 32) w.copy(quality = DfaQuality.CAUTION) else w }
        assertEquals(DfaProblem.AMBIGUOUS, Dfa.estimate(visible, Dfa.FIRST).problem)
        val plateau = r.mapIndexed { i, w -> if (i == 21) w.copy(alpha = Dfa.FIRST) else w }
        assertEquals(DfaProblem.AMBIGUOUS, Dfa.estimate(plateau, Dfa.FIRST).problem)
        val caution = r.mapIndexed { i, w -> if (i == 20) w.copy(quality = DfaQuality.CAUTION) else w }
        assertEquals(DfaProblem.QUALITY, Dfa.estimate(caution, Dfa.FIRST).problem)
        val noisy = r.mapIndexed { i, w -> if (i < 11) w.copy(quality = DfaQuality.NOISY, alpha = null) else w }
        assertEquals(DfaProblem.QUALITY, Dfa.estimate(noisy, Dfa.FIRST).problem)
        val gap = r.filterIndexed { i, _ -> i != 20 }
        assertEquals(DfaProblem.QUALITY, Dfa.estimate(gap, Dfa.FIRST).problem)
        assertEquals(DfaProblem.TREND, Dfa.estimate(r.map { it.copy(meanBpm = 132.0) }, Dfa.FIRST).problem)
        val poorFit = r.mapIndexed { i, w -> if (i % 2 == 1) w.copy(meanBpm = 180.0) else w }
        assertEquals(DfaProblem.TREND, Dfa.estimate(poorFit, Dfa.FIRST).problem)
    }
}
