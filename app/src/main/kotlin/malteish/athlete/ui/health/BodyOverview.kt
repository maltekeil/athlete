package malteish.athlete.ui.health

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import malteish.athlete.R
import malteish.athlete.health.*
import malteish.athlete.ui.*

@Composable
fun BodyOverviewScreen(date: String, navigator: Navigator, vm: HealthViewModel = viewModel()) {
    val current by vm.sources.collectAsStateWithLifecycle()
    val saved by vm.layout.collectAsStateWithLifecycle()
    val sources = current ?: return
    val layout = saved ?: return
    val kcal by vm.kcal.collectAsStateWithLifecycle()
    val failed by vm.failed.collectAsStateWithLifecycle()
    val today = rememberToday()
    val initial = runCatching { LocalDate.parse(date) }.getOrNull()?.coerceIn(BEGINNING, today) ?: today
    val window = rememberDateWindow(initial, 14, today, date.isEmpty())
    val day = window.date
    val period = Period.ending(day, 14)
    val connected = layout.visible.filter { !sources.at(it, day)?.origin.isNullOrEmpty() }
    val sites = if (Area.CUSTOM in connected) {
        val fields by vm.customFields.collectAsStateWithLifecycle(emptyList())
        fields
    } else emptyList()
    val snapshot = rememberHealth(vm, sources, connected.toSet(), period, today)
    var edit by rememberSaveable { mutableStateOf(false) }
    val unlinked = layout.visible.filterNot { it in connected }
    LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            DayPicker(window, today)
            FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { edit = true }) { Text(stringResource(R.string.hc_layout)) }
                if (connected.isNotEmpty()) TextButton(onClick = { vm.refresh.value++ }, enabled = !snapshot.refreshing) {
                    Text(stringResource(if (snapshot.refreshing) R.string.hc_reading else R.string.hc_recent))
                }
            }
            if (failed) Text(stringResource(R.string.hc_failed_save), color = MaterialTheme.colorScheme.error)
            Muted(stringResource(when {
                connected.isNotEmpty() -> R.string.hc_body_chart_hint
                unlinked.isNotEmpty() -> R.string.hc_connect_body_first
                else -> R.string.hc_body_empty
            }))
        }
        for (area in connected) {
            val rows = snapshot.rows.filter { it.area == area }
            val metrics = if (area != Area.CUSTOM) listOf(area.metric to area.unit) else sites
            val source = sources.at(area, day)
            if (metrics.isEmpty()) item {
                NavigationRow(stringResource(area.label), stringResource(R.string.hc_daily_missing)) {
                    navigator.push(Route.HealthTrend(area.name, day.toString()))
                }
            }
            for ((metric, unit) in metrics) {
                val field = if (area == Area.CUSTOM) Targets.key(area, metric, unit) else ""
                item(key = area.name + field) {
                    val readings = remember(rows, metric, unit) { rows.filter { it.metric == metric && it.unit == unit } }
                    val points = remember(readings, period, today) { trend(readings, period, today) }
                    val title = if (area == Area.CUSTOM) metric else stringResource(area.label)
                    val problems = snapshot.issues[area].orEmpty()
                    val latest = if (points.last().daily != null) null else key(area, metric, unit, day) {
                        val saved by remember(area, metric, unit, day) {
                            vm.lastObserved(area, metric, unit, day)
                        }.collectAsStateWithLifecycle(null)
                        saved
                    }
                    OverviewCard(title, unit, points, source, area in layout.pinned, kcal, sources, snapshot, area,
                        latest = latest,
                        onOpen = { navigator.push(Route.HealthTrend(area.name, day.toString(), field)) })
                    if (Problem.DENIED in problems) ReadAgain(vm, area)
                    HealthStatus(vm, problems - Problem.DENIED - Problem.HISTORY)
                }
            }
        }
        item {
            if (snapshot.issues.values.any { Problem.HISTORY in it }) HistoryAccess(vm)
            if (unlinked.isNotEmpty()) {
                SectionHeading(stringResource(R.string.hc_add_body))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (area in unlinked) OutlinedButton(onClick = {
                        navigator.push(Route.HealthTrend(area.name, day.toString()))
                    }) { Text(stringResource(area.label)) }
                }
            }
            NavigationRow(stringResource(R.string.hc_measurements_title), icon = R.drawable.ic_note) {
                navigator.push(Route.BodyMeasurements)
            }
            NavigationRow(stringResource(R.string.hc_sources), stringResource(R.string.hc_sources_hint),
                R.drawable.ic_sliders) { navigator.push(Route.HealthSources) }
        }
    }
    if (edit) LayoutEditor(layout, { edit = false }) { vm.saveLayout(it); edit = false }
}

