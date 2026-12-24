package malteish.athlete.ui.plan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import malteish.athlete.R
import malteish.athlete.plan.BalanceStatus
import malteish.athlete.plan.PlanData
import malteish.athlete.plan.PlanWeek
import malteish.athlete.plan.QuotaBalance
import malteish.athlete.plan.QuotaKind
import malteish.athlete.plan.Routine
import malteish.athlete.plan.SessionKind
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.Template
import malteish.athlete.strength.prescription
import malteish.athlete.ui.AppViewModel
import malteish.athlete.ui.ChoiceChip
import malteish.athlete.ui.Format
import malteish.athlete.ui.Muted
import malteish.athlete.ui.Navigator
import malteish.athlete.ui.Route
import malteish.athlete.ui.SectionCard
import malteish.athlete.plan.appliesOn
import malteish.athlete.plan.exerciseMs
import malteish.athlete.ui.health.rememberToday
import malteish.athlete.ui.minutesText
import malteish.athlete.ui.names
import malteish.athlete.ui.strength.SavedRoutine
import malteish.athlete.ui.strength.StrengthViewModel
import malteish.athlete.ui.strength.UnifiedViewModel
import malteish.athlete.ui.strength.catalogueLanguage
import malteish.athlete.ui.tabular

/** The Plan tab: one week, day by day, with what happened and what is due. Works the same without a plan (spec 6). */
@Composable
fun PlanWeekScreen(
    app: AppViewModel, vm: PlanViewModel, navigator: Navigator, unified: UnifiedViewModel = viewModel(), strength: StrengthViewModel = viewModel(),
) {
    val data by vm.data.collectAsStateWithLifecycle()
    val all by vm.activities.collectAsStateWithLifecycle()
    val paused by vm.pausedDays.collectAsStateWithLifecycle()
    val routines by unified.routines.collectAsStateWithLifecycle()
    val stored by strength.data.collectAsStateWithLifecycle()
    val live by app.live.collectAsStateWithLifecycle()
    val morning by app.morningLive.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var anchor by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf<String?>(null) }
    val today = rememberToday()

    val d = data
    val activities = all
    val s = stored
    if (d == null || activities == null || s == null) {
        Muted(stringResource(R.string.ux_loading), Modifier.padding(16.dp))
        return
    }
    val plan = d.plans.firstOrNull { it.planId == selected } ?: d.plans.firstOrNull()
    val planToday = plan?.let { Instant.ofEpochMilli(vm.now()).atZone(ZoneId.of(it.plan.timeZone)).toLocalDate() } ?: today
    val shown = anchor?.let(LocalDate::parse) ?: planToday
    val week = plan?.let { d.weekOf(it.planId, shown) } ?: mondayWeek(shown)
    val free = strength.active(s) == null && live.sessionId == null && morning.measurementId == null

    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (d.plans.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            d.plans.forEach { p -> ChoiceChip(p.planId == plan?.planId, { selected = p.planId }, label = { Text(p.plan.name) }) }
        }
        WeekHeader(week, today) { anchor = it?.toString() }
        // Worked out on a background thread; a stored week is read from its record.
        val balance = if (plan == null) null else key(plan.planId, week) {
            rememberOffMain(d, plan.planId, week, paused) { d.tracker.weeklyBalance(plan.planId, week, paused, d.quotas) }
        }
        if (plan != null && d.unreadable(plan.planId, week)) Muted(stringResource(R.string.plan_week_unreadable))
        if (plan != null && balance != null && balance.quotas.isNotEmpty()) SectionCard(null, inset = 0.dp) { Column {
            balance.quotas.forEachIndexed { i, q ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
                // A training belongs to the day of the device, and that is the day its quota is pinned for.
                val startable = today in week && today.toString() !in paused && q.owed && q.current?.appliesOn(today) == true
                QuotaLine(q, d, enabled = free, onOpen = { navigator.push(Route.PlanQuota(plan.planId, q.quotaKey, week.start.toString())) },
                    onStart = if (!startable) null else ({
                        // A movement still needs the choice between indoors and GPS, made on the page of the quota.
                        if (q.quota.kind == QuotaKind.STRENGTH) vm.startQuotaStrength(plan.planId, q.quotaKey) { navigator.training(it) }
                        else navigator.push(Route.PlanQuota(plan.planId, q.quotaKey))
                    }))
            }
        } }
        if (plan == null || balance != null) {
            val linked = plan?.let { p -> d.links.entries.filter { it.value.target.planId == p.planId }.associate { it.value.target.sessionKey to it.key } }.orEmpty()
            val days = remember(week, today, planToday, activities, routines, balance, linked, paused) {
                weekDays(week, today, activities, routines, balance?.entries.orEmpty(), linked, paused, planToday)
            }
            val catalogue = remember(s.exercises) { strength.catalogue(s) }
            SectionCard(null, inset = 0.dp) { Column {
                days.forEachIndexed { i, day ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
                    DayRow(day, today, onAdd = { adding = day.date.toString() }) { entry ->
                        EntryRow(
                            entry, day.paused, d, catalogue, free,
                            onOpen = {
                                when (entry) {
                                    is DayEntry.Done -> navigator.openActivity(entry.training)
                                    is DayEntry.Appointment -> plan?.let { navigator.push(Route.PlannedSession(it.planId, entry.entry.sessionKey)) }
                                    is DayEntry.Template -> navigator.push(Route.RoutineEdit(entry.row.id))
                                }
                            },
                            onStart = {
                                when (entry) {
                                    is DayEntry.Done -> Unit
                                    is DayEntry.Appointment -> plan?.let { p ->
                                        val session = entry.entry.current ?: entry.entry.target
                                        if (session.kind == SessionKind.STRENGTH) vm.startStrength(p.planId, session.key) { navigator.training(it) }
                                        else navigator.push(Route.PlannedSession(p.planId, session.key))
                                    }
                                    is DayEntry.Template -> unified.start(entry.row.routine) { navigator.training(it) }
                                }
                            },
                        )
                    }
                }
            } }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { navigator.push(Route.StrengthStart) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                Text(stringResource(R.string.training_templates))
            }
            OutlinedButton(onClick = { navigator.push(Route.WholePlan) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                Text(stringResource(R.string.plan_whole))
            }
        }
        WeekLimits(d, week, today, activities, routines, paused)
    }
    adding?.let { date ->
        val day = LocalDate.parse(date)
        TemplateChooser(
            day, routines.filter { it.owner == null }, s.templates.filterNot { it.archived }, onDismiss = { adding = null },
            onNew = { adding = null; navigator.push(Route.RoutineEdit("", date)) },
        ) { routine, id ->
            adding = null
            unified.save(listOf(routine.copy(dates = (routine.dates + date).distinct().sorted())), id)
        }
    }
}

