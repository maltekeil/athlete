package malteish.athlete.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import malteish.athlete.R
import malteish.athlete.data.HistoryRow
import malteish.athlete.history.CsvDraft
import malteish.athlete.history.HistoryBatch
import malteish.athlete.history.HistoryError
import malteish.athlete.history.HistoryStore

private const val MAX_HISTORY_BYTES = 8 * 1024 * 1024

internal sealed interface HistoryState {
    data object Idle : HistoryState
    data class Edit(val draft: CsvDraft, val error: String? = null) : HistoryState
    data object Busy : HistoryState
    data class Report(val workouts: Int, val incomplete: Int, val notes: Int, val unchanged: Int, val exercises: Int, val upgrades: Int, val preview: HistoryBatch?, val draft: CsvDraft? = null, val activities: List<String> = emptyList()) : HistoryState
    data class Error(val message: Int, val field: String = "") : HistoryState
}

@HiltViewModel
class HistoryViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val store: HistoryStore,
) : ViewModel() {
    val archive = store.archive
    internal var state by mutableStateOf<HistoryState>(HistoryState.Idle)
        private set

    fun clear() { state = HistoryState.Idle }

    private fun report(batch: HistoryBatch, preview: Boolean) =
        HistoryState.Report(batch.workouts, batch.incomplete, batch.journal, batch.unchanged,
            batch.newExercises.size, batch.upgrades.size,
            batch.takeIf { preview && (it.fresh.isNotEmpty() || it.newExercises.isNotEmpty() || it.activities.isNotEmpty() ||
                it.csv?.notes.orEmpty().isNotEmpty() || it.csv?.names.orEmpty().isNotEmpty()) }, activities = batch.activities.map { it.name })

    private fun runImport(block: suspend () -> HistoryState) {
        if (state == HistoryState.Busy) return
        val edit = state as? HistoryState.Edit
        state = HistoryState.Busy
        viewModelScope.launch {
            state = try {
                withContext(Dispatchers.IO) { block() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: HistoryError) {
                edit?.copy(error = context.getString(if (e.conflict) R.string.history_conflict else R.string.history_invalid, e.location))
                    ?: HistoryState.Error(if (e.conflict) R.string.history_conflict else R.string.history_invalid, e.location)
            } catch (_: Exception) {
                HistoryState.Error(R.string.history_failed)
            }
        }
    }

    fun pick(uri: Uri) = runImport() {
        val bytes = ByteArrayOutputStream()
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (bytes.size() + count > MAX_HISTORY_BYTES) throw IOException()
                bytes.write(buffer, 0, count)
            }
        } ?: throw IOException()
        val text = bytes.toByteArray().decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF")
        if (text.trimStart().startsWith("{")) report(store.preview(text), true)
        else HistoryState.Edit(store.csv(text))
    }

    internal fun edit(draft: CsvDraft) { state = HistoryState.Edit(draft) }

    internal fun preview(draft: CsvDraft) = runImport {
        report(store.preview(draft), true).copy(draft = draft)
    }

    fun save() {
        val batch = (state as? HistoryState.Report)?.preview ?: return
        runImport { report(store.save(batch), false) }
    }

    fun delete(id: String) {
        viewModelScope.launch { archive.deleteCalendarEntry(id) }
    }
}

@Composable
fun HistoryImport(enabled: Boolean, navigator: Navigator, vm: HistoryViewModel = viewModel()) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::pick) }
    SectionCard(stringResource(R.string.history_file)) {
        Muted(stringResource(R.string.history_hint))
        when (val state = vm.state) {
            HistoryState.Idle -> Unit
            is HistoryState.Edit -> CsvEditor(state, enabled, vm::edit, vm::preview, vm::clear)
            HistoryState.Busy -> LinearProgressIndicator()
            is HistoryState.Error -> Text(stringResource(state.message, state.field), color = MaterialTheme.colorScheme.error)
            is HistoryState.Report -> {
                Text(stringResource(if (state.preview == null) R.string.history_saved else R.string.history_preview))
                Text(stringResource(R.string.history_counts, state.workouts, state.incomplete, state.notes, state.unchanged))
                if (state.exercises > 0) Text(stringResource(R.string.history_new_exercises, state.exercises))
                if (state.activities.isNotEmpty() && state.draft == null) Text(stringResource(R.string.history_new_activities, state.activities.joinToString()))
                if (state.upgrades > 0) Text(stringResource(R.string.history_upgrades, state.upgrades))
                state.preview?.csv?.let { csv ->
                    if (csv.names.isNotEmpty()) Text(stringResource(R.string.csv_new) + " · " + csv.names.joinToString())
                    state.draft?.let { draft ->
                        TextButton(onClick = { vm.edit(draft) }) { Text(stringResource(R.string.csv_edit)) }
                    }
                }
                if (state.preview != null) {
                    if (state.exercises > 0) Muted(state.preview.newExercises.joinToString(limit = 12) { if (state.draft == null) it.ref else it.name("de") })
                    val partial = state.preview.fresh.filter { !it.journal && it.row.content != null }
                    if (partial.isNotEmpty() && state.draft == null) Muted(partial.joinToString(limit = 12) { it.row.id })
                    Row {
                        Button(onClick = vm::save, enabled = enabled) { Text(stringResource(R.string.strength_import)) }
                        TextButton(onClick = vm::clear) { Text(stringResource(R.string.action_cancel)) }
                    }
                } else {
                    TextButton(onClick = { navigator.push(Route.PlanCalendar) }) { Text(stringResource(R.string.plan_calendar)) }
                }
            }
        }
        if (vm.state !is HistoryState.Edit && vm.state != HistoryState.Busy && (vm.state as? HistoryState.Report)?.preview == null) {
            OutlinedButton(onClick = { picker.launch(arrayOf("application/json", "text/*", "application/vnd.ms-excel", "application/csv", "application/octet-stream")) }, enabled = enabled) {
                Text(stringResource(R.string.history_pick))
            }
        }
    }
}

