package malteish.athlete.ui.health

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.ZoneId
import malteish.athlete.R
import malteish.athlete.health.*
import malteish.athlete.ui.*
import malteish.athlete.ui.plan.DateField
import malteish.athlete.ui.plan.PlanTextField

@Composable
fun MeasurementsScreen(navigator: Navigator, vm: MeasurementsViewModel = viewModel()) {
    val book = vm.log
    val form = vm.form
    val scroll = rememberScrollState()
    LaunchedEffect(form?.id, vm.failed) { scroll.scrollTo(0) }
    var discard by rememberSaveable(form?.id) { mutableStateOf(false) }
    fun leave() {
        if (vm.busy) return
        if (form?.changed == true) discard = true else vm.form = null
    }
    BackHandler(enabled = form != null) { leave() }
    if (form != null && discard) AlertDialog(
        onDismissRequest = { discard = false },
        title = { Text(stringResource(R.string.hc_measure_discard)) },
        text = { Text(stringResource(if (form.previous?.draft == false) R.string.hc_measure_changes else R.string.hc_measure_back)) },
        confirmButton = { TextButton(onClick = { discard = false; vm.form = null }) { Text(stringResource(R.string.hc_discard)) } },
        dismissButton = { TextButton(onClick = { discard = false }) { Text(stringResource(R.string.hc_keep_edit)) } },
    )
    Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (vm.failed) {
            Text(stringResource(R.string.hc_failed_save), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = vm::load) { Text(stringResource(R.string.hc_recent)) }
        }
        if (book == null) return@Column
        if (form == null) {
            SectionCard(stringResource(R.string.hc_new_session)) {
                val weight = stringResource(Area.WEIGHT.label)
                Button(onClick = {
                    vm.form = SessionForm(null, listOf(Site(weight, "kg", area = Area.WEIGHT)))
                }, modifier = Modifier.fillMaxWidth()) { Text(weight) }
                OutlinedButton(onClick = { vm.form = SessionForm(null, emptyList()) },
                    modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.hc_new_custom)) }
                Muted(stringResource(R.string.hc_measure_intro))
            }
            if (book.activeTemplates.isNotEmpty()) SectionCard(stringResource(R.string.hc_templates)) {
                for (template in book.activeTemplates) key(template.id) {
                    NavigationRow((if (template.pinned) "★ " else "") + template.name,
                        template.sites.joinToString { it.label }, R.drawable.ic_note) {
                        vm.form = SessionForm(null, template.sites, template.id)
                    }
                }
            }
            MeasurementHistory(book, vm)
            NavigationRow(stringResource(R.string.hc_custom_trend), icon = R.drawable.ic_note) {
                navigator.push(Route.HealthTrend(Area.CUSTOM.name))
            }
            NavigationRow(stringResource(R.string.hc_weight), icon = R.drawable.ic_note) { navigator.push(Route.HealthTrend()) }
            NavigationRow(stringResource(R.string.hc_sources), icon = R.drawable.ic_sliders) { navigator.push(Route.HealthSources) }
        } else key(form.id) {
            MeasurementEditor(form, book, vm, ::leave)
        }
    }
}

