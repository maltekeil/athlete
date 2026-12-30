package malteish.athlete.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import malteish.athlete.R
import malteish.athlete.plan.movementKey
import malteish.athlete.recording.Announcer
import malteish.athlete.recording.IntervalProgram
import malteish.athlete.recording.LapMark
import malteish.athlete.recording.LiveState
import malteish.athlete.recording.SessionState
import malteish.athlete.recording.lapSince
import malteish.athlete.ui.training.LiveDfaPage

/** Navigation and recording controls stay outside the scrollable pages. */
@Composable
internal fun LiveRunPages(
    live: LiveState, now: Long, locked: Boolean, stopping: Boolean, hr: Int?,
    onClose: () -> Unit, onOptions: () -> Unit, onLock: (Boolean) -> Unit, onLap: () -> Unit,
    onPause: () -> Unit, onStop: () -> Unit, current: @Composable () -> Unit,
) = key(live.sessionId) {
    val pager = rememberPagerState { 4 }
    val scope = rememberCoroutineScope()
    val activeMs = live.activeMs(now)
    val program = live.program
    val paused = live.state == SessionState.PAUSED
    var unlock by remember(locked) { mutableStateOf(false) }
    LaunchedEffect(unlock) {
        if (unlock) {
            delay(10_000)
            unlock = false
        }
    }
    val pages = listOf(R.string.run_now, if (program == null) R.string.run_laps else R.string.run_steps, R.string.run_history, R.string.dfa_live)
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp)) {
        val split = maxHeight > 420.dp && (maxWidth < 330.dp || LocalDensity.current.fontScale > 1.3f)
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (locked) {
                    ControlLabel(stringResource(R.string.run_locked), Modifier.weight(1f))
                    if (unlock) Button(onClick = { onLock(false) }, modifier = Modifier.heightIn(min = 52.dp)) {
                        ControlLabel(stringResource(R.string.run_release))
                    }
                } else {
                    IconButton(onClick = onClose) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.action_back)) }
                    ControlLabel(
                        movementTitle(movementKey(live.sport, live.part?.rowing == true, live.activity?.ref)),
                        Modifier.weight(1f),
                    )
                    TextButton(onClick = { onLock(true) }, enabled = !stopping) { ControlLabel(stringResource(R.string.run_lock)) }
                    IconButton(onClick = onOptions) { Icon(painterResource(R.drawable.ic_more), stringResource(R.string.ux_other_options)) }
                }
            }
            if (live.persistLate) PersistenceWarning(live)
            if (!locked) {
                Row(Modifier.fillMaxWidth().selectableGroup()) {
                    pages.forEachIndexed { index, label ->
                        val selected = index == pager.currentPage
                        Column(
                            Modifier.weight(1f).selectable(selected, role = Role.Tab) {
                                scope.launch { pager.animateScrollToPage(index) }
                            }.heightIn(min = 48.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            ControlLabel(stringResource(label), Modifier.fillMaxWidth().padding(vertical = 8.dp))
                            if (selected) HorizontalDivider(thickness = 3.dp, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            val description = listOfNotNull(
                stringResource(pages[pager.currentPage]), Format.duration(activeMs),
                if (paused) stringResource(R.string.live_paused) else null,
                hr?.let { "$it " + stringResource(R.string.unit_bpm) },
            ).joinToString(" · ")
            // Keep the selected page and its scroll position visible. Exclude its actions from
            // accessibility, keyboard and touch until the two separate unlock targets were pressed.
            val shield = if (!locked) Modifier else Modifier
                .clearAndSetSemantics { contentDescription = description }
                .onPreviewKeyEvent { true }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                }
            HorizontalPager(
                pager, Modifier.weight(1f).fillMaxWidth().then(shield), userScrollEnabled = !locked,
                verticalAlignment = Alignment.Top,
            ) { page ->
                when (page) {
                    0 -> current()
                    1 -> if (program == null) LiveLaps(live, now) else LiveSteps(program, activeMs)
                    3 -> LiveDfaPage(live, now, hr)
                    else -> Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LiveRunHistory(live, now)
                    }
                }
            }
            if (locked) {
                if (unlock) Text(
                    stringResource(R.string.run_unlock_hint), Modifier.fillMaxWidth().padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                ) else OutlinedButton(onClick = { unlock = true }, modifier = Modifier.heightIn(min = 60.dp)) {
                    ControlLabel(stringResource(R.string.run_unlock))
                }
            } else {
                val last = live.laps.lastOrNull()
                if (last != null && now - last.utcMs in -1000L..4_000L) {
                    val duration = last.activeMs - (live.laps.getOrNull(live.laps.lastIndex - 1)?.activeMs ?: 0L)
                    Text(
                        stringResource(R.string.run_marked, live.laps.size, Format.duration(duration)),
                        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.titleMedium.tabular(), textAlign = TextAlign.Center,
                    )
                } else if (paused && pager.currentPage != 0) {
                    SignalLabel(Signal.WAITING, stringResource(R.string.live_paused))
                }
                val manual = program == null && live.part?.pulseOnly != true && !paused
                val lapEnabled = !stopping && live.state == SessionState.RECORDING && activeMs - (last?.activeMs ?: 0L) >= 1_000L
                if (manual && split) LapButton(Modifier.fillMaxWidth(), lapEnabled, onLap)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (manual && !split) LapButton(Modifier.weight(1f), lapEnabled, onLap)
                    Button(
                        onClick = onPause, enabled = !stopping, contentPadding = PaddingValues(6.dp),
                        modifier = Modifier.weight(if (paused) 1.4f else 1f).heightIn(min = 60.dp),
                    ) {
                        ControlLabel(stringResource(if (live.trainingPaused) R.string.unified_resume else if (paused) R.string.action_resume else R.string.action_pause))
                    }
                    OutlinedButton(
                        onClick = onStop, enabled = !stopping, contentPadding = PaddingValues(6.dp),
                        modifier = Modifier.weight(1.15f).heightIn(min = 60.dp),
                    ) { ControlLabel(stringResource(R.string.action_stop)) }
                }
            }
        }
    }
}

