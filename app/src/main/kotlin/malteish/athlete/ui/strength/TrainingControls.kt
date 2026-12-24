package malteish.athlete.ui.strength

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import java.time.ZoneId
import malteish.athlete.R
import malteish.athlete.data.TrainingLog
import malteish.athlete.plan.Activity
import malteish.athlete.plan.KIND_STRENGTH
import malteish.athlete.plan.RoutineExercise
import malteish.athlete.plan.movementKey
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.Workout
import malteish.athlete.strength.effectiveEntries
import malteish.athlete.ui.Disclosure
import malteish.athlete.ui.Format
import malteish.athlete.ui.MetricRow
import malteish.athlete.ui.Muted
import malteish.athlete.ui.NavigationRow
import malteish.athlete.ui.Navigator
import malteish.athlete.ui.Route
import malteish.athlete.ui.SectionCard
import malteish.athlete.ui.SessionDetailViewModel
import malteish.athlete.ui.SignalPanel
import malteish.athlete.ui.SignalSections
import malteish.athlete.ui.movementName
import malteish.athlete.ui.plan.PlanLinkCard
import malteish.athlete.ui.plan.PlanViewModel

@Composable
fun ToggleRow(label: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = on, onCheckedChange = change)
    }
}

@Composable
fun PulseSwitch(on: Boolean, change: (Boolean) -> Unit) =
    ToggleRow(stringResource(if (on) R.string.unified_pulse_on else R.string.unified_pulse_off), on, change)

@Composable
fun RoutineExercise.title(catalogue: Catalogue): String {
    val ref = exercise
    return if (ref != null) (catalogue[ref]?.name(catalogueLanguage()) ?: ref) + " × " + sets
    else stringResource(movementName(requireNotNull(sport)))
}

/** The plan assignment of a training. One with recorded movements never counts by itself, but can be assigned here. */
@Composable
internal fun TrainingAssignment(workout: Workout, planVm: PlanViewModel, navigator: Navigator) {
    val date = runCatching { LocalDate.parse(workout.localDate) }.getOrNull() ?: return
    PlanLinkCard(workout.id, KIND_STRENGTH, date, planVm, navigator)
}