@Composable
private fun MeasurementHistory(book: BodyLog, vm: MeasurementsViewModel) {
    val history = remember(book) { book.versions.groupBy { it.id }.values.sortedByDescending { it.last().time } }
    if (history.isEmpty()) return
    var limit by rememberSaveable { mutableIntStateOf(20) }
    SectionHeading(stringResource(R.string.hc_session_history))
    for (versions in history.take(limit)) key(versions.last().id) {
        val session = versions.last()
        val title = Format.dateTime(session.time, ZoneId.of(session.zoneId))
        val subtitle = when {
            session.deleted -> stringResource(R.string.hc_removed)
            session.draft -> stringResource(R.string.hc_draft)
            else -> session.trials.joinToString(" · ") { it.site.label }
        }
        Disclosure(title, summary = subtitle) {
            var remove by remember { mutableStateOf(false) }
            SessionValues(session)
            if (versions.size > 1) Disclosure(stringResource(R.string.hc_revisions, versions.size - 1)) {
                for (previous in versions.dropLast(1).asReversed()) {
                    Text(Format.dateTime(previous.saved, ZoneId.of(previous.zoneId)))
                    SessionValues(previous)
                    HorizontalDivider()
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (session.deleted) TextButton(enabled = !vm.busy, onClick = {
                    vm.record(session.copy(deleted = false, saved = System.currentTimeMillis()))
                }) { Text(stringResource(R.string.hc_restore_session)) }
                else {
                    OutlinedButton(onClick = { vm.form = SessionForm(session, emptyList()) }) { Text(stringResource(R.string.hc_edit_session)) }
                    TextButton(onClick = { remove = true }) { Text(stringResource(R.string.hc_delete)) }
                }
            }
            if (remove) ConfirmRemoval(R.string.hc_session_delete, { remove = false }) {
                remove = false
                vm.record(session.copy(deleted = true, saved = System.currentTimeMillis()))
            }
        }
    }
    if (limit < history.size) TextButton(onClick = { limit += 20 }) { Text(stringResource(R.string.hc_more_sessions)) }
    if (book.current.any { !it.draft }) HealthCsv(R.string.hc_trials_csv, R.string.hc_trials_hint, "athlete-measurements.csv") {
        attemptsTable(book)
    }
}

@Composable
internal fun SessionValues(session: BodySession) {
    val locale = LocalConfiguration.current.locales[0]
    for (trial in session.trials) {
        val item = trial.site
        Text(item.label, style = MaterialTheme.typography.titleSmall)
        if (item.description.isNotBlank()) Muted(item.description)
        for ((i, attempt) in trial.attempts.withIndex()) {
            val prefix = when {
                trial.selected == attempt.id -> "✓ "
                !attempt.included -> "× "
                else -> ""
            }
            val value = number(attempt.value, locale) + " " + item.unit
            val note = listOfNotNull(attempt.time?.let { Format.time(it, ZoneId.of(session.zoneId)) },
                attempt.device.takeIf(String::isNotBlank), attempt.note.takeIf(String::isNotBlank)).joinToString(" · ")
            Text("$prefix${i + 1}. $value")
            if (note.isNotBlank()) Muted(note)
        }
        Result(trial)
    }
}

@Composable
private fun Result(trials: Trials) {
    val label = stringResource(if (trials.selected == null) R.string.hc_median else R.string.hc_single)
    val site = trials.site
    val locale = LocalConfiguration.current.locales[0]
    val value = trials.result?.let { String.format(locale, "%.${site.precision}f", it) + " " + site.unit } ?: "–"
    MetricRow(label, value)
}

@Composable
private fun MeasurementEditor(form: SessionForm, book: BodyLog, vm: MeasurementsViewModel, leave: () -> Unit) {
    val time = form.instant
    SectionCard(stringResource(R.string.hc_measurements_title)) {
        DateField(stringResource(R.string.hc_edit_date), form.day, { form.day = it })
        PlanTextField(stringResource(R.string.hc_session_time), form.time, { form.time = it }, isError = time == null)
        Muted(form.zone.id)
        if (time == null) Text(stringResource(R.string.hc_invalid_attempt), color = MaterialTheme.colorScheme.error)
        Muted(stringResource(R.string.hc_skip))
    }
    form.fields.forEachIndexed { index, field ->
        key(field.site.id) { FieldCard(field, index, form) }
    }
    key(form.fields.size) { AddField(form, book) }
    if (form.fields.isNotEmpty()) {
        val ready = form.session(false) != null
        val draft = form.previous?.draft != false && form.session(true) != null
        Button(onClick = { form.session(false)?.let(vm::record) }, enabled = ready && !vm.busy,
            modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.hc_record)) }
        if (form.previous?.draft != false) OutlinedButton(onClick = { form.session(true)?.let(vm::record) },
            enabled = draft && !vm.busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.hc_draft_save)) }
        TemplateEditor(form, book, vm)
    }
    TextButton(enabled = !vm.busy, onClick = leave) { Text(stringResource(R.string.hc_cancel)) }
}


@Composable
private fun FieldCard(field: SiteForm, index: Int, form: SessionForm) {
    val site = field.site
    var confirm by remember { mutableStateOf(false) }
    fun shift(delta: Int) {
        form.fields = form.fields.toMutableList().apply { add(index + delta, removeAt(index)) }
    }
    SectionCard(site.label) {
        if (site.description.isNotBlank()) Muted(site.description)
        field.entries.forEachIndexed { order, entry ->
            key(entry.id) {
                fun change(new: Entered) = form.replace(index, field.update(order, new))
                val label = if (field.entries.size > 1 || site.area == Area.CUSTOM)
                    stringResource(R.string.hc_attempt, order + 1, site.unit) else site.unit
                PlanTextField(label, entry.value, { change(entry.copy(value = it)) }, number = true,
                    isError = entry.value.isNotBlank() && entry.parsed() == null)
                if (field.entries.size > 1 && entry.value.isNotBlank()) {
                    HealthToggle(stringResource(R.string.hc_attempt_include), entry.included) { change(entry.copy(included = it)) }
                    if (entry.included) HealthToggle(stringResource(R.string.hc_use_attempt), field.selected == entry.id) {
                        form.replace(index, field.copy(selected = if (it) entry.id else null))
                    }
                }
                Disclosure(stringResource(R.string.hc_trial_more), summary = entry.time?.let { Format.time(it, form.zone) }) {
                    PlanTextField(stringResource(R.string.hc_device), entry.device, { change(entry.copy(device = it.take(100))) })
                    PlanTextField(stringResource(R.string.hc_note), entry.note,
                        { change(entry.copy(note = it.take(1000))) }, singleLine = false)
                    TextButton(onClick = { change(entry.copy(time = System.currentTimeMillis())) }) {
                        Text(stringResource(R.string.hc_time_att))
                    }
                }
            }
        }
        val trial = field.trials()
        if (trial == null) Text(stringResource(R.string.hc_invalid_attempt), color = MaterialTheme.colorScheme.error)
        else if (trial.attempts.isNotEmpty()) Result(trial)
        OutlinedButton(onClick = { form.replace(index, field.copy(entries = field.entries + Entered())) }) {
            Text(stringResource(R.string.hc_add_attempt))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (index > 0) TextButton(onClick = { shift(-1) }) { Text(stringResource(R.string.hc_order_up)) }
            if (index < form.fields.lastIndex) TextButton(onClick = { shift(1) }) { Text(stringResource(R.string.hc_order_down)) }
            TextButton(onClick = { confirm = true }) { Text(stringResource(R.string.hc_remove_site)) }
        }
        if (confirm) ConfirmRemoval(R.string.hc_site_remove_confirm, { confirm = false }) {
            confirm = false
            form.fields = form.fields.filterIndexed { i, _ -> i != index }
        }
    }
}