@Composable
internal fun HistoryMonths(vm: HistoryViewModel, select: (String) -> Unit) {
    val months by remember(vm) { vm.archive.months() }.collectAsStateWithLifecycle(emptyList())
    if (months.isNotEmpty()) LazyRow {
        items(months) { month -> TextButton(onClick = { select(month) }) { Text(month) } }
    }
}

@Composable
internal fun CalendarHistory(row: HistoryRow, vm: HistoryViewModel) {
    val data = remember(row) { runCatching { Json.parseToJsonElement(row.content!!).jsonObject }.getOrNull() } ?: return
    fun value(key: String) = data[key]?.jsonPrimitive?.content
    val sport = value("sport")
    val title = when (sport) {
        "walking" -> R.string.sport_walking
        "running" -> R.string.sport_running
        "cycling" -> R.string.sport_cycling
        "strength" -> R.string.training_strength
        "inline_skating" -> R.string.history_skating
        null -> R.string.history_journal
        else -> R.string.sport_other
    }
    Text(listOfNotNull(stringResource(title), value("sportName"), row.id).joinToString(" · "), style = MaterialTheme.typography.titleSmall)
    if (row.firstDay != row.lastDay) Muted("${row.firstDay} – ${row.lastDay}")
    if (sport != null) {
        val canUpgrade = sport == "strength" || value("durationSeconds") != null || value("startTime") == null
        Muted(stringResource(if (canUpgrade) R.string.history_reimport else R.string.history_incomplete))
        Text(listOfNotNull(value("startTime"), value("timeZone"), value("durationSeconds")?.let { Format.duration(it.toLong() * 1000) },
            value("distanceMeters")?.let { "$it m" }, value("rpe")?.let { "RPE $it" },
            value("outdoor")?.let { stringResource(if (it == "true") R.string.history_outdoor else R.string.history_indoor) }).joinToString(" · "))
    }
    value("note")?.let { Text(it) }
    data["exercises"]?.jsonArray?.forEach { element ->
        val entry = element.jsonObject
        Text(entry.getValue("exercise").jsonPrimitive.content)
        entry["note"]?.let { Text(it.jsonPrimitive.content) }
        entry["superset"]?.let { Text(stringResource(R.string.strength_superset_label, it.jsonPrimitive.content.toInt())) }
        entry.getValue("sets").jsonArray.forEach { set -> HistorySet(set.jsonObject) }
    }
    var removing by remember(row.id) { mutableStateOf(false) }
    TextButton(onClick = { removing = true }) { Text(stringResource(R.string.action_remove)) }
    if (removing) AlertDialog(
        onDismissRequest = { removing = false },
        title = { Text(stringResource(R.string.history_remove, row.id)) },
        confirmButton = { TextButton(onClick = { removing = false; vm.delete(row.id) }) { Text(stringResource(R.string.action_remove)) } },
        dismissButton = { TextButton(onClick = { removing = false }) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun HistorySet(set: JsonObject) {
    fun value(key: String) = set[key]?.jsonPrimitive?.content
    val load = set["load"]?.jsonObject
    val unit = load?.get("unit")?.jsonPrimitive?.content
    val unitText = if (unit == "level") stringResource(R.string.strength_unit_level) else unit
    val parts = listOfNotNull(
        load?.let { "${it["value"]} $unitText" },
        value("reps")?.let { "$it ×" },
        value("durationSeconds")?.let { "$it s" },
        value("distanceMeters")?.let { "$it m" },
        value("rir")?.let { "RIR $it" },
        stringResource(R.string.strength_flag_warmup).takeIf { value("warmup") == "true" },
        stringResource(R.string.strength_flag_drop).takeIf { value("drop") == "true" },
        stringResource(R.string.strength_flag_failure).takeIf { value("failure") == "true" },
    )
    Text(parts.joinToString(" · "))
}
