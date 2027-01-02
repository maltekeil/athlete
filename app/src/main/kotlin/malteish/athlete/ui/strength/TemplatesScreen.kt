package malteish.athlete.ui.strength

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import malteish.athlete.R
import malteish.athlete.ui.ListControls
import malteish.athlete.ui.ListOrder
import malteish.athlete.ui.nameOrder
import malteish.athlete.ui.searchTerms
import malteish.athlete.data.TrainingLog
import malteish.athlete.plan.Activity
import malteish.athlete.plan.Routine
import malteish.athlete.strength.asRoutine
import malteish.athlete.ui.AppViewModel
import malteish.athlete.ui.ChoiceChip
import malteish.athlete.ui.Disclosure
import malteish.athlete.ui.Muted
import malteish.athlete.ui.NavigationRow
import malteish.athlete.ui.Navigator
import malteish.athlete.ui.Route
import malteish.athlete.ui.SectionCard
import malteish.athlete.ui.SectionHeading
import malteish.athlete.ui.health.rememberToday
import malteish.athlete.ui.names
import malteish.athlete.ui.plan.DayPicker
import malteish.athlete.ui.plan.dated
import malteish.athlete.ui.plan.nextDays

/**
 * "Vorlagen": every template in one list, and what belongs to it. Routines and the older strength templates are stored
 * differently but look the same here; each opens in its own editor. New ones are routines.
 */