/** The week with arrows; [onChange] gets a day of the chosen week, or null for the current one. */
@Composable
private fun WeekHeader(week: PlanWeek, today: LocalDate, onChange: (LocalDate?) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val range = Format.shortDate(week.start, today, locale) + " – " + Format.shortDate(week.end, today, locale)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
            Text(if (today in week) stringResource(R.string.training_week) else range, style = MaterialTheme.typography.titleLarge)
            if (today in week) Muted(range)
        }
        if (today !in week) TextButton(onClick = { onChange(null) }) { Text(stringResource(R.string.day_today)) }
        // The day before and after: next to a plan week a week can be shorter than seven days.
        IconButton(onClick = { onChange(week.start.minusDays(1)) }) {
            Icon(painterResource(R.drawable.ic_chevron), stringResource(R.string.insights_week_previous), Modifier.size(24.dp).rotate(180f))
        }
        IconButton(onClick = { onChange(week.end.plusDays(1)) }) {
            Icon(painterResource(R.drawable.ic_chevron), stringResource(R.string.insights_week_next), Modifier.size(24.dp))
        }
    }
}

@Composable
private fun QuotaLine(q: QuotaBalance, d: PlanData, enabled: Boolean, onOpen: () -> Unit, onStart: (() -> Unit)?) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(q.quota.title, style = MaterialTheme.typography.titleMedium)
        val notes = listOfNotNull(
            stringResource(R.string.quota_removed).takeIf { !q.owed }, stringResource(R.string.quota_paused).takeIf { q.paused },
            q.inProgress.size.takeIf { it > 0 }?.let { stringResource(R.string.quota_in_progress, it) },
            q.templateName.takeIf { it != null && it != q.quota.title },
        )
        if (notes.isNotEmpty()) Muted(notes.joinToString(" · "))
    }
    Text(stringResource(R.string.quota_count, q.count, q.times), style = MaterialTheme.typography.titleMedium.tabular())
    if (onStart != null) OutlinedButton(onClick = onStart, enabled = enabled) { Text(stringResource(R.string.ux_attempt_start)) }
}

