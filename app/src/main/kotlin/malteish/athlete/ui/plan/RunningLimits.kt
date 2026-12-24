package malteish.athlete.ui.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import java.util.UUID
import malteish.athlete.R
import malteish.athlete.plan.Activity
import malteish.athlete.plan.PlanData
import malteish.athlete.plan.PlanWeek
import malteish.athlete.plan.Session
import malteish.athlete.plan.SessionStatus
import malteish.athlete.plan.mondayOf
import malteish.athlete.training.LimitTotal
import malteish.athlete.training.LimitWeek
import malteish.athlete.training.RunEntry
import malteish.athlete.training.RunMeasure
import malteish.athlete.training.Running
import malteish.athlete.training.TrainingLimit
import malteish.athlete.training.forWeek
import malteish.athlete.training.plannedRun
import malteish.athlete.training.routineRunning
import malteish.athlete.training.violations
import malteish.athlete.ui.ChoiceChip
import malteish.athlete.ui.Disclosure
import malteish.athlete.ui.GlossaryMetric
import malteish.athlete.ui.LoggedRunRow
import malteish.athlete.ui.MetricHelp
import malteish.athlete.ui.Muted
import malteish.athlete.ui.RunningComparison
import malteish.athlete.ui.SectionCard
import malteish.athlete.ui.TrainingLimitsViewModel
import malteish.athlete.ui.health.rememberToday
import malteish.athlete.ui.rememberRunLog
import malteish.athlete.ui.runNumber
import malteish.athlete.ui.strength.SavedRoutine
import malteish.athlete.ui.strength.ToggleRow
import malteish.athlete.ui.strength.UnifiedViewModel

/** A displayed plan week may cut across two volume weeks. Include each full Monday–Sunday week once. */
internal fun limitWeeks(
    data: PlanData, limits: List<TrainingLimit>, week: PlanWeek, today: LocalDate, log: List<RunEntry>,
    activities: List<Activity>, routines: List<SavedRoutine>, paused: Set<String>,
    planId: String? = null, draft: Session? = null,
): List<LimitWeek> {
    val first = mondayOf(week.start)
    val last = mondayOf(week.end).plusDays(6)
    if (limits.none { it.start <= last && it.end >= first }) return emptyList()
    val from = maxOf(first, today)
    val open = mutableListOf<RunEntry>()
    fun due(date: String) = date !in paused && LocalDate.parse(date) in from..last
    for (p in data.plans) {
        for (s in p.sessions) {
            if (planId == p.planId && draft?.key == s.key) continue
            if (due(s.localDate) && data.sessionStatus(p.planId, s.key) == SessionStatus.OPEN) s.plannedRun()?.let(open::add)
        }
    }
    if (draft != null && planId != null && due(draft.localDate) && data.sessionStatus(planId, draft.key) == SessionStatus.OPEN) {
        draft.plannedRun()?.let(open::add)
    }
    for (day in generateSequence(from) { it.plusDays(1) }.takeWhile { it <= last }) {
        if (day.toString() in paused) continue
        for (row in dueTemplates(routines, activities, day)) {
            val running = row.routine.exercises.mapNotNull { routineRunning(it.sport, it.program) }.reduceOrNull(Running::plus)
            if (running != null) open += RunEntry(day, running)
        }
    }
    return generateSequence(first) { it.plusWeeks(1) }.takeWhile { it <= last }.flatMap { day ->
        limits.mapNotNull { it.forWeek(day, log, open) }
    }.toList()
}