@Composable
fun TemplatesScreen(app: AppViewModel, vm: StrengthViewModel, navigator: Navigator, unified: UnifiedViewModel = viewModel()) {
    val data by vm.data.collectAsStateWithLifecycle()
    val morning by app.morningLive.collectAsStateWithLifecycle()
    val live by app.live.collectAsStateWithLifecycle()
    val saved by unified.routines.collectAsStateWithLifecycle()
    val history by unified.history.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var order by rememberSaveable { mutableStateOf(ListOrder.AZ) }
    val terms = remember(query) { searchTerms(query) }
    var manual by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<List<Routine>?>(null) }
    var pasteProblem by remember { mutableStateOf<PastedPlan.Problem?>(null) }
    val today = rememberToday()
    val active = vm.active(data)
    val moving = live.sessionId != null && live.part?.pulseOnly != true
    val free = data != null && active == null && live.sessionId == null && morning.measurementId == null
    val (archived, templates) = data?.templates.orEmpty().sortedBy { it.name.lowercase() }.partition { it.archived }
    val routines = saved.filter { it.owner == null }
    val catalogue = remember(data?.exercises) { vm.catalogue(data) }
    val lang = catalogueLanguage()
    val write = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) unified.export(uri, routines.map { it.routine })
    }
    val read = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) unified.preview(uri) { preview = it }
    }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            morning.measurementId != null -> NavigationRow(
                stringResource(R.string.morning_running), stringResource(R.string.strength_blocked_by_recording), R.drawable.ic_sunrise,
            ) { navigator.push(Route.Morning) }
            active != null || moving -> BigButton(stringResource(R.string.unified_continue), onClick = {
                navigator.push(if (moving || active == null) Route.Live else Route.Workout(active.id))
            })
        }
        OutlinedButton(onClick = { navigator.push(Route.RoutineEdit("")) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(stringResource(R.string.unified_new))
        }
        if (data != null && routines.isEmpty() && templates.isEmpty()) Muted(stringResource(R.string.templates_none))
        if (routines.isNotEmpty() || templates.isNotEmpty() || archived.isNotEmpty()) {
            ListControls(query, { query = it }, order, listOf(ListOrder.AZ, ListOrder.ZA, ListOrder.SIZE)) { order = it }
        }
        fun matches(name: String, contents: String) = terms.all {
            name.contains(it, ignoreCase = true) || contents.contains(it, ignoreCase = true)
        }
        val cards = routines.mapNotNull { row ->
            val contents = row.routine.names(catalogue, lang)
            if (!matches(row.routine.name, contents)) return@mapNotNull null
            Triple(row.routine.name, row.routine.exercises.size, @Composable {
                TemplateCard(
                    row.routine.name, contents, nextDays(row.routine.dates, today), free,
                    onEdit = { navigator.push(Route.RoutineEdit(row.id)) }, onDays = { choosing = row.id },
                    onPast = { navigator.push(Route.TemplatePast(row.id)) }.takeIf { history?.hasPast(row.id) == true },
                ) { unified.start(row) { navigator.training(it) } }
            })
        } + templates.mapNotNull { template ->
            val contents = template.items.joinToString(" · ") { catalogue[it.exerciseRef]?.name(lang) ?: it.exerciseRef }
            if (!matches(template.name, contents)) return@mapNotNull null
            Triple(template.name, template.items.size, @Composable {
                TemplateCard(
                    template.name, contents, null, free,
                    onEdit = { navigator.push(Route.TemplateEdit(template.id)) }, onDays = { choosing = template.id }.takeIf { template.items.isNotEmpty() },
                ) { vm.start(template) { navigator.training(it) } }
            })
        }
        val names = nameOrder<Triple<String, Int, @Composable () -> Unit>>(lang, order) { it.first }
        val sorted = if (order == ListOrder.SIZE) cards.sortedWith(names).sortedByDescending { it.second } else cards.sortedWith(names)
        sorted.forEach { it.third() }
        val visibleArchived = archived.filter { t ->
            matches(t.name, t.items.joinToString(" · ") { catalogue[it.exerciseRef]?.name(lang) ?: it.exerciseRef })
        }.sortedWith(nameOrder(lang, order) { it.name })
        if (terms.isNotEmpty() && cards.isEmpty() && visibleArchived.isEmpty()) Muted(stringResource(R.string.list_order_none))
        SectionHeading(stringResource(R.string.ux_other_options))
        NavigationRow(stringResource(R.string.strength_repeat), stringResource(R.string.strength_repeat_hint), R.drawable.ic_clock) { navigator.push(Route.Sessions()) }
        NavigationRow(stringResource(R.string.strength_catalogue), icon = R.drawable.ic_book) { navigator.push(Route.Catalogue) }
        NavigationRow(stringResource(R.string.strength_add_past), icon = R.drawable.ic_note) { manual = true }
        Disclosure(stringResource(R.string.template_files), icon = R.drawable.ic_sliders) {
            NavigationRow(stringResource(R.string.unified_import)) { read.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
            NavigationRow(stringResource(R.string.paste_import)) {
                unified.previewPasted { pasted ->
                    when (pasted) {
                        is PastedPlan.Read -> preview = pasted.routines
                        is PastedPlan.Problem -> pasteProblem = pasted
                    }
                }
            }
            if (routines.isNotEmpty()) NavigationRow(stringResource(R.string.unified_export)) { write.launch("athlete-training-$today.json") }
            NavigationRow(stringResource(R.string.strength_data_title)) { navigator.push(Route.StrengthData) }
        }
        val ended = history?.ended.orEmpty().filter { matches(it.routine.name, it.routine.names(catalogue, lang)) }
            .sortedWith(nameOrder(lang, order) { it.routine.name })
        if (ended.isNotEmpty()) Disclosure(stringResource(R.string.template_ended)) {
            ended.forEach { version -> NavigationRow(version.routine.name, period(version)) { navigator.push(Route.TemplatePast(version.id)) } }
        }
        if (visibleArchived.isNotEmpty()) Disclosure(stringResource(R.string.template_archived)) {
            (if (order == ListOrder.SIZE) visibleArchived.sortedByDescending { it.items.size } else visibleArchived).forEach { t -> NavigationRow(t.name) { navigator.push(Route.TemplateEdit(t.id)) } }
        }
    }
    if (manual) ManualWorkoutDialog(onDismiss = { manual = false }) { date, time, minutes ->
        manual = false
        vm.createManual(date, time, minutes) { navigator.push(Route.Workout(it)) }
    }
    choosing?.let { id ->
        val routine = routines.firstOrNull { it.id == id }
        val template = templates.firstOrNull { it.id == id }
        if (routine != null || template != null) DaysDialog(
            routine?.routine?.name ?: template!!.name, routine?.routine?.dates.orEmpty(), today, copies = routine == null, onDismiss = { choosing = null },
        ) { dates ->
            choosing = null
            unified.save(listOf(routine?.routine?.copy(dates = dates) ?: template!!.dated(dates)), routine?.id)
        }
    }
    pasteProblem?.let { problem ->
        AlertDialog(
            onDismissRequest = { pasteProblem = null },
            title = { Text(stringResource(R.string.paste_failed)) },
            text = { Text(stringResource(problem.message)) },
            confirmButton = { TextButton(onClick = { pasteProblem = null }) { Text(stringResource(android.R.string.ok)) } },
        )
    }
    preview?.let { candidates ->
        val existing = remember(candidates, saved) { replaceable(candidates, saved) }
        var replace by remember(candidates) { mutableStateOf(emptySet<String>()) }
        val items = candidates.zip(existing) { new, old -> if (old != null && old.id in replace) old.id to new.replacing(old.routine) else null to new }
        AlertDialog(
            onDismissRequest = { preview = null }, title = { Text(stringResource(R.string.unified_preview)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    val matches = existing.filterNotNull().map { it.id }.toSet()
                    if (matches.size > 1) TextButton(onClick = { replace = matches }, enabled = replace != matches) {
                        Text(stringResource(R.string.import_replace_all))
                    }
                    items.zip(existing) { (_, routine), old ->
                        Text(routine.name, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
                        if (old != null) {
                            Muted(stringResource(R.string.import_exists))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ChoiceChip(old.id !in replace, { replace = replace - old.id }, { Text(stringResource(R.string.import_copy)) })
                                ChoiceChip(old.id in replace, { replace = replace + old.id }, { Text(stringResource(R.string.import_replace)) })
                            }
                        }
                        nextDays(routine.dates, today)?.let { Muted(it) }
                        Text(routine.names(catalogue, lang))
                    }
                }
            },
            // Closing first keeps a second tap from importing everything twice.
            confirmButton = { TextButton(onClick = { preview = null; unified.import(items) }) { Text(stringResource(R.string.action_save)) } },
            dismissButton = { TextButton(onClick = { preview = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun TemplateCard(
    name: String, content: String, days: String?, enabled: Boolean, onEdit: () -> Unit, onDays: (() -> Unit)?,
    onPast: (() -> Unit)? = null, onStart: () -> Unit,
) = SectionCard(name) {
    Muted(content)
    if (days != null) Text(days, style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onStart, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.ux_attempt_start)) }
        TextButton(onClick = onEdit, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.unified_edit)) }
        if (onDays != null) TextButton(onClick = onDays, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.template_days)) }
        if (onPast != null) TextButton(onClick = onPast, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.template_past)) }
    }
}

/** Days of a template by tapping them. [copies]: an older strength template cannot hold days, so a copy gets them. */
@Composable
private fun DaysDialog(name: String, dates: List<String>, today: LocalDate, copies: Boolean, onDismiss: () -> Unit, onSave: (List<String>) -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(dates) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DayPicker(chosen.map(LocalDate::parse).toSet(), today) { days ->
                    if (days.size <= Routine.MAX_DATES) chosen = days.sorted().map { it.toString() }
                }
                if (copies) Muted(stringResource(R.string.template_days_copy_hint))
            }
        },
        confirmButton = { TextButton(enabled = !copies || chosen.isNotEmpty(), onClick = { onSave(chosen) }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Names a finished training and saves it as a template, movements included. */
@Composable
internal fun SaveAsTemplateDialog(
    activity: Activity, initial: String, log: TrainingLog, unified: UnifiedViewModel, onDismiss: () -> Unit, onSaved: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.strength_save_as_template)) },
        text = { OutlinedTextField(name, { name = it.take(200) }, label = { Text(stringResource(R.string.strength_template_name)) }, singleLine = true) },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                onDismiss()
                unified.save(listOf(activity.asRoutine(name.trim(), log)), done = onSaved)
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
