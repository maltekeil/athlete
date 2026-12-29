package malteish.athlete.ui.training

import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertNull
import malteish.athlete.R
import malteish.athlete.hrv.DfaQuality
import malteish.athlete.hrv.DfaWindow
import org.junit.Test

class DfaLiveTest {
    private fun window(alpha: Double?, quality: DfaQuality = DfaQuality.GOOD, artifacts: Double? = 0.0) =
        DfaWindow(60_000L, 240, artifacts, 120.0, alpha, quality)

    @Test
    fun pulseUsesTheSameWindowCentresAndAnIndependentScale() {
        val first = window(.9)
        val later = window(.35, DfaQuality.CAUTION, 4.0).copy(midMs = 80_000L, meanBpm = 121.0)
        val line = dfaPulseSeries(listOf(first, later), "bpm")
        assertEquals(listOf(60_000L, 80_000L), line.points.map { it.x })
        assertEquals(listOf(120.0, 121.0), line.points.map { it.y })
        assertEquals(5_000L, line.maxGapX)
        val scale = requireNotNull(line.rightAxis)
        kotlin.test.assertTrue(scale.min <= 120 && scale.max >= 121 && scale.max - scale.min >= 10)
    }

    @Test
    fun uncertainWindowKeepsItsOwnMeanPulseAndCsvMidpoint() {
        val origin = 12_345L
        val w = window(.35, DfaQuality.CAUTION, 4.0).copy(midMs = origin + 180_000L, meanBpm = 163.68)
        assertEquals("2:00–4:00", w.elapsedRange(origin))
        assertEquals("163,7", w.meanPulseText(Locale.GERMAN))
        assertEquals("163.7", w.meanPulseText(Locale.US))
        assertNull(w.copy(meanBpm = null).meanPulseText(Locale.US))
        assertEquals(R.string.dfa_live_unsure, dfaStatus(true, false, true, listOf(w), w))
        val row = dfaTable(listOf(w), origin, 0L, 240_000L).rows.single()
        assertEquals(listOf("180000", "0.35", "163.68", "240", "4", "CAUTION"), row)
    }

    @Test
    fun theLastNumberDoesNotLingerAfterTheSignalIsGone() {
        val w = window(.8)
        assertEquals(w, currentDfa(listOf(w), 140_000L, activeSince = 0L))
        assertNull(currentDfa(listOf(w), 150_000L, activeSince = 0L))
        assertNull(currentDfa(emptyList(), 0L, activeSince = 0L))
        // Resumed after a pause of a few seconds: the value from before does not return.
        assertNull(currentDfa(listOf(w), 135_000L, activeSince = 133_000L))
        val gap = window(null, DfaQuality.GAP)
        assertEquals(gap, currentDfa(listOf(gap), 135_000L, activeSince = 133_000L))
        fun status(windows: List<DfaWindow>?, measuring: Boolean = true, paused: Boolean = false, signal: Boolean = true) =
            dfaStatus(measuring, paused, signal, windows, null)
        assertEquals(R.string.dfa_live_gap, status(listOf(w)))
        assertEquals(R.string.dfa_live_first, status(emptyList()))
        assertEquals(R.string.dfa_loading, status(null))
        assertEquals(R.string.dfa_live_stale, status(emptyList(), signal = false))
        assertEquals(R.string.live_paused, status(listOf(w), paused = true, signal = false))
        assertEquals(R.string.dfa_live_off, status(listOf(w), measuring = false, signal = false))
    }

    @Test
    fun onlyReliableWindowsShowAReferenceRange() {
        fun status(w: DfaWindow) = dfaStatus(measuring = true, paused = false, signal = true, listOf(w), w)
        assertEquals(R.string.dfa_live_unsure, status(window(.35, DfaQuality.CAUTION, 4.0)))
        assertEquals(R.string.dfa_live_unsure, status(window(.9, DfaQuality.CAUTION, 3.0)))
        assertEquals(R.string.dfa_below, status(window(.9)))
        assertEquals(R.string.dfa_between, status(window(.6)))
        assertEquals(R.string.dfa_above, status(window(.4)))
        assertEquals(R.string.dfa_live_no_rr, status(window(null, DfaQuality.GAP, null)))
        assertEquals(R.string.dfa_live_gap, status(window(null, DfaQuality.GAP)))
        assertEquals(R.string.dfa_live_noisy, status(window(null, DfaQuality.NOISY, 8.0)))
        assertEquals(R.string.dfa_live_short, status(window(null, DfaQuality.SHORT)))
    }
}
