package malteish.athlete.ui.strength

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.ZoneId
import malteish.athlete.R
import malteish.athlete.data.TrainingLog
import malteish.athlete.data.TrainingSpan
import malteish.athlete.plan.Activity
import malteish.athlete.plan.Routine
import malteish.athlete.plan.RoutineExercise
import malteish.athlete.recording.Sport
import malteish.athlete.recording.wantsStrengthPulse
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.EffectiveEntry
import malteish.athlete.strength.Workout
import malteish.athlete.strength.effectiveEntries
import malteish.athlete.ui.ChoiceChip
import malteish.athlete.ui.Disclosure
import malteish.athlete.ui.Format
import malteish.athlete.ui.MetricRow
import malteish.athlete.ui.Muted
import malteish.athlete.ui.NavigationRow
import malteish.athlete.ui.Navigator
import malteish.athlete.ui.Route
import malteish.athlete.ui.SectionCard

/** Reading an exercise is independent of starting or stopping its time window. */
@Composable
internal fun ExerciseRows(
    entries: List<EffectiveEntry>, catalogue: Catalogue, open: List<EffectiveEntry>,
    activeIds: List<String>, paused: Boolean, onShow: (String) -> Unit, onSelect: (List<String>) -> Unit,
) {
    val lang = catalogueLanguage()
    val colors = MaterialTheme.colorScheme
    val partner = activeIds.singleOrNull() ?: open.singleOrNull()?.entry?.id
    Column {
        entries.forEachIndexed { index, entry ->
            val id = entry.entry.id
            val shown = entry in open
            val name = catalogue[entry.exerciseRef]?.name(lang) ?: entry.exerciseRef
            Row(
                Modifier.fillMaxWidth().background(if (shown) colors.surfaceContainerHigh else colors.surface),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.weight(1f)
                        .clickable(role = Role.Button, onClickLabel = stringResource(R.string.unified_choose)) { onShow(id) }
                        .semantics { selected = shown }
                        .heightIn(min = 56.dp).padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painterResource(if (shown) R.drawable.ic_check else R.drawable.ic_chevron), null,
                        Modifier.size(18.dp), tint = if (shown) colors.primary else colors.onSurfaceVariant,
                    )
                    Column {
                        Text("${index + 1}. $name", style = MaterialTheme.typography.titleMedium)
                        val next = stringResource(R.string.strength_next_set, entry.sets.count { it.counts } + 1)
                        Text(
                            if (id in activeIds) stringResource(R.string.ux_active_set, next) else next,
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                        )
                    }
                }
                if (!paused && activeIds.size == 2 && id in activeIds) {
                    TextButton(onClick = { onSelect(listOf(id)) }) { Text(stringResource(R.string.ux_continue_alone)) }
                } else if (!paused && activeIds.size < 2 && partner != null && id != partner) {
                    TextButton(onClick = { onSelect(listOf(partner, id)) }) { Text(stringResource(R.string.unified_pair)) }
                }
            }
            HorizontalDivider(color = colors.surfaceContainerHigh)
        }
    }
}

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

fun roleLabel(role: String) = when (role) {
    "warmup" -> R.string.unified_warmup
    "cooldown" -> R.string.unified_cooldown
    else -> R.string.unified_main
}

@Composable
fun RoleSelector(role: String, change: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (option in listOf("warmup", "main", "cooldown")) {
            ChoiceChip(role == option, { change(option) }, label = { Text(stringResource(roleLabel(option))) })
        }
    }
}

@Composable
fun RoutineExercise.title(catalogue: Catalogue): String {
    val ref = exercise
    return if (ref != null) (catalogue[ref]?.name(catalogueLanguage()) ?: ref) + " × " + sets
    else stringResource(if (sport == "ROWING") R.string.unified_row else Format.sportLabel(Sport.valueOf(sport!!)))
}

@Composable
fun ExerciseTimeControls(
    vm: UnifiedViewModel, owner: String, entry: String, active: List<TrainingSpan>, defaults: Map<String, Boolean>,
    onEnd: () -> Unit,
) {
    val span = active.firstOrNull { it.entryId == entry }
    if (span == null) {
        OutlinedButton(onClick = { vm.select(owner, listOf(entry), defaults) }) {
            Text(stringResource(if (active.isEmpty()) R.string.unified_begin else R.string.unified_switch))
        }
    } else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = onEnd) { Text(stringResource(R.string.unified_end_step)) }
            if (active.size > 1) TextButton(onClick = { vm.focus(owner, if (span.focus) null else entry) }) {
                Text(stringResource(if (span.focus) R.string.unified_joint else R.string.unified_focus))
            }
        }
    }
}