@Composable
internal fun WeekLimits(
    data: PlanData, week: PlanWeek, today: LocalDate, activities: List<Activity>, routines: List<SavedRoutine>, paused: Set<String>,
) {
    val vm: TrainingLimitsViewModel = viewModel()
    val state by vm.limits.collectAsStateWithLifecycle()
    val enabled by vm.enabled.collectAsStateWithLifecycle()
    val loaded = state ?: return
    val limits = loaded.content
    val log = if (limits.isNullOrEmpty()) emptyList() else rememberRunLog()
    val reports = if (!limits.isNullOrEmpty() && log != null) key(week, limits) {
        rememberOffMain(data, today, activities, routines, paused, log) {
            limitWeeks(data, limits, week, today, log, activities, routines, paused)
        }
    } else emptyList()
    val priority = reports.orEmpty().firstOrNull { it.exceeded || it.conflict }
    val summary = when {
        limits == null -> stringResource(R.string.tl_unreadable)
        priority != null -> reportText(priority)
        reports.isNullOrEmpty() -> stringResource(R.string.tl_no_active)
        else -> reportText(reports.first())
    }
    Disclosure(stringResource(R.string.tl_title), summary = summary) {
        if (limits == null) Muted(stringResource(R.string.tl_unreadable))
        else {
            Muted(stringResource(R.string.tl_scope))
            reports.orEmpty().forEach { WeekReport(it) }
            LimitList(limits, today, week, vm)
            if (limits.isNotEmpty() && log != null) {
                val past = remember(limits, log) { violations(limits, log) }
                Disclosure(stringResource(R.string.tl_history, past.size)) {
                    Muted(stringResource(R.string.tl_history_help))
                    for (row in past) key(row.limit.id, row.first) {
                        val dates = dateText(row.first) + " – " + dateText(row.last)
                        Disclosure(dates, summary = reportText(row)) {
                            Text(reportText(row))
                            Muted(row.limit.source)
                            log.filter { it.date in row.first..row.last }.forEach { LoggedRunRow(it) }
                        }
                    }
                }
            }
            MetricHelp(GlossaryMetric.LIMIT)
        }
        enabled?.let { ToggleRow(stringResource(R.string.tl_toggle), it, vm::setEnabled) }
    }

    Disclosure(stringResource(R.string.tl_combination)) {
        Text(stringResource(R.string.tl_combination_help))
        Muted(stringResource(R.string.tl_combination_source))
    }
}

/** The same preview in the editor and before starting. Replace the old appointment with the draft exactly once. */
@Composable
internal fun PlannedRunContext(data: PlanData, planId: String, draft: Session) {
    val target = remember(draft) { draft.plannedRun() } ?: return
    val vm: TrainingLimitsViewModel = viewModel()
    val state by vm.limits.collectAsStateWithLifecycle()
    val enabled by vm.enabled.collectAsStateWithLifecycle()
    val date = target.date
    val limits = state?.content.orEmpty().filter { date in it.start..it.end }
    if (limits.isEmpty() && (target.amount.distance == null || enabled != true)) return
    val log = rememberRunLog() ?: return
    if (limits.isNotEmpty()) {
        val plan: PlanViewModel = viewModel()
        val unified: UnifiedViewModel = viewModel()
        val today = rememberToday()
        val activities by plan.activities.collectAsStateWithLifecycle()
        val routines by unified.routines.collectAsStateWithLifecycle()
        val paused by plan.pausedDays.collectAsStateWithLifecycle()
        val all = activities ?: return
        val reports = key(planId, date, limits) {
            rememberOffMain(data, today, all, routines, paused, log, draft) {
                limitWeeks(data, limits, mondayWeek(date), today, log, all, routines, paused, planId, draft)
            }
        }
        if (!reports.isNullOrEmpty()) SectionCard(stringResource(R.string.tl_title)) {
            reports.forEach { WeekReport(it) }
            Muted(stringResource(R.string.tl_scope))
            MetricHelp(GlossaryMetric.LIMIT)
        }
    }
    if (target.amount.distance != null) RunningComparison(target, log)
}

@Composable
private fun unitName(measure: RunMeasure) = stringResource(
    when (measure) {
        RunMeasure.DAYS -> R.string.tl_days
        RunMeasure.MINUTES -> R.string.tl_minutes
        RunMeasure.KILOMETRES -> R.string.tl_kilometres
    },
)

@Composable
private fun maximum(limit: TrainingLimit): String {
    val locale = LocalConfiguration.current.locales[0]
    val value = limit.maximum.toDouble() / if (limit.measure == RunMeasure.KILOMETRES) 1000 else 1
    return runNumber(locale, value)
}

@Composable
private fun total(limit: TrainingLimit, amount: LimitTotal): String {
    val locale = LocalConfiguration.current.locales[0]
    val value = amount.value / if (limit.measure == RunMeasure.KILOMETRES) 1000 else 1
    val text = runNumber(locale, value, 4)
    return if (amount.incomplete) stringResource(R.string.tl_at_least, text) else text
}

@Composable
private fun reportText(row: LimitWeek): String {
    val label = when {
        row.exceeded -> R.string.tl_exceeded
        row.conflict -> R.string.tl_conflict
        row.planned -> R.string.tl_including_plan
        else -> R.string.tl_recorded
    }
    val value = if (row.exceeded) row.recorded else row.includingPlan
    return stringResource(label, unitName(row.limit.measure), total(row.limit, value), maximum(row.limit))
}

