package malteish.athlete.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import malteish.athlete.R
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.TimeEdit
import malteish.athlete.data.TimeProblem
import malteish.athlete.data.TrainingTimeStore
import malteish.athlete.data.timeEditKey
import malteish.athlete.data.timeFromInput
import malteish.athlete.ui.plan.DateField

@HiltViewModel
class TimeEditViewModel @Inject constructor(private val db: AppDatabase) : ViewModel() {
    private val store = TrainingTimeStore(db)
    internal fun locked(id: String) = db.unifiedDao().observeTimeEdit(id)
    internal fun marker(id: String, strength: Boolean) = db.settingDao().observe(timeEditKey(id, strength))
    internal suspend fun load(id: String, strength: Boolean) = withContext(Dispatchers.IO) { store.load(id, strength) }
    internal suspend fun save(preview: TimeEdit, end: Long) = withContext(Dispatchers.IO) { store.save(preview, end) }
}

@Composable
fun TrainingTimeEditor(id: String, strength: Boolean, vm: TimeEditViewModel = viewModel()) {
    var open by rememberSaveable(id, strength) { mutableStateOf(false) }
    val marker by remember(id, strength) { vm.marker(id, strength) }.collectAsStateWithLifecycle(initialValue = null)
    TextButton(onClick = { open = true }, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(if (marker == null) R.string.time_edit else R.string.time_edit_again))
    }
    if (!open) return
    var preview by remember(id, strength) { mutableStateOf<TimeEdit?>(null) }
    var failed by remember(id, strength) { mutableStateOf(false) }
    var busy by remember(id, strength) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(id, strength) {
        try {
            preview = vm.load(id, strength)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failed = true
        }
    }
    val current = preview
    if (current == null) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(R.string.time_edit)) },
            text = { Text(stringResource(if (failed) R.string.time_edit_unavailable else R.string.ux_loading)) },
            confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    } else {
        TimeEditDialog(current, busy, failed, onDismiss = { if (!busy) open = false }) { end ->
            busy = true
            scope.launch {
                try {
                    vm.save(current, end)
                    open = false
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    failed = true
                } finally {
                    busy = false
                }
            }
        }
    }
}

