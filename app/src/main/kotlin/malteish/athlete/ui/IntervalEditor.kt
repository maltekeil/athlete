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
import malteish.athlete.recording.TimedStep
import kotlin.math.roundToInt

@Composable
internal fun voiceSummary(voice: VoiceStatus): String = stringResource(when (voice) {
    VoiceStatus.READY -> R.string.voice_ready
    VoiceStatus.UNAVAILABLE -> R.string.voice_unavailable
    VoiceStatus.UNKNOWN -> R.string.voice_unknown
})

/** Never add a guessed duration to the timed portions of a mixed workout. */
internal fun programExtent(program: IntervalProgram): String = plannedExtent(program.steps)

private fun plannedExtent(steps: List<TimedStep>): String {
    val meters = steps.sumOf { (it.distanceMeters ?: 0).toLong() }
    val timed = steps.sumOf { if (it.distanceMeters == null) it.durationMs else 0L }
    return listOfNotNull(
        timed.takeIf { it > 0 }?.let(Format::duration),
        meters.takeIf { it > 0 }?.let { "$it m" },
    ).joinToString(" + ")
}

@Composable
internal fun stepTarget(zone: Int?, pace: Int?): String? = when {
    zone != null -> stringResource(R.string.iv2_zone_label, zone)
    pace != null -> stringResource(R.string.iv2_pace_label, pace / 60, pace % 60)
    else -> null
}

/** Draw timed programs to scale. In mixed programs each step gets the same space. */
@Composable
internal fun ProgramStrip(program: IntervalProgram, activeMs: Long? = null) {
    val theme = MaterialTheme.colorScheme
    val colors = remember(theme) {
        mapOf(Movement.RUN to theme.primary, Movement.WALK to theme.secondary, Movement.HIKE to theme.tertiary,
            Movement.BIKE to theme.primary, Movement.ROW to theme.secondary, Movement.REST to theme.outline,
            Movement.OTHER to theme.tertiary)
    }
    val byStep = program.hasDistance
    val total = if (byStep) program.steps.size.toLong() else program.totalMs
    val current = activeMs?.let { program.positionAt(it).current?.index ?: program.steps.size }
    val label = stringResource(R.string.interval_summary, programExtent(program), program.steps.size)
    Canvas(Modifier.fillMaxWidth().height(22.dp).semantics { contentDescription = label }) {
        val scale = size.width / total
        val gap = minOf(1.5.dp.toPx(), size.width / program.steps.size / 6f)
        program.steps.forEach { step ->
            val w = if (byStep) scale else step.durationMs * scale
            val h = if (step.round == 0) size.height * .58f else size.height * .82f
            val color = colors.getValue(step.movement)
            drawRect(if (current != null && current > step.index) color.copy(alpha = .45f) else color,
                topLeft = Offset(if (byStep) step.index * scale else step.startMs * scale, (size.height - h) / 2),
                size = Size((w - gap).coerceAtLeast(w / 2), h))
        }
        if (activeMs != null) {
            val x = if (byStep) (current ?: 0) * scale else activeMs.coerceIn(0, total) * scale
            drawLine(theme.onSurface, Offset(x, 0f), Offset(x, size.height), 3.dp.toPx())
        }
    }
}

@Composable
internal fun ProgramSummary(program: IntervalProgram) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.iv_total, programExtent(program)),
                style = MaterialTheme.typography.headlineSmall.tabular(), fontWeight = FontWeight.SemiBold)
            Muted(stringResource(R.string.iv_steps, program.steps.size))
        }
        ProgramStrip(program)
        Disclosure(stringResource(R.string.iv_more)) {
            for ((movement, steps) in program.steps.groupBy { it.movement }) {
                MetricRow(stringResource(Announcer.movementLabel(movement)), plannedExtent(steps))
            }
        }
    }
}