@Composable
private fun OverviewCard(
    title: String, unit: String, points: List<DayPoint>, source: Source?, pinned: Boolean, kcal: Boolean,
    sources: List<Source>, snapshot: HealthSnapshot, area: Area, latest: Reading?, onOpen: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val last = points.last()
    SectionCard(null, Modifier.clickable(role = Role.Button, onClick = onOpen)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text((if (pinned) "★ " else "") + title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(20.dp))
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Column {
                Muted(stringResource(R.string.hc_daily))
                Text(amount(last.daily, unit, kcal, locale), style = MaterialTheme.typography.titleLarge.tabular())
                if (last.daily == null) Muted(stringResource(R.string.hc_daily_missing))
                else if (last.samples.size > 1) Muted(pluralStringResource(R.plurals.hc_measurements,
                    last.samples.size, last.samples.size))
            }
            Column {
                Muted(stringResource(R.string.hc_rolling))
                Text(amount(last.rolling, unit, kcal, locale), color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleLarge.tabular(), fontWeight = FontWeight.SemiBold)
                Muted(stringResource(R.string.hc_coverage, last.coverage))
            }
        }
        if (latest != null) Muted(stringResource(R.string.hc_last_when, amount(latest.value, unit, kcal, locale),
            latest.date.label(locale)))
        if (points.any { it.daily != null || it.rolling != null }) MiniTrend(points, sources.filter { it.area == area }.map { it.since })
        last.difference?.let { delta ->
            val deltaUnit = if (unit == "%") stringResource(R.string.hc_pp) else unit
            Muted(stringResource(R.string.hc_delta, (if (delta > 0) "+" else "") + amount(delta, deltaUnit, kcal, locale)))
        }
        OriginNote(source, snapshot, area, last.date)
    }
}

/** Fixed 14-day axis per card. A gap or a source switch starts a new line. */
@Composable
private fun MiniTrend(points: List<DayPoint>, changes: List<LocalDate>) {
    val colors = MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxWidth().height(40.dp)) {
        val values = points.flatMap { listOfNotNull(it.daily, it.rolling) }
        val lo = values.min()
        val hi = values.max()
        val pad = 4.dp.toPx()
        fun y(value: Double) = if (lo == hi) size.height / 2 else pad + (size.height - 2 * pad) * ((hi - value) / (hi - lo)).toFloat()
        var last: Offset? = null
        for ((i, point) in points.withIndex()) {
            val x = pad + (size.width - 2 * pad) * i / points.lastIndex
            if (point.date in changes) {
                drawLine(colors.tertiary, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                last = null
            }
            val next = point.rolling?.let { Offset(x, y(it)) }
            if (next != null) {
                if (last != null) drawLine(colors.primary, last, next, 2.dp.toPx())
                else drawCircle(colors.primary, 1.5.dp.toPx(), next)
            }
            point.daily?.let { drawCircle(colors.onSurface, 2.5.dp.toPx(), Offset(x, y(it))) }
            last = next
        }
    }
}

@Composable
private fun LayoutEditor(layout: BodyLayout, dismiss: () -> Unit, save: (BodyLayout) -> Unit) {
    var text by rememberSaveable { mutableStateOf(layout.encode()) }
    val draft = remember(text) { BodyLayout.decode(text) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.hc_layout)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Muted(stringResource(R.string.hc_layout_help))
                for (area in draft.sorted) key(area) {
                    val name = stringResource(area.label)
                    val pinned = area in draft.pinned
                    Text(name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp))
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        val show = stringResource(R.string.hc_body_show, name)
                        Checkbox(area !in draft.hidden, onCheckedChange = { text = draft.show(area, it).encode() },
                            modifier = Modifier.semantics { contentDescription = show })
                        val action = stringResource(if (pinned) R.string.hc_body_unpin else R.string.hc_body_pin, name)
                        IconButton(onClick = { text = draft.pin(area).encode() }, modifier = Modifier.semantics { contentDescription = action }) {
                            Text(if (pinned) "★" else "☆", style = MaterialTheme.typography.headlineSmall)
                        }
                        for (offset in listOf(-1, 1)) {
                            val next = draft.move(area, offset)
                            val move = stringResource(if (offset < 0) R.string.hc_body_up else R.string.hc_body_down, name)
                            IconButton(enabled = next != draft, onClick = { text = next.encode() }) {
                                Icon(painterResource(R.drawable.ic_chevron), move, Modifier.rotate(90f * offset))
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }
        },
        confirmButton = { TextButton(onClick = { save(draft) }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.hc_cancel)) } },
    )
}