@Composable
private fun TimeEditDialog(
    edit: TimeEdit, busy: Boolean, failed: Boolean, onDismiss: () -> Unit, onSave: (Long) -> Unit,
) {
    val w = edit.window
    fun local(end: Long) = Instant.ofEpochMilli(end).atZone(edit.zone)
    fun format(end: Long) = Format.dateTime(end, edit.zone)
    val initial = Format.hoursMinutes(w.end - w.start)
    var clock by rememberSaveable { mutableStateOf(false) }
    var hours by rememberSaveable { mutableStateOf(initial.first.toString()) }
    var minutes by rememberSaveable { mutableStateOf(initial.second.toString().padStart(2, '0')) }
    var date by rememberSaveable { mutableStateOf(local(w.end).toLocalDate().toString()) }
    // Preserve seconds/milliseconds exactly on opening, mode switch, suggestion and undo.
    var exact by rememberSaveable { mutableStateOf<Long?>(w.end) }
    val end = exact ?: timeFromInput(w.start, edit.zone, hours, minutes, date.trim().takeIf { clock })
    val problem = end?.let { edit.problem(it, System.currentTimeMillis()) }
    fun select(value: Long, useClock: Boolean = clock) {
        val local = local(value)
        val duration = Format.hoursMinutes(value - w.start)
        clock = useClock
        date = local.toLocalDate().toString()
        hours = if (clock) local.hour.toString().padStart(2, '0') else duration.first.toString()
        minutes = (if (clock) local.minute else duration.second).toString().padStart(2, '0')
        exact = value
    }
    val hints = listOf(
        R.string.time_edit_last_set to edit.lastSet,
        R.string.time_edit_last_movement to edit.lastMovement,
        R.string.time_edit_last_pulse to edit.lastPulse,
    ).filter { (_, time) -> time != null && time > w.start && time < w.end - 60_000L }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(decorFitsSystemWindows = false),
        modifier = Modifier.systemBarsPadding().imePadding(),
        title = { Text(stringResource(R.string.time_edit)) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.time_edit_start, format(w.start)))
                Text(stringResource(R.string.time_edit_before, format(w.end), Format.duration(w.end - w.start)))
                if (edit.owner != null) Muted(stringResource(R.string.time_edit_part))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip(!clock, { select(end ?: w.end, false) }, { Text(stringResource(R.string.time_edit_duration)) })
                    ChoiceChip(clock, { select(end ?: w.end, true) }, { Text(stringResource(R.string.time_edit_end)) })
                }
                if (clock) DateField(stringResource(R.string.time_edit_date), date, { exact = null; date = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimePartField(stringResource(R.string.time_edit_hours), hours, Modifier.weight(1f)) {
                        exact = null
                        hours = it.take(if (clock) 2 else 4)
                    }
                    TimePartField(stringResource(R.string.time_edit_minutes), minutes, Modifier.weight(1f)) {
                        exact = null
                        minutes = it.take(2)
                    }
                }
                when {
                    end == null || problem != null -> Text(
                        stringResource(
                            when (problem) {
                                TimeProblem.EMPTY -> R.string.time_edit_positive
                                TimeProblem.RECORDED -> R.string.time_edit_recorded
                                TimeProblem.TOO_LONG -> R.string.time_edit_max
                                TimeProblem.FUTURE -> R.string.time_edit_future
                                TimeProblem.LATER_MOVEMENT -> R.string.time_edit_split
                                TimeProblem.AFTER_PARENT -> R.string.time_edit_parent
                                null -> if (clock) R.string.time_edit_clock_invalid else R.string.time_edit_invalid
                            },
                        ),
                        color = MaterialTheme.colorScheme.error,
                    )
                    else -> {
                        Text(
                            stringResource(R.string.time_edit_after, format(end), Format.duration(end - w.start)),
                            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (edit.overlapsExtension(end)) {
                            Text(
                                stringResource(R.string.time_edit_overlap, format(requireNotNull(edit.otherStart))),
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                        if (edit.lastSet != null && edit.lastSet > end) Muted(stringResource(R.string.time_edit_sets))
                        if (edit.parts.any { !it.pulseOnly && it.window.end > end }) Muted(stringResource(R.string.time_edit_trim_parts))
                    }
                }
                if (failed) Text(stringResource(R.string.time_edit_stale), color = MaterialTheme.colorScheme.error)
                if (w.edited && (edit.parentEnd == null || w.original <= edit.parentEnd)) {
                    TextButton(onClick = { select(w.original) }) {
                        Text(stringResource(R.string.time_edit_restore, Format.duration(w.original - w.start)))
                    }
                }
                if (edit.parentEnd != null && w.original > edit.parentEnd) Muted(stringResource(R.string.time_edit_parent))
                if (hints.isNotEmpty()) {
                    Muted(stringResource(R.string.time_edit_hints))
                    hints.forEach { (label, instant) ->
                        if (instant != null) TextButton(onClick = { select(instant) }) {
                            Text(stringResource(label, Format.time(instant, edit.zone)))
                        }
                    }
                }
                if (!edit.manual) Muted(stringResource(R.string.time_edit_keep))
            }
        },
        confirmButton = {
            Button(
                onClick = { if (end != null) onSave(end) },
                enabled = !busy && !failed && end != null && end != w.end && problem == null,
            ) { Text(stringResource(if (busy) R.string.time_edit_saving else R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Replacing an existing duration should take one tap and the new digits. */
@Composable
private fun TimePartField(label: String, digits: String, modifier: Modifier, change: (String) -> Unit) {
    var selection by remember { mutableStateOf(TextRange.Zero) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(focused) {
        if (focused) selection = TextRange(0, digits.length)
    }
    OutlinedTextField(
        value = TextFieldValue(digits, selection),
        onValueChange = { next ->
            selection = next.selection
            // Moving the cursor alone must preserve the exact stored time, including seconds.
            if (next.text != digits && next.text.all(Char::isDigit)) change(next.text)
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier.onFocusChanged { focused = it.hasFocus }.then(rememberKeepAboveKeyboard(below = 48.dp)),
    )
}