@Composable
fun TrainingControls(
    vm: UnifiedViewModel, workout: Workout, catalogue: Catalogue, active: List<TrainingSpan>, now: Long,
    routine: Routine?, log: TrainingLog, navigator: Navigator, show: (String) -> Unit,
) {
    val owner = workout.id
    val live by vm.live.collectAsStateWithLifecycle()
    val own = live.part?.takeIf { it.workoutId == owner }
    val movement = own?.pulseOnly == false
    val paused = active.any { it.entryId == null }
    val entries = workout.effectiveEntries()
    val lang = catalogueLanguage()
    val current = active.mapNotNull { span ->
        val entry = entries.firstOrNull { it.entry.id == span.entryId } ?: return@mapNotNull null
        (catalogue[entry.exerciseRef]?.name(lang) ?: entry.exerciseRef) + if (span.focus) " •" else ""
    }
    MetricRow(stringResource(R.string.unified_total), Format.duration((now - workout.startUtcMs).coerceAtLeast(0)))
    if (current.isNotEmpty()) Text(current.joinToString(" + "), style = MaterialTheme.typography.titleMedium)
    else if (!movement) Muted(stringResource(if (paused) R.string.live_paused else R.string.unified_switching))
    if (!paused && (!movement || active.isNotEmpty())) {
        val choice by vm.strengthPulse.collectAsStateWithLifecycle()
        val enabled = wantsStrengthPulse(owner, active, choice)
        ToggleRow(stringResource(R.string.ux_strength_pulse), enabled) { vm.setStrengthPulse(owner, it) }
        if (live.startError != null && enabled) Muted(live.startError!!)
    }
    if (movement) {
        NavigationRow(stringResource(R.string.action_open_live), Format.duration(live.activeMs(now)), R.drawable.ic_endurance) { navigator.push(Route.Live) }
        TextButton(onClick = { if (paused) vm.resume(owner) else vm.pause(owner) }) {
            Text(stringResource(if (paused) R.string.unified_resume else R.string.unified_pause))
        }
        TextButton(onClick = { vm.stop(owner, false) {} }) { Text(stringResource(R.string.unified_end_step)) }
    } else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!paused) OutlinedButton(onClick = { navigator.push(Route.EnduranceStart) }) { Text(stringResource(R.string.unified_add_move)) }
            TextButton(onClick = { if (paused) vm.resume(owner) else vm.pause(owner) }) {
                Text(stringResource(if (paused) R.string.unified_resume else R.string.unified_pause))
            }
        }
    }
    if (routine != null) {
        Disclosure(routine.name, summary = stringResource(R.string.unified_next), initiallyExpanded = true) {
            var setIndex = 0
            routine.exercises.forEachIndexed { index, step ->
                val entry = if (step.exercise != null) entries.getOrNull(setIndex++) else null
                val recorded = if (entry == null) log.parts.any { it.workoutId == owner && it.step == index }
                    else entry.sets.any { it.counts }
                val status = if (recorded) " ✓" else ""
                TextButton(enabled = !paused && (entry != null || !movement), onClick = {
                    if (entry != null) {
                        show(entry.entry.id)
                        vm.select(owner, listOf(entry.entry.id), mapOf(entry.entry.id to step.pulse))
                    } else navigator.push(Route.GuidedMovement(owner, index))
                }) { Text("${index + 1}. " + step.title(catalogue) + status) }
                step.note?.let { Muted(it) }
            }
        }
    }
}

@Composable
fun TrainingSummary(
    activity: Activity, vm: UnifiedViewModel, log: TrainingLog, catalogue: Catalogue, navigator: Navigator, live: Boolean,
) {
    val zone = runCatching { ZoneId.of(activity.timeZone) }.getOrDefault(ZoneId.systemDefault())
    val timeline = log.spans.filter { it.workoutId == activity.id }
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
        val title = stringResource(if (part.rowing) R.string.unified_row else Format.sportLabel(movement.sport!!))
        val values = listOfNotNull(
            movement.activeMs?.let(Format::duration),
            movement.distanceM?.takeIf { it > 0 }?.let { Format.distanceKm(it, loc) + " km" },
            movement.powerW?.let { "$it W" }, movement.speedKmh?.let { "$it km/h" },
        )
        NavigationRow(Format.shortTime(movement.startUtcMs, zone) + " · " + title + " · " + stringResource(roleLabel(part.role)),
            values.joinToString(" · "), R.drawable.ic_endurance) { navigator.push(Route.Detail(movement.id)) }
        if (movement.finished && movement.outdoor != true) {
            TextButton(onClick = { navigator.push(Route.EditSession(movement.id)) }) { Text(stringResource(R.string.unified_equipment)) }
        }
    }
    if (live) return
    if (timeline.isNotEmpty()) Disclosure(stringResource(R.string.unified_timeline)) {
        val entries = activity.workout?.effectiveEntries().orEmpty().associateBy { it.entry.id }
        for (span in timeline.sortedBy { it.startMs }) {
            val entry = entries[span.entryId]
            val name = if (entry == null) stringResource(R.string.live_paused) else catalogue[entry.exerciseRef]?.name(catalogueLanguage()) ?: entry.exerciseRef
            val label = listOfNotNull(name, stringResource(R.string.unified_pulse).takeIf { span.pulse },
                stringResource(R.string.unified_focus).takeIf { span.focus }).joinToString(" · ")
            Text(Format.shortTime(span.startMs, zone) + "–" + Format.shortTime(span.endMs ?: span.startMs, zone) + "  " + label)
        }
    }
    if (log.parts.none { it.workoutId == activity.id }) return
    val samples by remember(activity.id) { vm.samples(activity.id) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val valid = remember(samples) { samples.filter { it.bpm > 0 && it.contact != false } }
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
        }
    }
}