@Composable
private fun DayRow(day: WeekDay, today: LocalDate, onAdd: () -> Unit, content: @Composable (DayEntry) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val colors = MaterialTheme.colorScheme
    val spoken = DateTimeFormatter.ofPattern(if (locale.language == "de") "EEEE, d. MMMM" else "EEEE, d MMMM", locale).format(day.date)
    val label = with(LocalDensity.current) { 50.sp.toDp() }
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val color = if (day.date == today) colors.primary else colors.onSurfaceVariant
        Column(Modifier.width(label).clearAndSetSemantics { contentDescription = spoken }) {
            Text(
                day.date.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, locale).removeSuffix("."),
                style = MaterialTheme.typography.titleMedium, color = color,
            )
            Text(DateTimeFormatter.ofPattern(if (locale.language == "de") "d.M." else "d MMM", locale).format(day.date),
                style = MaterialTheme.typography.bodySmall.tabular(), color = color)
        }
        Column(Modifier.weight(1f)) {
            day.entries.forEach { content(it) }
            if (day.entries.isEmpty()) Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (day.paused) R.string.plan_status_paused else R.string.week_free), Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant,
                )
                if (!day.date.isBefore(today)) {
                    val add = stringResource(R.string.week_add, spoken)
                    IconButton(onClick = onAdd, modifier = Modifier.semantics { contentDescription = add }) {
                        Text("+", style = MaterialTheme.typography.headlineSmall, color = colors.primary)
                    }
                }
            }
        }
    }
}

/** One line for a training, a plan appointment or a template: the same look, whatever it comes from. */
@Composable
private fun EntryRow(
    entry: DayEntry, paused: Boolean, d: PlanData, catalogue: Catalogue, enabled: Boolean, onOpen: () -> Unit, onStart: () -> Unit,
) {
    val title: String
    val detail: String?
    val done: Boolean
    val startable: Boolean
    when (entry) {
        is DayEntry.Done -> {
            title = entry.training.names(catalogue, catalogueLanguage()).ifEmpty { stringResource(R.string.unified_title) }
            detail = entry.training.exerciseMs.takeIf { it >= 60_000 }?.let { minutesText(it) }
            done = true
            startable = false
        }
        is DayEntry.Appointment -> {
            val session = entry.entry.current ?: entry.entry.target
            title = session.title
            detail = when {
                entry.running -> stringResource(R.string.plan_status_running)
                entry.entry.status == BalanceStatus.PAUSED -> stringResource(R.string.plan_status_paused)
                entry.entry.status == BalanceStatus.COMPLETED -> stringResource(R.string.plan_status_done)
                else -> appointmentDetail(session)
            }
            done = entry.entry.status == BalanceStatus.COMPLETED
            startable = entry.startable
        }
        is DayEntry.Template -> {
            title = entry.row.routine.name
            detail = if (paused) stringResource(R.string.plan_status_paused) else entry.row.routine.names(catalogue, catalogueLanguage())
            done = false
            startable = entry.startable
        }
    }
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).heightIn(min = 56.dp).padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!detail.isNullOrEmpty()) Text(
                detail, style = MaterialTheme.typography.bodySmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (startable) Button(onClick = onStart, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.ux_attempt_start)) }
        else if (done) {
            val label = stringResource(R.string.plan_status_done)
            Text("✓", Modifier.semantics { contentDescription = label }, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        } else Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Puts a template on [day]. An older strength template has no days of its own; choosing one saves a copy with this day
 * and leaves the original alone. Once such a copy exists, only the copy is offered.
 */
@Composable
private fun TemplateChooser(
    day: LocalDate, routines: List<SavedRoutine>, templates: List<Template>, onDismiss: () -> Unit, onNew: () -> Unit, onPick: (Routine, String?) -> Unit,
) {
    val names = routines.map { it.routine.name }.toSet()
    val items = routines.map { it.routine to it.id } +
        templates.filter { it.items.isNotEmpty() && it.name !in names }.map { it.dated(emptyList()) to null }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.week_add_title, weekdayDate(day))) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (items.isEmpty()) Muted(stringResource(R.string.templates_none))
                items.sortedBy { it.first.name.lowercase() }.forEach { (routine, id) ->
                    Column(
                        Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(routine, id) }.heightIn(min = 52.dp).padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(routine.name, style = MaterialTheme.typography.titleMedium)
                        if (id == null) Muted(stringResource(R.string.template_days_copy))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onNew) { Text(stringResource(R.string.unified_new)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** A copy of this strength template that can carry [dates]. */
fun Template.dated(dates: List<String>) = Routine(name, items.map { it.prescription() }, dates)
