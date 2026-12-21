package malteish.athlete.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import malteish.athlete.R
import malteish.athlete.recording.Announcer
import malteish.athlete.recording.IntervalProgram
import malteish.athlete.recording.Movement
import malteish.athlete.recording.VoiceStatus

@Composable
internal fun voiceSummary(voice: VoiceStatus): String = stringResource(when (voice) {
    VoiceStatus.READY -> R.string.voice_ready
    VoiceStatus.UNAVAILABLE -> R.string.voice_unavailable
    VoiceStatus.UNKNOWN -> R.string.voice_unknown
})

/** Drawn in active-time coordinates. All durations are also accessible as ordinary text. */
@Composable
internal fun ProgramStrip(program: IntervalProgram, activeMs: Long? = null) {
    val theme = MaterialTheme.colorScheme
    val colors = remember(theme) {
        mapOf(Movement.RUN to theme.primary, Movement.WALK to theme.secondary, Movement.HIKE to theme.tertiary,
            Movement.BIKE to theme.primary, Movement.ROW to theme.secondary, Movement.REST to theme.outline,
            Movement.OTHER to theme.tertiary)
    }
    val total = program.totalMs
    val label = stringResource(R.string.interval_summary, Format.duration(total), program.steps.size)
    Canvas(Modifier.fillMaxWidth().height(22.dp).semantics { contentDescription = label }) {
        val scale = size.width / total
        val gap = minOf(1.5.dp.toPx(), size.width / program.steps.size / 6f)
        program.steps.forEach { step ->
            val w = step.durationMs * scale
            val h = if (step.round == 0) size.height * .58f else size.height * .82f
            val color = colors.getValue(step.movement)
            drawRect(if (activeMs != null && activeMs >= step.endMs) color.copy(alpha = .45f) else color,
                topLeft = Offset(step.startMs * scale, (size.height - h) / 2),
                size = Size((w - gap).coerceAtLeast(w / 2), h))
        }
        if (activeMs != null) {
            val x = activeMs.coerceIn(0, total) * scale
            drawLine(theme.onSurface, Offset(x, 0f), Offset(x, size.height), 3.dp.toPx())
        }
    }
}

@Composable
internal fun ProgramSummary(program: IntervalProgram) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.iv_total, Format.duration(program.totalMs)),
                style = MaterialTheme.typography.headlineSmall.tabular(), fontWeight = FontWeight.SemiBold)
            Muted(stringResource(R.string.iv_steps, program.steps.size))
        }
        ProgramStrip(program)
        Disclosure(stringResource(R.string.iv_more)) {
            for ((movement, ms) in program.movementTotals(program.totalMs)) {
                MetricRow(stringResource(Announcer.movementLabel(movement)), Format.duration(ms))
            }
        }
    }
}

/** Full-window draft. A nested sheet has its own cancel action and never writes through to the start screen. */
@Composable
internal fun IntervalEditorPage(
    changed: Boolean, valid: Boolean, dismiss: () -> Unit, apply: () -> Unit, content: @Composable () -> Unit,
) {
    var discard by rememberSaveable { mutableStateOf(false) }
    fun back() {
        if (changed) discard = true else dismiss()
    }
    Dialog(onDismissRequest = ::back, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = ::back) {
                        Icon(painterResource(R.drawable.ic_back), stringResource(R.string.action_back))
                    }
                    Text(stringResource(R.string.training_mode_intervals), style = MaterialTheme.typography.titleLarge)
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
                Button(onClick = apply, enabled = valid,
                    modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.iv_set))
                }
            }
        }
        if (discard) AlertDialog(
            onDismissRequest = { discard = false },
            title = { Text(stringResource(R.string.iv_confirm)) },
            confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.iv_discard)) } },
            dismissButton = { TextButton(onClick = { discard = false }) { Text(stringResource(R.string.iv_keep)) } },
        )
    }
}

