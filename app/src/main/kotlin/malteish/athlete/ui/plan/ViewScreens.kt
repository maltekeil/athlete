package malteish.athlete.ui.plan

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import malteish.athlete.ui.movementTitle
import malteish.athlete.R
import malteish.athlete.ui.MetricRow
import malteish.athlete.plan.Activity
import malteish.athlete.plan.PlanBalanceTable
import malteish.athlete.plan.BalanceStatus
import malteish.athlete.plan.DataTable
import malteish.athlete.plan.EvaluationOptions
import malteish.athlete.plan.KIND_STRENGTH
import malteish.athlete.plan.TableColumn
import malteish.athlete.plan.movement
import malteish.athlete.plan.TableCsv
import malteish.athlete.plan.WeeklyBalance
import malteish.athlete.recording.Volumes
import malteish.athlete.ui.ChoiceChip
import malteish.athlete.strength.effectiveEntries
import malteish.athlete.ui.Format
import malteish.athlete.ui.LocalActivityTypes
import malteish.athlete.ui.Muted
import malteish.athlete.ui.Navigator
import malteish.athlete.ui.Route
import malteish.athlete.ui.SectionCard

/** Opens a logged activity: the session page or the strength workout. */
fun Navigator.openActivity(a: Activity) = push(if (a.kind == KIND_STRENGTH) Route.Workout(a.id) else Route.Detail(a.id))

@Composable
fun activityText(a: Activity): String {
    val names = mutableListOf<String>()
    if (a.hasStrength) names += stringResource(R.string.kind_strength)
    for (recording in a.recordings) {
        recording.movement?.let { names += movementTitle(it) }
    }
    // A sauna logged in sets has no recording, but it is still what was done.
    val types = LocalActivityTypes.current
    for (entry in a.workout?.effectiveEntries().orEmpty()) types[entry.exerciseRef]?.let { names += it.name }
    val what = names.distinct().joinToString(" + ")
    val minutes = a.loadDurationMs?.let { " · " + Format.duration(it) }.orEmpty()
    return what + minutes + if (a.manual) " · " + stringResource(R.string.plan_entered_later) else ""
}

/** Calendar (spec 3.8): per day what was planned, whether it is done, and what was logged. Text, not colour alone. */
@Composable
fun CalendarScreen(vm: PlanViewModel, navigator: Navigator) {
    val data by vm.data.collectAsStateWithLifecycle()
    val activities by vm.activities.collectAsStateWithLifecycle()
    var month by rememberSaveable { mutableStateOf(YearMonth.from(vm.today()).toString()) }
    val ym = YearMonth.parse(month)
    val history: malteish.athlete.ui.HistoryViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val notes by remember(ym, history) { history.archive.dayNotes(ym.atDay(1).toString(), ym.atEndOfMonth().toString()) }
        .collectAsStateWithLifecycle(emptyList())
    val archive by remember(ym, history) { history.archive.calendar(ym.atDay(1).toString(), ym.atEndOfMonth().toString()) }
        .collectAsStateWithLifecycle(emptyList())
    val d = data ?: return
    val planned = d.plans.flatMap { p -> p.sessions.map { p to it } }.groupBy { it.second.localDate }
    val logged = activities.orEmpty().groupBy { it.localDate }
    val routineVm: malteish.athlete.ui.strength.UnifiedViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val routines by routineVm.routines.collectAsStateWithLifecycle()
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { month = ym.minusMonths(1).toString() }) { Text(stringResource(R.string.plan_month_prev)) }
            Text(ym.format(DateTimeFormatter.ofPattern("LLLL yyyy")), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { month = ym.plusMonths(1).toString() }) { Text(stringResource(R.string.plan_month_next)) }
        }
        malteish.athlete.ui.HistoryMonths(history) { month = it }
        var any = false
        (1..ym.lengthOfMonth()).map { ym.atDay(it) }.forEach { day ->
            val p = planned[day.toString()].orEmpty()
            val l = logged[day].orEmpty()
            val scheduled = dueTemplates(routines, l, day).isNotEmpty()
            val imported = archive.filter { day.toString() in it.firstDay..it.lastDay }
            val note = notes.firstOrNull { it.localDate == day.toString() }?.note
            if (note == null && !scheduled && p.isEmpty() && l.isEmpty() && imported.isEmpty()) return@forEach
            any = true
            SectionCard(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).format(day)) {
                if (day <= vm.today()) TextButton(onClick = { navigator.push(Route.HealthDay(day.toString())) }) {
                    Text(stringResource(R.string.hc_day))
                }
                if (note != null) Text(note)
                imported.forEach { malteish.athlete.ui.CalendarHistory(it, history) }
                if (scheduled) malteish.athlete.ui.strength.RoutineAppointments(navigator, routines, l, day)
                p.forEach { (info, s) ->
                    val status = when (d.sessionStatus(info.planId, s.key)) {
                        malteish.athlete.plan.SessionStatus.OPEN -> R.string.plan_status_open
                        malteish.athlete.plan.SessionStatus.RUNNING -> R.string.plan_status_running
                        malteish.athlete.plan.SessionStatus.DONE -> R.string.plan_status_done
                    }
                    Text(
                        stringResource(R.string.plan_calendar_planned, s.title, stringResource(status)),
                        Modifier.fillMaxWidth().clickable(role = Role.Button) { navigator.push(Route.PlannedSession(info.planId, s.key)) }.padding(vertical = 4.dp),
                    )
                }
                l.forEach { a ->
                    Text(
                        stringResource(R.string.plan_calendar_logged, activityText(a)),
                        Modifier.fillMaxWidth().clickable(role = Role.Button) { navigator.openActivity(a) }.padding(vertical = 4.dp),
                    )
                }
            }
        }
        if (!any) Muted(stringResource(R.string.plan_calendar_empty))
    }
}

