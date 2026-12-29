package malteish.athlete.ui.training

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import malteish.athlete.R
import malteish.athlete.hrv.Dfa
import malteish.athlete.hrv.DfaQuality
import malteish.athlete.hrv.DfaWindow
import malteish.athlete.recording.LiveState
import malteish.athlete.recording.SessionState
import malteish.athlete.ui.Format
import malteish.athlete.ui.GlossaryMetric
import malteish.athlete.ui.HIDDEN
import malteish.athlete.ui.HrvEye
import malteish.athlete.ui.LocalHrvHidden
import malteish.athlete.ui.MetricHelp
import malteish.athlete.ui.MetricPair
import malteish.athlete.ui.Muted

/** Waiting for later beats, the grid, saving and reading can add up to about 17 s. */
private const val FRESH_MS = 25_000L

/**
 * The newest window while it still describes the present; afterwards the last number must not linger. One with a value
 * from before a short pause ([activeSince]: when the recording last resumed) is over as well.
 */
internal fun currentDfa(windows: List<DfaWindow>, now: Long, activeSince: Long): DfaWindow? = windows.lastOrNull()?.takeIf {
    now - (it.midMs + Dfa.WINDOW_MS / 2) <= FRESH_MS && (it.alpha == null || it.midMs - Dfa.WINDOW_MS / 2 >= activeSince)
}

/** What the present value says about the effort, or why there is none. */
@StringRes
internal fun dfaStatus(measuring: Boolean, paused: Boolean, signal: Boolean, windows: List<DfaWindow>?, current: DfaWindow?): Int {
    val alpha = current?.alpha
    return when {
        !measuring -> R.string.dfa_live_off
        paused -> R.string.live_paused
        !signal -> R.string.dfa_live_stale
        windows == null -> R.string.dfa_loading
        windows.isEmpty() -> R.string.dfa_live_first
        // The signal is back, but the curve still ends before the pause or gap.
        current == null -> R.string.dfa_live_gap
        current.quality == DfaQuality.CAUTION -> R.string.dfa_live_unsure
        alpha != null -> when {
            alpha > Dfa.FIRST -> R.string.dfa_below
            alpha > Dfa.SECOND -> R.string.dfa_between
            else -> R.string.dfa_above
        }
        current.artifactPercent == null -> R.string.dfa_live_no_rr
        current.quality == DfaQuality.NOISY -> R.string.dfa_live_noisy
        current.quality == DfaQuality.SHORT -> R.string.dfa_live_short
        current.quality == DfaQuality.FLAT -> R.string.dfa_flat
        else -> R.string.dfa_live_gap
    }
}

/** DFA α1 during any endurance recording: the present value, its position relative to the reference values and the whole curve. */
@Composable
internal fun LiveDfaPage(live: LiveState, now: Long, hr: Int?, vm: DfaViewModel = viewModel()) {
    val id = live.sessionId ?: return
    val curve = remember(id) { vm.live(id, live.startUtcMs) }
    val loaded by curve.collectAsStateWithLifecycle(initialValue = null)
    val windows = loaded.orEmpty()
    val hidden = LocalHrvHidden.current
    val locale = LocalConfiguration.current.locales[0]
    val paused = live.state != SessionState.RECORDING
    val current = currentDfa(windows, now, live.activeSinceUtcMs ?: 0L).takeIf { live.measuring && !paused && hr != null }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MetricPair(
            current?.alpha?.takeIf { !hidden }?.let { String.format(locale, "%.2f", it) } ?: HIDDEN, stringResource(R.string.dfa_live),
            hr?.toString() ?: "–", stringResource(R.string.dfa_hr_now),
        )
        if (!hidden) {
            val status = dfaStatus(live.measuring, paused, hr != null, loaded, current)
            val corrected = current?.artifactPercent
            Text(
                if (status == R.string.dfa_live_unsure && corrected != null) {
                    stringResource(R.string.dfa_live_unsure_share, Format.share(corrected, locale))
                } else stringResource(status),
                Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
            )
            val meanBpm = current?.meanPulseText(locale)
            if (current?.alpha != null && meanBpm != null) {
                Text(
                    stringResource(R.string.dfa_window_hr, current.elapsedRange(live.startUtcMs), meanBpm),
                    Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                )
            }
            if (windows.any { it.alpha != null }) {
                DfaChart(windows, live.startUtcMs, 0L, windows.last().midMs + Dfa.WINDOW_MS / 2 - live.startUtcMs)
            }
            Muted(stringResource(R.string.dfa_live_hint))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            MetricHelp(GlossaryMetric.DFA, Modifier.weight(1f))
            HrvEye()
        }
    }
}
