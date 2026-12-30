package malteish.athlete.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import malteish.athlete.R
import malteish.athlete.history.*
import malteish.athlete.plan.MeasurementProfile
import malteish.athlete.strength.*
import malteish.athlete.ui.strength.profileName

@Composable
internal fun CsvEditor(
    state: HistoryState.Edit, enabled: Boolean, change: (CsvDraft) -> Unit,
    preview: (CsvDraft) -> Unit, cancel: () -> Unit,
) {
    val draft = state.draft
    val days = remember(draft.records) { draft.records.groupBy { it.day } }
    val duplicates = remember(draft.rows) {
        val seen = mutableSetOf<CsvRow>()
        draft.rows.filterNot { seen.add(it.copy(line = 0, journal = null)) }.map { it.line }.toSet()
    }
    val keys = remember(draft.rows) { draft.rows.map { it.key }.distinct() }
    var selecting by remember { mutableStateOf<Pair<CsvKey, Int?>?>(null) }
    Dialog(cancel, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(16.dp)) {
                Text(stringResource(R.string.csv_edit), style = MaterialTheme.typography.titleLarge)
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (keys.isNotEmpty()) item {
                        OutlinedTextField(draft.zone, { change(draft.copy(zone = it)) },
                            label = { Text(stringResource(R.string.csv_zone)) }, singleLine = true)
                    }
                    items(keys) { key ->
                        val choice = draft.choices[key]
                        OutlinedButton({ selecting = key to null }, Modifier.fillMaxWidth()) {
                            Column {
                                Text(key.name + " → " + (choice?.name ?: stringResource(R.string.csv_assign)))
                                Text((if (key.strength) "Kraft" else "Ausdauer") + " · " + stringResource(R.string.csv_all))
                                choice?.profile?.let { Text(profileName(it) + if (choice.side) " · " + stringResource(R.string.strength_kg_side) else "") }
                            }
                        }
                    }
                    if (keys.any { it.strength }) item { Muted(stringResource(R.string.csv_hint)) }
                    days.forEach { (day, rows) ->
                        item { Text(day, style = MaterialTheme.typography.titleMedium) }
                        if (day in draft.previous) item {
                            val options = rows.mapNotNull { row -> row.journal?.let { "#${row.line}" to it } }.distinctBy { it.second }
                            val previous = draft.previous[day]
                            fun select(note: String) = change(draft.copy(notes = draft.notes + (day to note)))
                            if (previous != null) TextButton({ select(previous) }) {
                                Text(stringResource(R.string.csv_existing) + " · $previous")
                            }
                            if (options.size > 1 || previous != null) {
                                for ((line, note) in options) TextButton({ select(note) }) { Text("$line · $note") }
                            }
                            OutlinedTextField(draft.notes[day].orEmpty(),
                                { change(draft.copy(notes = draft.notes + (day to it))) },
                                Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.csv_journal)) },
                                isError = draft.notes[day].isNullOrBlank())
                        }
                        items(rows.filterIsInstance<CsvRow>()) { row ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp)) {
                                    Muted(stringResource(R.string.csv_row, row.line) + " · " + row.time.orEmpty())
                                    Text(row.key.name + " → " + (draft.target(row)?.name ?: "…"))
                                    if (row.line in duplicates) Text(stringResource(R.string.csv_duplicate))
                                    if (!row.key.strength) {
                                        if (row.seconds == null) Text(stringResource(R.string.csv_calendar))
                                        val outside = row.line in draft.outdoor
                                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                            Text(stringResource(R.string.history_indoor))
                                            Switch(outside, {
                                                change(draft.copy(outdoor = if (it) draft.outdoor + row.line else draft.outdoor - row.line))
                                            }, Modifier.padding(horizontal = 8.dp))
                                            Text(stringResource(R.string.history_outdoor))
                                        }
                                    }
                                    row.seconds?.let { Text(Format.duration(it * 1000L)) }
                                    row.metres?.let { Text("${it.toPlainString()} m") }
                                    if (row.key.strength) {
                                        Text(row.sets.mapIndexed { index, set ->
                                            "#${index + 1} " + listOfNotNull(set.loadMilli?.let { "${formatMilli(it)} kg" },
                                                set.reps?.let { "$it ×" }).joinToString(" · ")
                                        }.joinToString("   "))
                                        OutlinedTextField(draft.group(row),
                                            { change(draft.copy(groups = draft.groups + (row.line to it))) },
                                            label = { Text(stringResource(R.string.csv_group)) }, singleLine = true)
                                    }
                                    row.note?.let { Text(it) }
                                    TextButton({ selecting = row.key to row.line }) { Text(stringResource(R.string.csv_one)) }
                                }
                            }
                        }
                    }
                }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, maxLines = 4) }
                Row {
                    TextButton(cancel) { Text(stringResource(R.string.action_cancel)) }
                    Button({ preview(draft) }, enabled = enabled) { Text(stringResource(R.string.history_preview)) }
                }
            }
        }
        selecting?.let { (key, line) ->
            CsvChooser(draft, key, { selecting = null }) { target ->
                if (line == null) change(draft.copy(choices = draft.choices + (key to target),
                    exceptions = draft.exceptions - draft.rows.filter { it.key == key }.map { it.line }.toSet()))
                else change(draft.copy(exceptions = draft.exceptions + (line to target)))
                selecting = null
            }
        }
    }
}

@Composable
private fun CsvChooser(draft: CsvDraft, key: CsvKey, close: () -> Unit, choose: (CsvTarget) -> Unit) {
    var search by remember { mutableStateOf("") }
    var side by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = close, title = { Text(key.name) },
        confirmButton = { TextButton(close) { Text(stringResource(R.string.action_cancel)) } },
        text = {
            LazyColumn {
                if (key.strength) {
                    item {
                        OutlinedTextField(search, { search = it }, label = { Text(stringResource(R.string.strength_search)) })
                    }
                    if (draft.catalogue[key.create().ref] == null) {
                        item {
                            Text(stringResource(R.string.csv_new))
                            Row {
                                Checkbox(side, { side = it })
                                Text(stringResource(if (side) R.string.strength_convention_per_side else R.string.strength_convention_total))
                            }
                        }
                        items(MeasurementProfile.entries.filter { it != MeasurementProfile.MACHINE_LEVEL }) { profile ->
                            TextButton({ choose(key.create(profile, side && loadUnit(profile) == "kg")) }) {
                                Text(stringResource(R.string.csv_new) + " · " + profileName(profile))
                            }
                        }
                    }
                    items(draft.catalogue.search(search, "de")) { exercise ->
                        TextButton({ choose(exercise.target()) }) {
                            Text(exercise.name("de") + " · " + profileName(exercise.profile) + "\n" + exercise.ref)
                        }
                    }
                } else {
                    if (key.name !in draft.names) item {
                        TextButton({ choose(key.create()) }) { Text(stringResource(R.string.csv_new) + " · " + key.name) }
                    }
                    items(sports.map { CsvTarget(it.key, it.value) } + draft.names.map { CsvTarget(it, "other") }) {
                        TextButton({ choose(it) }) { Text(it.name) }
                    }
                }
            }
        })
}