/** Weekly volumes (spec 3.8): running, walking and aerobic minutes per week, with a table. */
@Composable
fun WeeklyVolumesScreen(vm: PlanViewModel) {
    val activities by vm.activities.collectAsStateWithLifecycle()
    var span by rememberSaveable { mutableStateOf(12) }
    val today = vm.today()
    val from = Volumes.weekStart(today).minusWeeks(span - 1L)
    val acts = activities.orEmpty().filter { it.finished && it.training }
    val trainingCount = acts.groupingBy { Volumes.weekStart(it.localDate) }.eachCount()
    val weeks = Volumes.weekly(acts.mapNotNull { a -> a.time?.let { Volumes.Item(a.localDate, it) } }, from, today).reversed()
    val strengthPerWeek = acts.filter { it.hasStrength }.groupingBy { Volumes.weekStart(it.localDate) }.eachCount()
    fun min(ms: Long) = TableCsv.number(ms / 60_000.0, 1)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(4, 12, 52).forEach { n -> ChoiceChip(selected = span == n, onClick = { span = n }, label = { Text(stringResource(R.string.volumes_weeks, n)) }) }
        }
        SectionCard(stringResource(R.string.volumes_title)) {
            Muted(stringResource(R.string.volumes_hint))
            weeks.forEach { w ->
                val strength = strengthPerWeek[w.weekStart] ?: 0
                Text(stringResource(R.string.plan_week_of, dateText(w.weekStart)), style = MaterialTheme.typography.titleSmall)
                if (w.sessions + strength > 0) MetricRow(stringResource(R.string.unified_total_activities), (trainingCount[w.weekStart] ?: 0).toString())
                if (w.sessions == 0 && strength == 0) Muted(stringResource(R.string.volumes_no_entries))
                else Muted(stringResource(R.string.volumes_line, min(w.time.runMs).orEmpty(), min(w.time.walkMs).orEmpty(), min(w.time.aerobicMs).orEmpty(), w.sessions, strength))
            }
        }
        val table = DataTable(
            "volumes",
            listOf(
                TableColumn("week_start"), TableColumn("run", "min"), TableColumn("walk", "min"), TableColumn("aerobic", "min"),
                TableColumn("endurance_sessions", "count"), TableColumn("strength_workouts", "count"), TableColumn("trainings", "count"),
            ),
            weeks.map { w ->
                val strength = strengthPerWeek[w.weekStart] ?: 0
                val empty = w.sessions == 0
                listOf(
                    w.weekStart.toString(), if (empty) null else min(w.time.runMs), if (empty) null else min(w.time.walkMs),
                    if (empty) null else min(w.time.aerobicMs), w.sessions.toString(), strength.toString(), (trainingCount[w.weekStart] ?: 0).toString(),
                )
            },
            timeBase = "week starting Monday, by local training date",
            filter = "finished trainings, corrections applied, last $span weeks",
            gaps = "a week without endurance sessions has empty minute cells; it is not counted as zero",
        )
        TableCard(stringResource(R.string.plan_table), table, "weekly-volumes.csv", vm)
    }
}