@Composable
private fun LapButton(modifier: Modifier, enabled: Boolean, onLap: () -> Unit) {
    OutlinedButton(
        onClick = onLap, enabled = enabled, modifier = modifier.heightIn(min = 60.dp), contentPadding = PaddingValues(6.dp),
    ) { ControlLabel(stringResource(R.string.run_lap)) }
}

@Composable
private fun ControlLabel(label: String, modifier: Modifier = Modifier) {
    BasicText(
        label, modifier, style = MaterialTheme.typography.titleMedium.copy(
            color = LocalContentColor.current, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified,
        ),
        maxLines = 2,
        autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 18.sp, stepSize = 1.sp),
    )
}

@Composable
private fun LiveLaps(live: LiveState, now: Long) {
    val marks = live.laps
    val current = LapMark(now, live.activeMs(now), live.distanceM - live.bridgedM)
    val list = rememberLazyListState()
    LaunchedEffect(marks.size) { list.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize(), state = list, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(stringResource(R.string.run_current_lap), style = MaterialTheme.typography.titleMedium)
            LapRow(current.lapSince(marks.lastOrNull(), marks.size + 1))
            if (marks.isEmpty()) Muted(stringResource(R.string.run_lap_hint))
        }
        items(marks.size) { offset ->
            val index = marks.lastIndex - offset
            HorizontalDivider()
            LapRow(marks[index].lapSince(marks.getOrNull(index - 1), index + 1))
        }
    }
}

@Composable
private fun LiveSteps(program: IntervalProgram, activeMs: Long) {
    val steps = program.steps
    val current = program.positionAt(activeMs).current?.index ?: steps.size
    val state = rememberLazyListState(initialFirstVisibleItemIndex = minOf(current, steps.lastIndex))
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        if (current < steps.size) {
            TextButton(onClick = { scope.launch { state.scrollToItem(current) } }) {
                Text(stringResource(R.string.run_go_step, current + 1, steps.size))
            }
        } else Muted(stringResource(R.string.live_program_done))
        LazyColumn(Modifier.weight(1f), state = state, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(steps.size) { index ->
                val step = steps[index]
                val status = when {
                    index < current -> stringResource(R.string.run_done)
                    index == current -> stringResource(R.string.run_now)
                    else -> null
                }
                val target = listOfNotNull(
                    step.distanceMeters?.let { "$it m" } ?: Format.duration(step.durationMs),
                    step.targetZone?.let { stringResource(R.string.run_zone, it) },
                    step.paceSecondsPerKm?.let { Format.pace(it.toDouble()) + " min/km" },
                )
                Text(
                    listOfNotNull("${index + 1}. " + stringResource(Announcer.movementLabel(step.movement)), status).joinToString(" · "),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (index == current) FontWeight.Bold else FontWeight.Normal,
                )
                Text(target.joinToString(" · "), style = MaterialTheme.typography.titleLarge.tabular())
                HorizontalDivider()
            }
        }
    }
}