@Composable
private fun AddField(form: SessionForm, book: BodyLog) {
    var name by rememberSaveable { mutableStateOf("") }
    var unit by rememberSaveable { mutableStateOf("mm") }
    var side by rememberSaveable { mutableStateOf("") }
    var method by rememberSaveable { mutableStateOf("") }
    var precision by rememberSaveable { mutableStateOf("1") }
    var description by rememberSaveable { mutableStateOf("") }
    val reusable = remember(book) {
        (book.current.flatMap { it.trials }.map { it.site } + book.activeTemplates.flatMap { it.sites })
            .filter { it.area == Area.CUSTOM }.distinctBy { it.label to it.unit }
    }.filter(form::accepts)
    fun add(site: Site) { if (form.accepts(site)) form.fields = form.fields + SiteForm(site) }

    Disclosure(stringResource(R.string.hc_add_metric), initiallyExpanded = form.fields.isEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (area in Area.scale.filter { area -> form.fields.none { it.site.area == area } }) {
                val label = stringResource(area.label)
                OutlinedButton(onClick = {
                    add(Site(label, area.unit, area = area, precision = 2))
                }) { Text(label) }
            }
        }
        if (reusable.isNotEmpty()) Disclosure(stringResource(R.string.hc_copy_site)) {
            for (field in reusable) {
                TextButton(onClick = { add(field) }) { Text("${field.label} · ${field.unit}") }
            }
        }
        SectionHeading(stringResource(R.string.hc_new_custom))
        Muted(stringResource(R.string.hc_site_example))
        PlanTextField(stringResource(R.string.hc_name), name, { name = it.take(80) })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (choice in listOf("mm", "cm", "kg", "%")) ChoiceChip(unit == choice, { unit = choice }, { Text(choice) })
        }
        PlanTextField(stringResource(R.string.hc_unit), unit, { unit = it.take(12) })
        PlanTextField(stringResource(R.string.hc_side), side, { side = it.take(40) })
        PlanTextField(stringResource(R.string.hc_method_field), method, { method = it.take(80) })
        Disclosure(stringResource(R.string.hc_field_options)) {
            PlanTextField(stringResource(R.string.hc_precision), precision, { precision = it.take(1) }, number = true)
            PlanTextField(stringResource(R.string.hc_description), description,
                { description = it.take(1000) }, singleLine = false)
        }
        val digits = precision.toIntOrNull()
        val field = if (name.isNotBlank() && unit.isNotBlank() && digits != null && digits in 0..4)
            Site(name.trim(), unit.trim(), side.trim(), method.trim(), description.trim(), digits) else null
        if (field != null && !form.accepts(field)) Muted(stringResource(R.string.hc_duplicate))
        Button(enabled = field != null && form.accepts(field), onClick = {
            add(requireNotNull(field))
            name = ""
            description = ""
        }) { Text(stringResource(R.string.hc_add)) }
    }
}

@Composable
private fun TemplateEditor(form: SessionForm, log: BodyLog, vm: MeasurementsViewModel) {
    val old = log.activeTemplates.firstOrNull { it.id == form.templateId }
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }
    var pinned by rememberSaveable { mutableStateOf(old?.pinned ?: false) }
    var stored by remember { mutableStateOf(false) }
    Disclosure(stringResource(R.string.hc_template_save)) {
        PlanTextField(stringResource(R.string.hc_template_name), name, { name = it.take(80); stored = false })
        HealthToggle(stringResource(R.string.hc_pin), pinned) { pinned = it; stored = false }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (old != null) OutlinedButton(onClick = {
                vm.template(old.copy(name = name.trim(), sites = form.fields.map { it.site }, pinned = pinned))
                stored = true
            }, enabled = name.isNotBlank() && !vm.busy) { Text(stringResource(R.string.hc_template_replace)) }
            Button(onClick = {
                vm.template(BodyTemplate(name.trim(), form.fields.map { it.site }, pinned = pinned))
                stored = true
            }, enabled = name.isNotBlank() && !vm.busy && log.activeTemplates.none { it.name == name.trim() }) {
                Text(stringResource(R.string.hc_new_template))
            }
        }
        if (stored && !vm.busy && !vm.failed) Muted(stringResource(R.string.hc_updated))
    }
}