/** Plan vs actual per week and session (spec 3.8, "Soll-Ist"). */
@Composable
fun PlanVsActualScreen(vm: PlanViewModel, navigator: Navigator) {
    val data by vm.data.collectAsStateWithLifecycle()
    val paused by vm.pausedDays.collectAsStateWithLifecycle()
    val d = data ?: return
    var planId by rememberSaveable { mutableStateOf(d.plans.firstOrNull()?.planId.orEmpty()) }
    val info = d.plan(planId) ?: d.plans.firstOrNull()
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (info == null) {
            Muted(stringResource(R.string.plan_none))
            return@Column
        }
        if (d.plans.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            d.plans.forEach { p -> ChoiceChip(selected = p.planId == info.planId, onClick = { planId = p.planId }, label = { Text(p.plan.name) }) }
        }
        // Every weekly balance of the plan, worked out on a background thread, not while drawing (PlanData.planVsActual).
        val today = d.today(info)
        val computed by produceState<Pair<String, List<WeeklyBalance>>?>(null, d, info.planId, paused, today) {
            value = info.planId to withContext(Dispatchers.Default) { d.planVsActual(info.planId, paused, today) }
        }
        val balances = computed?.takeIf { it.first == info.planId }?.second
        if (balances == null) {
            Muted(stringResource(R.string.plan_loading))
            return@Column
        }
        SectionCard(info.plan.name) {
            Muted(stringResource(R.string.plan_vs_actual_hint))
            if (balances.isEmpty()) Muted(stringResource(R.string.plan_week_empty))
            balances.forEach { b ->
                val span = malteish.athlete.plan.PlanWeek(LocalDate.parse(b.weekStart), LocalDate.parse(b.weekEnd))
                Text(weekTitle(span) + " · " + balanceText(b), style = MaterialTheme.typography.titleSmall)
                if (d.unreadable(info.planId, span)) Muted(stringResource(R.string.plan_week_unreadable))
                b.entries.forEach { e ->
                    val status = statusText(e.status)
                    val changed = targetChangeText(e)?.let { " · $it" }.orEmpty()
                    Text(
                        "${dateText(e.localDate)} · ${e.target.title} · $status$changed",
                        Modifier.fillMaxWidth().clickable(role = Role.Button) { navigator.push(Route.PlannedSession(info.planId, e.sessionKey)) }.padding(vertical = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                b.quotas.forEach { q ->
                    Text(
                        stringResource(R.string.quota_progress_plain, q.quota.title, q.count, q.times) +
                            (if (!q.owed) " · " + stringResource(R.string.quota_removed) else "") + (if (q.paused) " · " + stringResource(R.string.quota_paused) else ""),
                        // Opens the quota in this week, also a quota removed since.
                        Modifier.fillMaxWidth().clickable(role = Role.Button) { navigator.push(Route.PlanQuota(info.planId, q.quotaKey, b.weekStart)) }.padding(vertical = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        val table = remember(info.planId, balances) { PlanBalanceTable.of(info.planId, balances) }
        val res = LocalResources.current
        val statuses = remember(res, balances) {
            balances.flatMap { b ->
                b.entries.map { e ->
                    res.getString(when (e.status) {
                        BalanceStatus.OPEN -> R.string.plan_status_open
                        BalanceStatus.PAUSED -> R.string.plan_status_paused
                        BalanceStatus.COMPLETED -> R.string.plan_status_done
                    })
                } + b.quotas.map { q ->
                    res.getString(R.string.plan_table_count, q.count, q.times) +
                        (if (q.owed) "" else " · " + res.getString(R.string.quota_removed)) +
                        (if (q.paused) " · " + res.getString(R.string.quota_paused) else "")
                }
            }
        }
        TableCard(
            stringResource(R.string.plan_table), table, "plan-vs-actual-${info.planId}.csv", vm,
            headers = listOf(
                stringResource(R.string.plan_table_week), stringResource(R.string.plan_session_date), stringResource(R.string.plan_table_key),
                stringResource(R.string.plan_name), stringResource(R.string.plan_table_status), stringResource(R.string.plan_table_changed),
            ),
            refreshExport = { selection -> vm.planVsActualTable(info.planId, selection) },
            description = stringResource(R.string.plan_table_hint),
            cell = { row, column, value ->
                when {
                    column == 4 -> statuses[row]
                    column == 5 && value != null -> res.getString(if (value == "true") R.string.compare_yes else R.string.compare_no)
                    else -> value ?: "–"
                }
            },
        )
    }
}

/** Evaluation export (spec 3.5): choose a period and parts, look at the preview, then save. Location is off by default. */
@Composable
fun EvaluationExportScreen(vm: PlanViewModel) {
    val today = vm.today()
    var from by rememberSaveable { mutableStateOf(Volumes.weekStart(today).minusWeeks(3).toString()) }
    var to by rememberSaveable { mutableStateOf(today.toString()) }
    var planVsActual by rememberSaveable { mutableStateOf(true) }
    var sets by rememberSaveable { mutableStateOf(true) }
    var metrics by rememberSaveable { mutableStateOf(true) }
    var notes by rememberSaveable { mutableStateOf(true) }
    var location by rememberSaveable { mutableStateOf(false) }
    var body by rememberSaveable { mutableStateOf(false) }
    var nutrition by rememberSaveable { mutableStateOf(false) }
    var targets by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val f = runCatching { LocalDate.parse(from.trim()) }.getOrNull()
    val t = runCatching { LocalDate.parse(to.trim()) }.getOrNull()
    val options = if (f != null && t != null && !t.isBefore(f)) {
        EvaluationOptions(f, t, planVsActual, sets, metrics, notes, location, body, nutrition, targets)
    } else null
    // A previous request may finish after the user has narrowed the selection.
    var preview by remember(options) { mutableStateOf<String?>(null) }
    var busy by remember(options) { mutableStateOf(false) }
    var failed by remember(options) { mutableStateOf(false) }
    var pending by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val confirmed = pending
        pending = null
        if (uri != null && confirmed != null) vm.write(uri, {}) { confirmed }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(stringResource(R.string.eval_title)) {
            Muted(stringResource(R.string.eval_hint))
            DateField(stringResource(R.string.eval_from), from, { from = it; preview = null })
            DateField(stringResource(R.string.eval_to), to, { to = it; preview = null })
            if (options == null) Muted(stringResource(R.string.eval_period_invalid))
            ToggleRow(R.string.eval_plan_vs_actual, planVsActual) { planVsActual = it; preview = null }
            ToggleRow(R.string.eval_sets, sets) { sets = it; preview = null }
            ToggleRow(R.string.eval_metrics, metrics) { metrics = it; preview = null }
            ToggleRow(R.string.eval_notes, notes) { notes = it; preview = null }
            ToggleRow(R.string.eval_location, location) { location = it; preview = null }
            Muted(stringResource(R.string.eval_location_hint))
            ToggleRow(R.string.hc_report_body, body) { body = it; targets = false }
            ToggleRow(R.string.hc_report_nutrition, nutrition) { nutrition = it; targets = false }
            if (body || nutrition) {
                ToggleRow(R.string.hc_report_targets, targets) { targets = it }
                Muted(stringResource(R.string.hc_report_scope))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = options != null && !busy, onClick = {
                    if (options != null) scope.launch {
                        busy = true
                        failed = false
                        preview = null
                        try {
                            preview = vm.evaluation(options)
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            failed = true
                        } finally {
                            busy = false
                        }
                    }
                }) { Text(stringResource(R.string.eval_preview)) }
                Button(enabled = options != null && preview != null && !busy, onClick = {
                    pending = preview
                    launcher.launch("athlete-evaluation-$from-$to.json")
                }) { Text(stringResource(R.string.eval_save)) }
            }
            if (failed) Text(stringResource(R.string.hc_report_failed), color = MaterialTheme.colorScheme.error)
            if (preview == null) Muted(stringResource(R.string.eval_preview_first))
        }
        preview?.let { text ->
            SectionCard(stringResource(R.string.eval_preview)) {
                SelectionContainer {
                    Text(
                        text.lines().take(PREVIEW_LINES).joinToString("\n") + if (text.lines().size > PREVIEW_LINES) "\n…" else "",
                        Modifier.horizontalScroll(rememberScrollState()),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    )
                }
                Muted(stringResource(R.string.eval_preview_size, text.lines().size))
            }
        }
    }
}

private const val PREVIEW_LINES = 400

@Composable
private fun ToggleRow(label: Int, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { onChange(!value) }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = value, onCheckedChange = null)
        Text(stringResource(label))
    }
}
