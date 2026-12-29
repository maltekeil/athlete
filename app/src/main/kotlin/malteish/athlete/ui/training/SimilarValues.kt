package malteish.athlete.ui.training

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import java.time.Instant
import malteish.athlete.R
import malteish.athlete.plan.Activity
import malteish.athlete.plan.TableCsv
import malteish.athlete.recording.Sport
import malteish.athlete.recording.paceSecondsPerKm
import malteish.athlete.training.BlockOutcome
import malteish.athlete.training.HrBand
import malteish.athlete.training.SimilarHrParams
import malteish.athlete.training.SimilarHrProblem
import malteish.athlete.training.SimilarHrResult
import malteish.athlete.ui.DetailValues
import malteish.athlete.ui.Disclosure
import malteish.athlete.ui.Format
import malteish.athlete.ui.GlossaryMetric
import malteish.athlete.ui.MetricHelp
import malteish.athlete.ui.Muted
import malteish.athlete.ui.ValueChoices
import malteish.athlete.ui.ValueColumn
import malteish.athlete.ui.ValuesTable
import malteish.athlete.ui.plan.PlanViewModel

/** A session with no result stays in the band table. Only the explicit whole-session view uses its totals. */
internal fun similarValues(list: List<Pair<Activity, SimilarHrResult>>, band: HrBand, whole: Boolean): DetailValues {
    val outputs = listOf(
        ValueColumn("distance", R.string.q_distance, "m"), ValueColumn("speed", R.string.values_speed, "m/min"),
        ValueColumn("pace", R.string.metric_avg_pace, "min/km"), ValueColumn("mean_hr", R.string.metric_avg_hr, "bpm"),
    )
    val excluded = listOf(
        BlockOutcome.OUT_OF_BAND to R.string.values_outside, BlockOutcome.TOO_LITTLE_HR to R.string.values_hr_gaps,
        BlockOutcome.GPS_GAP to R.string.values_gps_gaps, BlockOutcome.STANDING to R.string.values_standing,
        BlockOutcome.NOT_STEADY to R.string.values_unsteady,
    )
    val rows = list.map { (a, r) ->
        val ok = r as? SimilarHrResult.Ok
        val missing = r as? SimilarHrResult.NotAvailable
        val time = when {
            whole -> a.activeMs
            missing?.problem == SimilarHrProblem.NO_TRACK -> null
            else -> ok?.timeMs ?: missing?.timeInBandMs
        }
        val minutes = time?.div(60_000.0)
        val distance = if (whole) a.distanceM else ok?.distanceM
        val speed = if (distance != null && minutes != null && minutes > 0) distance / minutes else null
        val pace = paceSecondsPerKm(speed?.div(60))?.div(60)
        buildList {
            add(a.localDate.toString())
            add(a.sport?.name?.lowercase())
            if (!whole) {
                add(band.lowBpm.toString())
                add(band.highBpm.toString())
            }
            add(TableCsv.number(minutes, 5))
            add(TableCsv.number(distance, 3))
            add(TableCsv.number(speed, 3))
            add(TableCsv.number(pace, 5))
            add(TableCsv.number(if (whole) a.avgHr else ok?.meanHr, 2))
            if (!whole) {
                add(missing?.problem?.name?.lowercase() ?: "ok")
                for ((reason, _) in excluded) {
                    add(if (missing?.problem == SimilarHrProblem.NO_TRACK) null else (r.blocks[reason] ?: 0).toString())
                }
            }
            add(if (a.startKnown) Instant.ofEpochMilli(a.startUtcMs).toString() else null)
            add(a.id)
        }
    }
    return DetailValues(
        if (whole) "speed-whole-session" else "speed-at-similar-hr",
        buildList {
            add(ValueColumn("date", R.string.compare_col_date))
            add(ValueColumn("sport", R.string.quota_sport))
            if (whole) add(ValueColumn("active", R.string.metric_active, "min"))
            else {
                add(ValueColumn("band_low", R.string.values_band_low, "bpm"))
                add(ValueColumn("band_high", R.string.values_band_high, "bpm"))
                add(ValueColumn("time_in_band", R.string.values_in_band, "min"))
            }
            addAll(outputs)
            if (!whole) {
                add(ValueColumn("quality", R.string.compare_col_validity))
                for ((reason, label) in excluded) add(ValueColumn(reason.name.lowercase(), label, "min"))
            }
            add(ValueColumn("start_utc", R.string.values_start))
            add(ValueColumn("session_id", R.string.values_session_id))
        },
        rows,
        filter = "finished outdoor sessions of one sport, " + if (whole) {
            "current totals without HR band, speed = session distance / active minutes, pace omitted below 0.3 m/s"
        } else {
            "one-minute blocks after 10 min warm-up, HR coverage >= 90%, mean in ${band.lowBpm}–${band.highBpm} bpm, " +
                "GPS gaps <= 15 s, speed >= 0.5 m/s, quarter-minute speed CV <= 10%, " +
                "at least ${SimilarHrParams.MIN_TIME_MS / 60_000} matching minutes, v${SimilarHrParams.VERSION}"
        },
        gaps = if (whole) R.string.values_missing else R.string.values_band_gaps,
    )
}

@Composable
internal fun SimilarValues(list: List<Pair<Activity, SimilarHrResult>>, band: HrBand, plan: PlanViewModel) {
    Disclosure(stringResource(R.string.values_open)) {
        var whole by rememberSaveable { mutableStateOf(false) }
        ValueChoices(whole, false to R.string.values_in_band, true to R.string.values_whole) { whole = it }
        Muted(stringResource(if (whole) R.string.values_whole_rule else R.string.values_band_rule))
        MetricHelp(if (whole) GlossaryMetric.PACE else GlossaryMetric.SIMILAR_HR)
        val values = remember(list, band, whole) { similarValues(list, band, whole) }
        ValuesTable(values, stringResource(if (whole) R.string.values_whole else R.string.similar_title), plan) { name, value ->
            when (name) {
                "sport" -> getString(Format.sportLabel(Sport.valueOf(value.uppercase())))
                "quality" -> getString(when (value) {
                    "ok" -> R.string.action_ok
                    "no_track" -> R.string.similar_no_track
                    else -> R.string.values_short
                })
                else -> value
            }
        }
    }
}
