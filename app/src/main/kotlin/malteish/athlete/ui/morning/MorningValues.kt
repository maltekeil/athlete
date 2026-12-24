package malteish.athlete.ui.morning

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import java.time.Instant
import malteish.athlete.R
import malteish.athlete.hrv.MorningResult
import malteish.athlete.hrv.RawStatus
import malteish.athlete.hrv.RrCorrectionParams
import malteish.athlete.morning.MorningDetails
import malteish.athlete.plan.TableCsv
import malteish.athlete.ui.DetailValues
import malteish.athlete.ui.Disclosure
import malteish.athlete.ui.GlossaryMetric
import malteish.athlete.ui.HIDDEN
import malteish.athlete.ui.LocalHrvHidden
import malteish.athlete.ui.MetricHelp
import malteish.athlete.ui.Muted
import malteish.athlete.ui.ValueChoices
import malteish.athlete.ui.ValueColumn
import malteish.athlete.ui.ValuesTable

/** A correction may split or merge beats. Each series therefore uses its own timestamps and segment numbers. */
internal fun morningValues(result: MorningResult, startUtcMs: Long, protocol: Int, raw: Boolean): DetailValues {
    val c = result.correction
    fun row(time: Long, ms: Double, status: RawStatus, segment: Int) = listOf(
        (time - startUtcMs).toString(), TableCsv.number(ms, 9), status.name.lowercase(),
        segment.takeIf { it >= 0 }?.plus(1)?.toString(), Instant.ofEpochMilli(time).toString(),
    )
    return DetailValues(
        if (raw) "morning-rr" else "morning-nn",
        listOf(
            ValueColumn("elapsed", R.string.metric_elapsed, "ms"),
            if (raw) ValueColumn("rr", R.string.hrv_chart_rr, "ms") else ValueColumn("nn", R.string.values_nn, "ms"),
            ValueColumn("status", R.string.values_rr_correction), ValueColumn("segment", R.string.values_segment),
            ValueColumn("beat_utc", R.string.values_beat_time),
        ),
        if (raw) c.raw.map { row(it.timeMs, it.rrMs, it.status, it.segment) }
        else c.segments.flatMap { s -> s.beats.map { row(it.timeMs, it.nnMs, it.source, s.index) } },
        filter = (if (raw) "all received RR intervals, including settling" else "corrected NN intervals within analysed segments") +
            ", protocol $protocol, window [${result.windowStartMs}, ${result.windowEndMs}) ms UTC, validity ${result.validity.name.lowercase()}" +
            ", RR v${RrCorrectionParams.VERSION}, gap tolerance ${c.params.gapToleranceMs} ms, min ${c.params.minSegmentBeats} beats",
        timeBase = R.string.values_rr_time, gaps = R.string.values_rr_gaps,
    )
}

@Composable
internal fun RrChoice(raw: Boolean, onChange: (Boolean) -> Unit) =
    ValueChoices(raw, false to R.string.hrv_show_corrected, true to R.string.hrv_show_raw, select = onChange)

@Composable
internal fun MorningValues(details: MorningDetails, raw: Boolean, onChange: (Boolean) -> Unit) {
    val hidden = LocalHrvHidden.current
    Disclosure(stringResource(R.string.values_rr_open)) {
        RrChoice(raw, onChange)
        val table = remember(details, raw) {
            morningValues(details.result, details.measurement.startUtcMs, details.protocol.version, raw)
        }
        if (hidden) Muted(stringResource(R.string.values_rr_hidden))
        else Muted(stringResource(if (raw) R.string.morning_rr_legend_raw else R.string.hrv_rr_legend))
        MetricHelp(if (raw) GlossaryMetric.RR else GlossaryMetric.ARTIFACTS)
        if (table.rows.isEmpty()) Muted(stringResource(if (raw) R.string.morning_reason_no_rr else R.string.hrv_no_segments))
        else key(hidden) {
            ValuesTable(table, stringResource(if (raw) R.string.hrv_chart_rr else R.string.values_nn)) { name, value ->
                when {
                    hidden -> HIDDEN
                    name == "status" -> getString(statusLabel(RawStatus.valueOf(value.uppercase())))
                    else -> value
                }
            }
        }
    }
}