/** A review keeps the prescription and observations separate, even after a manual advance. */
@Composable
internal fun RecordedStepRows(program: IntervalProgram, activeMs: Long) {
    if (!program.hasDistance && program.steps.none { it.targetZone != null || it.paceSecondsPerKm != null }) return
    val current = program.positionAt(activeMs).current
    val reached = if (current == null) program.steps.size else current.index + if (activeMs > current.startMs) 1 else 0
    var shown by rememberSaveable { mutableIntStateOf(10) }
    for (step in program.steps.take(minOf(reached, shown))) {
        val duration = (activeMs - step.startMs).coerceIn(0L, if (step.openDistance) activeMs else step.durationMs)
        val measured = step.observation?.measuredM?.let { stringResource(R.string.iv2_meters, it.roundToInt()) }
        val goal = step.distanceMeters?.let { stringResource(R.string.iv2_meters, it) } ?: Format.duration(step.durationMs)
        val detail = listOfNotNull(
            stringResource(R.string.iv2_plan) + " " + goal, stepTarget(step.targetZone, step.paceSecondsPerKm),
            if (step.observation?.manual == true) stringResource(R.string.iv2_manual) else null,
        ).joinToString(" · ")
        MetricRow(
            "${step.index + 1} · " + stringResource(Announcer.movementLabel(step.movement)),
            listOfNotNull(Format.duration(duration), measured).joinToString(" · "), detail,
            metric = GlossaryMetric.INTERVAL,
        )
    }
    if (reached > shown) TextButton(onClick = { shown += 10 }) { Text(stringResource(R.string.iv2_more)) }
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
    options: StepOptions = StepOptions(), dismiss: () -> Unit, apply: (Movement, Int, StepOptions) -> Unit,
) {
    // When switching a distance back to time offer one minute, so it cannot silently turn off.
    var minutes by rememberSaveable { mutableStateOf(if (options.distanceMeters != null) "1" else (duration / 60).toString()) }
    var seconds by rememberSaveable { mutableStateOf((duration % 60).toString()) }
    var choice by rememberSaveable { mutableStateOf(movement) }
    var byDistance by rememberSaveable { mutableStateOf(options.distanceMeters != null) }
    var meters by rememberSaveable { mutableStateOf((options.distanceMeters ?: 400).toString()) }
    var target by rememberSaveable { mutableStateOf(when {
        options.targetZone != null -> 1
        options.paceSecondsPerKm != null -> 2
        else -> 0
    }) }
    var zone by rememberSaveable { mutableIntStateOf(options.targetZone ?: 2) }
    var paceMin by rememberSaveable { mutableStateOf(((options.paceSecondsPerKm ?: 360) / 60).toString()) }
    var paceSec by rememberSaveable { mutableStateOf(((options.paceSecondsPerKm ?: 360) % 60).toString()) }
    val total = if (byDistance) 0 else stepSeconds(minutes, seconds, wholeMinutes, planned)
    val distance = if (byDistance) meters.toIntOrNull()?.takeIf { it in 1..1_000_000 } else null
    val targetZone = zone.takeIf { target == 1 }
    val pace = if (target == 2) stepSeconds(paceMin, paceSec, false, true)?.takeIf { it <= 3600 } else null
    val off = !byDistance && total == 0
    val valid = total != null && (!byDistance || distance != null) &&
        (off || target == 0 || targetZone != null || pace != null)
    val limit = if (planned) 86_400 else 36_000
    fun adjust(delta: Int) {
        val value = ((total ?: return) + delta).coerceIn(if (planned) 1 else 0, limit)
        minutes = (value / 60).toString()
        seconds = (value % 60).toString()
    }
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = sheet) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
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
                ChoicePair(stringResource(R.string.iv2_time), stringResource(R.string.iv2_distance), !byDistance) { byDistance = !it }
                if (byDistance) {
                    NumberField(stringResource(R.string.iv2_meter_input), meters, Modifier.fillMaxWidth()) { meters = it }
                    if (distance == null) Text(stringResource(R.string.iv2_bad_distance), color = MaterialTheme.colorScheme.error)
                } else {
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
                }
                if (!off) {
                    Text(stringResource(R.string.iv2_target), style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(R.string.iv2_none, R.string.iv2_zone, R.string.iv2_pace).forEachIndexed { index, label ->
                            ChoiceChip(selected = target == index, onClick = { target = index }, label = { Text(stringResource(label)) })
                        }
                    }
                    if (target == 1) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (number in 1..7) {
                                val label = stringResource(R.string.iv2_zone_label, number)
                                ChoiceChip(selected = zone == number, onClick = { zone = number },
                                    modifier = Modifier.semantics { contentDescription = label },
                                    label = { Text(number.toString()) })
                            }
                        }
                        Muted(stringResource(R.string.iv2_zone_hint))
                    }
                    if (target == 2) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            NumberField(stringResource(R.string.iv2_minutes), paceMin, Modifier.weight(1f)) { paceMin = it }
                            NumberField(stringResource(R.string.iv_seconds), paceSec, Modifier.weight(1f)) { paceSec = it }
                        }
                        if (pace == null) Text(stringResource(R.string.iv2_bad_pace), color = MaterialTheme.colorScheme.error)
                    }
                }
                if (valid) {
                    val length = when {
                        off -> stringResource(R.string.iv_off)
                        distance != null -> stringResource(R.string.iv2_meters, distance)
                        else -> Format.duration(requireNotNull(total) * 1000L)
                    }
                    Text(listOfNotNull(stringResource(Announcer.movementLabel(choice)), length,
                        if (!off) stepTarget(targetZone, pace) else null).joinToString(" · "), style = MaterialTheme.typography.titleMedium)
                }
                if (!planned) TextButton(onClick = { apply(choice, 0, StepOptions()) }) { Text(stringResource(R.string.iv_disable)) }
            }
            FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = {
                    apply(choice, requireNotNull(total), if (off) StepOptions() else StepOptions(distance, targetZone, pace))
                }, enabled = valid) { Text(stringResource(R.string.iv_set)) }
                TextButton(onClick = dismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        }
    }
}

@Composable
private fun quickPart(setup: IntervalSetup, part: IntervalPart): String {
    val seconds = part.seconds(setup)
    val options = setup.options[part]
    val distance = options?.distanceMeters
    if (distance == null && seconds == 0) return stringResource(R.string.iv_off)
    return listOfNotNull(stringResource(Announcer.movementLabel(part.movement(setup))),
        distance?.let { stringResource(R.string.iv2_meters, it) } ?: Format.duration(seconds * 1000L),
        stepTarget(options?.targetZone, options?.paceSecondsPerKm)).joinToString(" · ")
}

@Composable
internal fun QuickIntervals(setup: IntervalSetup, program: IntervalProgram?, voice: VoiceStatus, update: (IntervalSetup) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val detail = listOf(IntervalPart.FIRST, IntervalPart.SECOND).filter { it.seconds(setup) > 0 || setup.options[it]?.distanceMeters != null }
        .map { quickPart(setup, it) }.joinToString(" / ")
    NavigationRow(
        program?.let { stringResource(R.string.iv_total, programExtent(it)) } ?: stringResource(R.string.iv_change),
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
                val hasDistance = draft.options.any { !it.key.edge && it.value.distanceMeters != null }
                RoundsEditor(draft.repeats.toIntOrNull() ?: 1, if (hasDistance) null else round * 1000L) { encoded = draft.copy(repeats = it.toString()).encode() }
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
                    options = draft.options[part] ?: StepOptions(), dismiss = { active = null }) { movement, seconds, options ->
                    encoded = part.apply(draft, seconds, movement, options).encode()
                    active = null
                }
            }
        }
    }
}