@Composable
private fun WeekReport(row: LimitWeek) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(reportText(row), style = MaterialTheme.typography.titleSmall)
        if (row.planned) {
            val other = if (row.exceeded) R.string.tl_including_plan else R.string.tl_recorded
            val amount = if (row.exceeded) row.includingPlan else row.recorded
            Muted(stringResource(other, unitName(row.limit.measure), total(row.limit, amount), maximum(row.limit)))
        }
        Muted(dateText(row.first) + " – " + dateText(row.last) + " · " + row.limit.source)
        if (row.includingPlan.incomplete) Muted(stringResource(R.string.tl_incomplete))
    }
}

@Composable
private fun LimitList(limits: List<TrainingLimit>, today: LocalDate, week: PlanWeek, vm: TrainingLimitsViewModel) {
    var edit by rememberSaveable { mutableStateOf<String?>(null) }
    var remove by rememberSaveable { mutableStateOf<String?>(null) }
    OutlinedButton(onClick = { edit = "" }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.tl_new)) }
    if (limits.isNotEmpty()) Disclosure(stringResource(R.string.tl_manage, limits.size)) {
        limits.sortedByDescending { it.end }.forEach { limit ->
            Text(unitName(limit.measure) + " · " + maximum(limit), style = MaterialTheme.typography.titleSmall)
            Muted(dateText(limit.start) + " – " + dateText(limit.end) + " · " + limit.source)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { edit = limit.id }) { Text(stringResource(R.string.plan_edit)) }
                TextButton(onClick = { remove = limit.id }) { Text(stringResource(R.string.action_delete)) }
            }
        }
    }
    edit?.let { id ->
        val existing = limits.firstOrNull { it.id == id }
        if (id.isEmpty() || existing != null) {
            val start = if (today in week) today else week.start
            LimitEditor(existing, start, week.end, onDismiss = { edit = null }) { next ->
                vm.saveLimit(existing, next) { edit = null }
            }
        }
    }
    limits.firstOrNull { it.id == remove }?.let { selected ->
        AlertDialog(
            onDismissRequest = { remove = null },
            title = { Text(stringResource(R.string.tl_remove)) },
            text = { Text(stringResource(R.string.tl_remove_help, selected.source)) },
            confirmButton = {
                TextButton(onClick = { vm.saveLimit(selected, null) { remove = null } }) { Text(stringResource(R.string.action_delete_confirm)) }
            },
            dismissButton = { TextButton(onClick = { remove = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun LimitEditor(
    existing: TrainingLimit?, start: LocalDate, end: LocalDate, onDismiss: () -> Unit, save: (TrainingLimit) -> Unit,
) {
    var measure by rememberSaveable { mutableStateOf(existing?.measure ?: RunMeasure.DAYS) }
    var amount by rememberSaveable { mutableStateOf(existing?.let { it.measure.input(it.maximum) }.orEmpty()) }
    var first by rememberSaveable { mutableStateOf((existing?.start ?: start).toString()) }
    var last by rememberSaveable { mutableStateOf((existing?.end ?: end).toString()) }
    var source by rememberSaveable { mutableStateOf(existing?.source.orEmpty()) }
    val from = runCatching { LocalDate.parse(first.trim()) }.getOrNull()
    val until = runCatching { LocalDate.parse(last.trim()) }.getOrNull()
    val reversed = from != null && until != null && from > until
    val max = measure.parse(amount)
    val valid = from != null && until != null && !reversed && max != null && source.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.tl_new else R.string.tl_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RunMeasure.entries.forEach { unit ->
                        ChoiceChip(selected = unit == measure, onClick = {
                            if (measure != unit) {
                                measure = unit
                                amount = ""
                            }
                        }, label = { Text(unitName(unit)) })
                    }
                }
                PlanTextField(stringResource(R.string.tl_max, unitName(measure)), amount, { amount = it }, number = true,
                    isError = amount.isNotBlank() && max == null)
                if (max == null) Muted(stringResource(when (measure) {
                    RunMeasure.DAYS -> R.string.tl_range_days
                    RunMeasure.MINUTES -> R.string.tl_range_minutes
                    RunMeasure.KILOMETRES -> R.string.tl_range_km
                }))
                DateField(stringResource(R.string.tl_from), first, { first = it })
                DateField(stringResource(R.string.tl_until), last, { last = it })
                if (reversed) Muted(stringResource(R.string.tl_reversed))
                PlanTextField(stringResource(R.string.tl_source), source, { source = it.take(500) }, singleLine = false)
                if (existing != null) Muted(stringResource(R.string.tl_edit_help))
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { save(TrainingLimit(existing?.id ?: UUID.randomUUID().toString(), measure, max!!, from!!, until!!, source.trim())) },
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