@Composable
internal fun RoundsEditor(count: Int, roundMs: Long?, set: (Int) -> Unit) {
    var edit by rememberSaveable { mutableStateOf(false) }
    FlowRow(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalArrangement = Arrangement.SpaceBetween) {
        Column {
            Text(stringResource(R.string.iv_rounds), style = MaterialTheme.typography.titleMedium)
            if (roundMs != null) Muted(stringResource(R.string.iv_round_duration, Format.duration(roundMs)))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val less = stringResource(R.string.iv_minus_one)
            val more = stringResource(R.string.iv_plus_one)
            IconButton(onClick = { set(count - 1) }, enabled = count > 1, modifier = Modifier.semantics { contentDescription = less }) {
                Text("−", style = MaterialTheme.typography.headlineSmall)
            }
            OutlinedButton(onClick = { edit = true }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                Text(count.toString(), style = MaterialTheme.typography.titleMedium.tabular())
            }
            IconButton(onClick = { set(count + 1) }, enabled = count < 100, modifier = Modifier.semantics { contentDescription = more }) {
                Text("+", style = MaterialTheme.typography.headlineSmall)
            }
        }
    }
    if (edit) {
        var entry by rememberSaveable { mutableStateOf(count.toString()) }
        val value = entry.toIntOrNull()?.takeIf { it in 1..100 }
        AlertDialog(onDismissRequest = { edit = false }, title = { Text(stringResource(R.string.iv_round_limits)) },
            text = { NumberField(stringResource(R.string.iv_rounds), entry) { entry = it } },
            confirmButton = { TextButton(enabled = value != null, onClick = {
                value?.let(set)
                edit = false
            }) { Text(stringResource(R.string.iv_set)) } },
            dismissButton = { TextButton(onClick = { edit = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditTimedPart(
    title: String, movement: Movement, duration: Int, wholeMinutes: Boolean = false, planned: Boolean = false,
    dismiss: () -> Unit, apply: (Movement, Int) -> Unit,
) {
    var minutes by rememberSaveable { mutableStateOf((duration / 60).toString()) }
    var seconds by rememberSaveable { mutableStateOf((duration % 60).toString()) }
    var choice by rememberSaveable { mutableStateOf(movement) }
    val total = stepSeconds(minutes, seconds, wholeMinutes, planned)
    val limit = if (planned) 86_400 else 36_000
    fun adjust(delta: Int) {
        val value = ((total ?: return) + delta).coerceIn(if (planned) 1 else 0, limit)
        minutes = (value / 60).toString()
        seconds = (value % 60).toString()
    }
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = sheet) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            if (!wholeMinutes) {
                var expanded by rememberSaveable { mutableStateOf(false) }
                Box {
                    OutlinedButton(onClick = { expanded = true }) {
                        Text(stringResource(R.string.iv_movement) + " · " + stringResource(Announcer.movementLabel(choice)) + "  ▾")
                    }
                    DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                        for (m in Movement.entries) DropdownMenuItem(
                            text = { Text((if (m == choice) "✓  " else "") + stringResource(Announcer.movementLabel(m))) },
                            onClick = { choice = m; expanded = false },
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField(stringResource(R.string.iv_minutes), minutes, Modifier.weight(1f)) { minutes = it }
                if (!wholeMinutes) NumberField(stringResource(R.string.iv_seconds), seconds, Modifier.weight(1f)) { seconds = it }
            }
            if (!wholeMinutes) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { adjust(-15) }, enabled = total != null && total > (if (planned) 1 else 0)) {
                    Text(stringResource(R.string.iv_minus))
                }
                OutlinedButton(onClick = { adjust(15) }, enabled = total != null && total < limit) {
                    Text(stringResource(R.string.iv_plus))
                }
            }
            when {
                wholeMinutes -> Muted(stringResource(R.string.iv_edges))
                total == null && planned -> Text(stringResource(R.string.iv_full), color = MaterialTheme.colorScheme.error)
                else -> Muted(stringResource(R.string.iv_time_limit, limit / 60))
            }
            if (total != null) {
                Text(stringResource(Announcer.movementLabel(choice)) + " · " +
                    if (total == 0) stringResource(R.string.iv_off) else Format.duration(total * 1000L),
                    style = MaterialTheme.typography.titleMedium)
            }
            if (!planned) TextButton(onClick = { apply(choice, 0) }) { Text(stringResource(R.string.iv_disable)) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { total?.let { apply(choice, it) } }, enabled = total != null) { Text(stringResource(R.string.iv_set)) }
                TextButton(onClick = dismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        }
    }
}

@Composable
private fun quickPart(setup: IntervalSetup, part: IntervalPart): String {
    val seconds = part.seconds(setup)
    if (seconds == 0) return stringResource(R.string.iv_off)
    return stringResource(Announcer.movementLabel(part.movement(setup))) + " · " + Format.duration(seconds * 1000L)
}

@Composable
internal fun QuickIntervals(setup: IntervalSetup, program: IntervalProgram?, voice: VoiceStatus, update: (IntervalSetup) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val detail = listOf(IntervalPart.FIRST, IntervalPart.SECOND).filter { it.seconds(setup) > 0 }
        .map { quickPart(setup, it) }.joinToString(" / ")
    NavigationRow(
        program?.let { stringResource(R.string.iv_total, Format.duration(it.totalMs)) } ?: stringResource(R.string.iv_change),
        if (program != null) stringResource(R.string.iv_detail, setup.repeats.trim().toInt(), detail) else null,
        R.drawable.ic_clock, emphasized = true,
    ) { open = true }
    if (voice != VoiceStatus.READY) Muted(voiceSummary(voice))
    if (open) {
        var encoded by rememberSaveable { mutableStateOf(setup.encode()) }
        var active by rememberSaveable { mutableStateOf<IntervalPart?>(null) }
        val draft = remember(encoded) { IntervalSetup.decode(encoded) }
        val preview = remember(draft) { draft.program() }
        @Composable fun field(part: IntervalPart) {
            NavigationRow(stringResource(part.label), quickPart(draft, part)) { active = part }
        }
        IntervalEditorPage(draft != setup, preview != null, { open = false }, { update(draft); open = false }) {
            if (preview != null) ProgramSummary(preview)
            field(IntervalPart.WARM)
            SectionCard(null) {
                val round = IntervalPart.FIRST.seconds(draft) + IntervalPart.SECOND.seconds(draft)
                RoundsEditor(draft.repeats.toIntOrNull() ?: 1, round * 1000L) { encoded = draft.copy(repeats = it.toString()).encode() }
                field(IntervalPart.FIRST)
                field(IntervalPart.SECOND)
                if (preview == null) Text(stringResource(R.string.iv_zero), color = MaterialTheme.colorScheme.error)
            }
            field(IntervalPart.COOL)
            Disclosure(stringResource(R.string.iv_signals), summary = if (voice != VoiceStatus.READY) voiceSummary(voice) else null) {
                if (voice == VoiceStatus.READY) Muted(voiceSummary(voice))
                Muted(stringResource(R.string.iv_signal_detail))
            }
            active?.let { part ->
                EditTimedPart(stringResource(part.label), part.movement(draft), part.seconds(draft), wholeMinutes = part.edge,
                    dismiss = { active = null }) { movement, seconds ->
                    encoded = part.apply(draft, seconds, movement).encode()
                    active = null
                }
            }
        }
    }
}