@Composable
fun TrainingSummary(
    activity: Activity, vm: UnifiedViewModel, log: TrainingLog, catalogue: Catalogue, navigator: Navigator,
) {
    val zone = runCatching { ZoneId.of(activity.timeZone) }.getOrDefault(ZoneId.systemDefault())
    val end = activity.workout?.endUtcMs ?: Long.MAX_VALUE
    val timeline = log.spans.filter { it.workoutId == activity.id && it.startMs < end }
    val loc = locale()
    activity.timing?.let { times ->
        SectionCard(stringResource(R.string.unified_summary)) {
            MetricRow(stringResource(R.string.unified_sections), Format.duration(times.sections))
            if (times.strength > 0) MetricRow(stringResource(R.string.kind_strength), Format.duration(times.strength))
            activity.activeMs?.let { MetricRow(stringResource(R.string.training_endurance), Format.duration(it)) }
            MetricRow(stringResource(R.string.unified_switching), Format.duration(times.transition))
            if (times.paused > 0) MetricRow(stringResource(R.string.unified_rest), Format.duration(times.paused))
        }
    }
    activity.movements.forEach { movement ->
        val part = movement.part ?: return@forEach
        val title = stringResource(movementName(movementKey(movement.sport!!, part.rowing)))
        val values = listOfNotNull(
            movement.activeMs?.let(Format::duration),
            movement.distanceM?.takeIf { it > 0 }?.let { Format.distanceKm(it, loc) + " km" },
            movement.powerW?.let { "$it W" }, movement.speedKmh?.let { "$it km/h" },
        )
        NavigationRow(Format.shortTime(movement.startUtcMs, zone) + " · " + title,
            values.joinToString(" · "), R.drawable.ic_endurance) { navigator.push(Route.Detail(movement.id)) }
        if (movement.finished && movement.outdoor != true) {
            TextButton(onClick = { navigator.push(Route.EditSession(movement.id)) }) { Text(stringResource(R.string.unified_equipment)) }
        }
    }
    if (timeline.isNotEmpty()) Disclosure(stringResource(R.string.unified_timeline)) {
        val entries = activity.workout?.effectiveEntries().orEmpty().associateBy { it.entry.id }
        for (span in timeline.sortedBy { it.startMs }) {
            val entry = entries[span.entryId]
            val name = when {
                span.id.startsWith("strength-block.v1/") -> stringResource(R.string.kind_strength)
                entry == null -> stringResource(R.string.live_paused)
                else -> catalogue[entry.exerciseRef]?.name(catalogueLanguage()) ?: entry.exerciseRef
            }
            val label = listOfNotNull(name, stringResource(R.string.unified_pulse).takeIf { span.pulse }).joinToString(" · ")
            Text(Format.shortTime(span.startMs, zone) + "–" + Format.shortTime(minOf(span.endMs ?: span.startMs, end), zone) + "  " + label)
        }
    }
    if (log.parts.none { it.workoutId == activity.id }) return
    val samples by remember(activity.id) { vm.samples(activity.id) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val valid = remember(samples, end) { samples.filter { it.bpm > 0 && it.contact != false && it.utcMs <= end } }
    SectionCard(stringResource(R.string.unified_pulse_total)) {
        if (valid.isEmpty()) Muted(stringResource(R.string.unified_missing))
        else {
            val min = valid.minOf { it.bpm }
            val max = valid.maxOf { it.bpm }
            Text("$min–$max bpm")
            val color = MaterialTheme.colorScheme.primary
            Canvas(Modifier.fillMaxWidth().height(104.dp)) {
                val duration = (activity.elapsedMs ?: 0).coerceAtLeast(1)
                var last: Offset? = null
                valid.forEachIndexed { i, sample ->
                    val x = size.width * ((sample.utcMs - activity.startUtcMs).toFloat() / duration).coerceIn(0f, 1f)
                    val y = size.height * (1f - (sample.bpm - min + 5f) / (max - min + 10f))
                    val point = Offset(x, y)
                    val previous = valid.getOrNull(i - 1)
                    if (previous != null && previous.sessionId == sample.sessionId && sample.utcMs - previous.utcMs <= 5000) {
                        drawLine(color, last!!, point, strokeWidth = 2.dp.toPx())
                    } else drawCircle(color, 1.5.dp.toPx(), point)
                    last = point
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(Format.shortTime(activity.startUtcMs, zone))
                Text(Format.shortTime(activity.startUtcMs + (activity.elapsedMs ?: 0), zone))
            }
            if (valid.first().utcMs - activity.startUtcMs > 60_000 || end - valid.last().utcMs > 60_000) {
                Muted(stringResource(
                    R.string.signals_pulse_span,
                    Format.shortTime(valid.first().utcMs, zone), Format.shortTime(valid.last().utcMs, zone),
                ))
            }
        }
    }
    // A strength-only pulse stream is deliberately absent from the movement list.
    // Load its raw details on demand, and keep each document picker tied to its source.
    val channels = log.parts.filter { it.workoutId == activity.id && it.pulseOnly }
    if (activity.finished && channels.isNotEmpty()) {
        SignalSections(strength = true) { files ->
            for (channel in channels) key(channel.sessionId) {
                val id = channel.sessionId
                val detail: SessionDetailViewModel = viewModel(key = "detail-$id")
                val data by detail.details.collectAsStateWithLifecycle()
                val missing by detail.missing.collectAsStateWithLifecycle()
                LaunchedEffect(id) { detail.load(id) }
                val recording = data
                if (recording == null) {
                    Muted(stringResource(if (missing) R.string.detail_missing else R.string.ux_loading))
                } else {
                    if (channels.size > 1) Text(Format.dateTime(recording.session.startUtcMs, zone))
                    SignalPanel(recording, files) { detail.refreshAfterEdit(id) }
                }
            }
        }
    }
}
