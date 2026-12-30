package malteish.athlete.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import malteish.athlete.R
import malteish.athlete.data.AppDatabase
import malteish.athlete.plan.ACTIVITY_ENDURANCE
import malteish.athlete.plan.ACTIVITY_STRENGTH
import malteish.athlete.plan.ActivityRef
import malteish.athlete.plan.Combination
import malteish.athlete.plan.Division
import malteish.athlete.plan.ROWING
import malteish.athlete.plan.STRENGTH_BLOCK
import malteish.athlete.plan.StoredWeekUpdater
import malteish.athlete.plan.StructureChoices
import malteish.athlete.plan.StructureProblem
import malteish.athlete.plan.StructureSource
import malteish.athlete.plan.TrainingStructureStore
import malteish.athlete.recording.RawStreamStore

@HiltViewModel
internal class TrainingStructureViewModel @Inject constructor(
    db: AppDatabase,
    weeks: StoredWeekUpdater,
    raw: RawStreamStore,
    @param:ApplicationContext private val context: Context,
) : ViewModel() {
    private val store = TrainingStructureStore(db, weeks, raw::sessionBytes)
    private var loading: Job? = null
    var merging by mutableStateOf<Boolean?>(null)
        private set
    var choices by mutableStateOf<StructureChoices?>(null)
        private set
    var failure by mutableStateOf<StructureProblem?>(null)
        private set
    var saving by mutableStateOf(false)
        private set
    var split by mutableStateOf<Division?>(null)
    var merge by mutableStateOf<Combination?>(null)

    fun close() {
        if (saving) return
        loading?.cancel()
        merging = null
        choices = null
        failure = null
        split = null
        merge = null
    }

    fun open(ref: ActivityRef, combine: Boolean) {
        if (merging != null) return
        merging = combine
        loading = viewModelScope.launch {
            try {
                choices = withContext(Dispatchers.IO) { store.open(ref, combine) }
                if (choices == null) failure = StructureProblem.CHANGED
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failure = StructureProblem.STORAGE
            }
        }
    }

    fun confirm(onDone: () -> Unit) {
        val division = split
        val combination = merge
        if (saving || failure != null || (division == null && combination == null)) return
        saving = true
        viewModelScope.launch {
            val success = try {
                withContext(Dispatchers.IO) {
                    if (division != null) store.split(division) else store.merge(requireNotNull(combination))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failure = StructureProblem.STORAGE
                false
            } finally {
                saving = false
            }
            if (success) {
                close()
                Toast.makeText(context, if (division != null) R.string.structure_split_saved else R.string.structure_merge_saved, Toast.LENGTH_LONG).show()
                onDone()
            } else if (failure == null) failure = StructureProblem.CHANGED
        }
    }
}

@Composable
internal fun TrainingStructureEditor(id: String, strength: Boolean, onDone: () -> Unit) {
    val ref = ActivityRef(if (strength) ACTIVITY_STRENGTH else ACTIVITY_ENDURANCE, id)
    val vm: TrainingStructureViewModel = viewModel(key = "structure-$strength-$id")
    OutlinedButton(onClick = { vm.open(ref, false) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.structure_split)) }
    OutlinedButton(onClick = { vm.open(ref, true) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.structure_merge)) }
    val merging = vm.merging ?: return
    val choices = vm.choices
    val split = vm.split
    val merge = vm.merge
    val preview = split != null || merge != null
    val failed = vm.failure ?: choices?.source?.problem
    val problem = failed ?: split?.problem ?: merge?.problem
    val title = if (merging) R.string.structure_merge else R.string.structure_split
    AlertDialog(
        onDismissRequest = vm::close,
        title = { Text(stringResource(if (preview) R.string.structure_preview else title)) },
        text = {
            key(preview, failed) {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when {
                        failed != null -> Text(stringResource(failed.message()))
                        choices == null || vm.saving -> CircularProgressIndicator()
                        split != null -> SplitPreview(split) { vm.split = split.copy(planSecond = !split.planSecond) }
                        merge != null -> MergePreview(merge)
                        merging -> {
                            TrainingLine(choices.source)
                            HorizontalDivider()
                            Text(stringResource(if (choices.neighbours.isEmpty()) R.string.structure_none else R.string.structure_choose))
                            for (other in choices.neighbours) {
                                OutlinedButton({ vm.merge = Combination(choices.source, other) }, Modifier.fillMaxWidth()) {
                                    TrainingLine(other)
                                }
                            }
                        }
                        else -> CutPicker(choices.source) { vm.split = it }
                    }
                    if (preview && failed == null && !vm.saving) {
                        if (problem != null) Text(stringResource(problem.message()), color = MaterialTheme.colorScheme.error)
                        else Muted(stringResource(R.string.structure_final))
                    }
                }
            }
        },
        confirmButton = {
            if (preview && problem == null) {
                Button(onClick = { vm.confirm(onDone) }, enabled = !vm.saving) { Text(stringResource(title)) }
            }
        },
        dismissButton = {
            if (preview && failed == null) {
                TextButton(onClick = { vm.split = null; vm.merge = null }, enabled = !vm.saving) {
                    Text(stringResource(R.string.action_back))
                }
            } else {
                TextButton(onClick = vm::close, enabled = !vm.saving) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

@Composable
private fun TrainingLine(source: StructureSource) {
    val zone = runCatching { ZoneId.of(source.header.timeZone) }.getOrDefault(ZoneId.of("UTC"))
    Column {
        Text(Format.dateTime(source.start, zone) + " · " + Format.duration(source.end - source.start))
        Text(contentLabel(source.counted.size, source.moves.size))
        val sports = source.moves.map { if (it.part?.rowing == true) ROWING else it.row.activity ?: it.row.sport }.distinct()
        if (sports.isNotEmpty()) Text(sports.map { movementTitle(it) }.joinToString(" · "))
        source.planName?.let { Text(stringResource(R.string.structure_plan, it)) }
    }
}

@Composable
private fun contentLabel(sets: Int, moves: Int): String = stringResource(R.string.structure_content, sets, moves)

@Composable
private fun CutPicker(source: StructureSource, select: (Division) -> Unit) {
    TrainingLine(source)
    HorizontalDivider()
    val alone = source.moves.singleOrNull()?.takeIf { source.sets.isEmpty() }
    val blocked = alone?.cannotDivide
    if (blocked != null) {
        Text(stringResource(blocked.message()))
        return
    }
    val zone = ZoneId.of(source.header.timeZone)
    val cuts = remember(source) {
        source.suggestions.filter { source.divide(it).problem != StructureProblem.NO_CONTENT }
    }
    if (cuts.isNotEmpty()) {
        Text(stringResource(R.string.structure_boundary))
        for (at in cuts) {
            val set = source.counted.lastOrNull { !it.addedLater && it.confirmedUtcMs == at }
            val events = source.moves.flatMap { it.boundaries }.filter { it.utcMs == at }
            val label = when {
                events.any { it.type == "LAP" } -> stringResource(R.string.structure_lap)
                events.any { it.type == "RESUME" || it.type == "CONTINUE" } -> stringResource(R.string.structure_resume)
                source.moves.any { it.end == at } -> stringResource(R.string.structure_move_end)
                source.moves.any { it.start == at } -> stringResource(R.string.structure_move_start)
                source.spans.any { it.endMs == at && it.id.startsWith(STRENGTH_BLOCK) } -> stringResource(R.string.structure_block)
                set != null -> source.name(set.entryId) + " · " + stringResource(
                    R.string.structure_set, source.counted.count { it.entryId == set.entryId && it.position <= set.position },
                )
                else -> stringResource(R.string.structure_boundary)
            }
            OutlinedButton({ select(source.divide(at)) }, Modifier.fillMaxWidth()) {
                Text(label + " · " + Format.time(at, zone))
            }
        }
    }
    if (source.manualOrder || source.moves.any { it.cannotDivide == null }) {
        var minutes by remember { mutableStateOf("") }
        var seconds by remember { mutableStateOf("") }
        var after by remember { mutableStateOf("") }
        if (source.manualOrder) {
            if (source.sets.size < 2) {
                Text(stringResource(R.string.structure_empty))
                return
            }
            Text(stringResource(R.string.structure_manual, source.sets.size))
            var preceding = 0
            for ((entry, group) in source.sets.groupBy { it.entryId }) {
                Text("${preceding + 1}–${preceding + group.size} · " + source.name(entry))
                preceding += group.size
            }
            NumericInput(R.string.structure_after, after, { after = it })
        }
        Text(stringResource(R.string.structure_elapsed))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumericInput(R.string.structure_minutes, minutes, { minutes = it }, Modifier.weight(1f))
            NumericInput(R.string.structure_seconds, seconds, { seconds = it }, Modifier.weight(1f))
        }
        val s = seconds.toLongOrNull() ?: 0
        val offset = ((minutes.toLongOrNull() ?: 0) * 60 + s) * 1000
        val index = after.toIntOrNull()
        val valid = s < 60 && offset in 1 until (source.end - source.start) &&
            (!source.manualOrder || (index != null && index in 1 until source.sets.size))
        if (seconds.isNotEmpty() || minutes.isNotEmpty()) {
            if (!valid) Muted(stringResource(R.string.structure_bad_cut))
        }
        Button({ select(source.divide(source.start + offset, index)) }, enabled = valid) { Text(stringResource(R.string.structure_preview)) }
    } else if (cuts.isEmpty()) Text(stringResource(R.string.structure_empty))
}

@Composable
private fun NumericInput(label: Int, value: String, change: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value, { next -> if (next.length <= 7 && next.all(Char::isDigit)) change(next) },
        modifier, label = { Text(stringResource(label)) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@Composable
private fun SplitPreview(split: Division, changeTarget: () -> Unit) {
    val source = split.source
    val zone = ZoneId.of(source.header.timeZone)
    Text(stringResource(R.string.structure_at, source.localDate(split.at), Format.time(split.at, zone)))
    if (split.problem != null) return
    val right = source.counted.count { it.id in split.rightSets }
    Text(stringResource(R.string.structure_first, Format.duration(split.at - source.start)))
    Text(contentLabel(source.counted.size - right, source.moves.count { it.start < split.at }))
    if (!split.planSecond) source.planName?.let { Text(stringResource(R.string.structure_plan, it)) }
    HorizontalDivider()
    Text(stringResource(R.string.structure_second, Format.duration(source.end - split.at)))
    Text(contentLabel(right, source.moves.count { it.end > split.at }))
    if (split.planSecond) source.planName?.let { Text(stringResource(R.string.structure_plan, it)) }
    if (source.assigned) {
        TextButton(onClick = changeTarget) {
            Text(stringResource(if (split.planSecond) R.string.structure_target_first else R.string.structure_target_second))
        }
    }
    Text(stringResource(R.string.structure_split_info))
    if (source.sets.any { it.addedLater } && !source.manualOrder) Muted(stringResource(R.string.structure_later))
    if (split.splitsRecording) Text(stringResource(R.string.structure_recording))
}

@Composable
private fun MergePreview(merge: Combination) {
    TrainingLine(merge.first)
    if (merge.gap > 0) Text(stringResource(R.string.structure_pause, Format.duration(merge.gap)))
    TrainingLine(merge.last)
    if (merge.problem != null) return
    HorizontalDivider()
    Text(stringResource(R.string.structure_result, Format.duration(merge.last.end - merge.first.start), merge.first.header.localDate))
    Text(contentLabel(merge.both.sumOf { it.counted.size }, merge.both.sumOf { it.moves.size }))
    merge.both.firstNotNullOfOrNull { it.planName }?.let { Text(stringResource(R.string.structure_plan, it)) }
    Text(stringResource(R.string.structure_merge_info))
    if (merge.both.any { it.rating != null }) Text(stringResource(R.string.structure_rating))
    if (merge.both.any { it.legacyTime }) Text(stringResource(R.string.structure_legacy))
}

private fun StructureProblem.message() = when (this) {
    StructureProblem.CHANGED -> R.string.structure_changed
    StructureProblem.TIME_EDIT -> R.string.structure_time_edit
    StructureProblem.OVERLAP -> R.string.structure_overlap
    StructureProblem.OUTSIDE_PARENT -> R.string.structure_outside_parent
    StructureProblem.TWO_PLANS -> R.string.structure_two_plans
    StructureProblem.TWO_TEMPLATES -> R.string.structure_templates
    StructureProblem.WEIGHT -> R.string.structure_weight
    StructureProblem.INVALID -> R.string.structure_invalid
    StructureProblem.NO_CONTENT -> R.string.structure_empty
    StructureProblem.NOTE_LENGTH -> R.string.structure_length
    StructureProblem.BAD_CUT -> R.string.structure_bad_cut
    StructureProblem.DROP -> R.string.structure_drop
    StructureProblem.EXTRAS -> R.string.structure_extras
    StructureProblem.LAPS -> R.string.structure_laps
    StructureProblem.RAW -> R.string.structure_raw
    StructureProblem.TOTAL -> R.string.structure_total
    StructureProblem.PROGRAM -> R.string.structure_program
    StructureProblem.TEST -> R.string.structure_test
    StructureProblem.SOURCE -> R.string.structure_source
    StructureProblem.NO_ACTIVE -> R.string.structure_active
    StructureProblem.STORAGE -> R.string.structure_failed
}
