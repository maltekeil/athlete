package malteish.athlete.ui.strength

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import malteish.athlete.R
import malteish.athlete.strength.DatedSet
import malteish.athlete.strength.ExerciseDay
import malteish.athlete.ui.chart.ChartPoint
import malteish.athlete.ui.chart.PlotSymbol
import kotlin.math.round
import kotlin.math.sqrt

internal enum class LoadView { STANDARD, SETS, MINIMUM, ESTIMATE }

internal data class LoadPoint(val day: ExerciseDay, val point: ChartPoint, val source: DatedSet? = null)

/** Brzycki for near-limit sets. A missing RIR is an explicit assumption, never a recorded zero. */
internal fun estimatedMax(load: Double, reps: Int, rir: Double?, failure: Boolean): Double? {
    val reserve = if (failure) 0.0 else rir ?: 0.0
    if (load <= 0 || reps < 1 || reserve !in 0.0..2.0 || reps + reserve > 10) return null
    return round(load * 36.0 / (37.0 - reps - reserve) * 10) / 10
}

internal fun loadPoints(
    days: List<ExerciseDay>, byWorkout: Map<String, List<DatedSet>>, metric: ProgressMetric, view: LoadView, minimum: Int,
): List<LoadPoint> = days.flatMap { day ->
    if (view == LoadView.STANDARD) {
        return@flatMap listOfNotNull(day.value(metric)?.let { LoadPoint(day, ChartPoint(day.startUtcMs, it)) })
    }
    val candidates = byWorkout[day.workoutId].orEmpty().mapNotNull { source ->
        val set = source.set
        val reps = set.values.reps ?: return@mapNotNull null
        val load = set.values.loadMilli?.div(1000.0) ?: return@mapNotNull null
        if (!set.isWorkingSet || reps < 1) return@mapNotNull null
        val value = when (view) {
            LoadView.ESTIMATE -> estimatedMax(load, reps, set.rir, set.flags.failure) ?: return@mapNotNull null
            LoadView.MINIMUM -> if (reps >= minimum) load else return@mapNotNull null
            else -> load
        }
        LoadPoint(day, ChartPoint(day.startUtcMs, value), source)
    }
    if (view == LoadView.SETS) candidates
    else listOfNotNull(candidates.maxByOrNull { it.point.y })
}

internal fun repSymbol(reps: Int): PlotSymbol {
    val color = when (reps) {
        in 1..4 -> 0xFF5298F2
        in 5..8 -> 0xFF24B995
        in 9..12 -> 0xFFE9B040
        else -> 0xFFDF708F
    }
    return PlotSymbol(sqrt(10f + 4f * reps.coerceIn(1, 25)), color)
}

@Composable
internal fun RepLegend() {
    FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.load_reps), style = MaterialTheme.typography.labelLarge)
        for ((n, label) in listOf(3 to "1–4", 6 to "5–8", 10 to "9–12", 16 to "13+")) {
            val symbol = repSymbol(n)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(20.dp)) { drawCircle(Color(symbol.argb), symbol.radiusDp.dp.toPx()) }
                Text(label, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
