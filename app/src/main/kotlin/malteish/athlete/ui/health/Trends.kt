package malteish.athlete.ui.health

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import kotlinx.coroutines.launch
import malteish.athlete.R
import malteish.athlete.health.*
import malteish.athlete.ui.*
import malteish.waistline.Nutrients

@Composable
internal fun <T> MetricPicker(choices: List<T>, selected: T, title: (T) -> String, choose: (T) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text(title(selected) + "  ▾") }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            for (choice in choices) DropdownMenuItem(
                text = { Text((if (choice == selected) "✓  " else "") + title(choice)) },
                onClick = { choose(choice); expanded = false },
            )
        }
    }
}

@Composable
internal fun HealthStatus(vm: HealthViewModel, problems: Set<Problem>) {
    if (Problem.UNAVAILABLE in problems) Text(stringResource(R.string.hc_no_service), color = MaterialTheme.colorScheme.error)
    if (Problem.FAILED in problems) Text(stringResource(R.string.hc_fail), color = MaterialTheme.colorScheme.error)
    if (Problem.DENIED in problems) {
        Text(stringResource(R.string.hc_denied), color = MaterialTheme.colorScheme.error)
        PermissionSettings()
    }
    if (Problem.HISTORY in problems) HistoryAccess(vm)
}

@Composable
internal fun IntakeRows(rows: List<Reading>, kcal: Boolean, select: ((String) -> Unit)? = null) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val byKey = rows.associateBy(Reading::metric)
    @Composable fun nutrient(key: String) {
        val row = byKey[key]
        val value = row?.let { amount(it.value, it.unit, kcal, locale) } ?: "–"
        val help = GlossaryMetric.forArea(Area.NUTRITION, key)
        val modifier = if (select != null) Modifier.clickable(role = Role.Button) { select(key) } else Modifier.metricHelp(help)
        Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(context.nutrient(key))
                if (row?.partial == true) Muted(stringResource(R.string.hc_partial))
            }
            Text("$value ⓘ", if (select == null) Modifier else Modifier.metricHelp(help),
                style = MaterialTheme.typography.bodyLarge.tabular(), fontWeight = FontWeight.Medium)
        }
    }
    Muted(stringResource(R.string.hc_day_open))
    primaryNutrients.forEach { nutrient(it) }
    val additional = byKey.keys - primaryNutrients.toSet()
    if (additional.isNotEmpty()) Disclosure(stringResource(R.string.hc_more_food)) {
        additional.sortedBy { context.nutrient(it) }.forEach { nutrient(it) }
    }
    Muted(stringResource(R.string.hc_unknown_quality))
}

@Composable
private fun TrendSummary(point: DayPoint, last: Reading?, unit: String, kcal: Boolean, nutrient: Boolean, metric: GlossaryMetric) {
    val locale = LocalConfiguration.current.locales[0]
    val coverage = stringResource(R.string.hc_coverage, point.coverage)
    val noValue = stringResource(if (nutrient) R.string.hc_no_nutrients else R.string.hc_daily_missing)
    val daily = point.daily?.let { amount(it, unit, kcal, locale) } ?: noValue
    FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.metricHelp(metric)) {
            Muted(stringResource(if (nutrient) R.string.hc_total else R.string.hc_daily) + " ⓘ")
            Text(daily, style = if (point.daily == null) MaterialTheme.typography.titleMedium
                else MaterialTheme.typography.headlineSmall.tabular())
            if (point.partial) Muted(stringResource(R.string.hc_partial))
            if (point.samples.size > 1) Muted(pluralStringResource(R.plurals.hc_measurements,
                point.samples.size, point.samples.size))
        }
        Column(Modifier.metricHelp(GlossaryMetric.ROLLING)) {
            Muted(stringResource(R.string.hc_rolling) + " ⓘ")
            Text(amount(point.rolling, unit, kcal, locale), style = MaterialTheme.typography.headlineSmall.tabular(),
                color = MaterialTheme.colorScheme.primary)
            Muted(coverage)
            if (point.rollingPartial) Muted(stringResource(R.string.hc_partial_week))
        }
    }
    if (point.rolling == null) Muted(stringResource(R.string.hc_minimum))
    point.difference?.let { delta ->
        val deltaUnit = if (unit == "%") stringResource(R.string.hc_pp) else unit
        val change = (if (delta > 0) "+" else "") + amount(delta, deltaUnit, kcal, locale)
        Text(stringResource(R.string.hc_delta, change), Modifier.metricHelp(GlossaryMetric.ROLLING),
            style = MaterialTheme.typography.bodyMedium)
    }
    if (last != null && !nutrient) {
        Muted(stringResource(R.string.hc_last_when, amount(last.value, unit, kcal, locale),
            last.instant?.let { Format.dateTime(it.toEpochMilli(), last.zone) } ?: last.date.label(locale)))
    }
}

@Composable
internal fun OriginNote(source: Source?, snapshot: HealthSnapshot, area: Area, day: LocalDate) {
    val context = LocalContext.current
    if (source != null && source.origin.isNotEmpty()) {
        val stamp = snapshot.lastRead(area, day)
        val details = listOfNotNull(context.sourceName(source.origin), source.zone.id,
            stamp?.let { stringResource(R.string.hc_at, Format.dateTime(it.toEpochMilli(), source.zone)) })
        Muted(details.joinToString(" · "))
    } else Muted(stringResource(R.string.hc_not_active))
}

@Composable
fun TrendsScreen(route: Route.HealthTrend, navigator: Navigator, vm: HealthViewModel = viewModel()) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val loaded by vm.sources.collectAsStateWithLifecycle()
    val sources = loaded ?: return
    val kcal by vm.kcal.collectAsStateWithLifecycle()
    val nutrition = route.area == Area.NUTRITION.name
    var area by rememberSaveable(route.area) { mutableStateOf(Area.entries.firstOrNull { it.name == route.area } ?: Area.WEIGHT) }
    var selectedNutrient by rememberSaveable { mutableStateOf(Nutrients.ENERGY) }
    var selectedField by rememberSaveable(route.field) { mutableStateOf(route.field) }
    val today = rememberToday()
    val window = rememberDateWindow(runCatching { LocalDate.parse(route.day) }.getOrNull()?.coerceIn(BEGINNING, today) ?: today,
        if (route.area == Area.CUSTOM.name) 90 else 14, today, route.day.isEmpty())
    val period = window.period
    val day = window.date
    val current = sources.at(area, today)
    val setup = current?.origin.isNullOrEmpty()
    val snapshot = rememberHealth(vm, sources, setOf(area), period, today)
    val values = remember(snapshot.rows, area) { snapshot.rows.filter { it.area == area } }
    val fields = if (area == Area.CUSTOM) {
        val choices by vm.customFields.collectAsStateWithLifecycle(emptyList())
        choices
    } else emptyList()
    fun label(field: Pair<String, String>) = listOf(field.first, field.second).filter { it.isNotBlank() }.joinToString(" · ")
    val fieldKeys = remember(fields) { fields.associateWith { Targets.key(Area.CUSTOM, it.first, it.second) } }
    val field = fields.firstOrNull { fieldKeys[it] == selectedField } ?: fields.firstOrNull()
    val metric = if (nutrition) selectedNutrient else if (area == Area.CUSTOM) field?.first.orEmpty() else area.metric
    val unit = if (area == Area.CUSTOM) field?.second.orEmpty() else values.lastOrNull { it.metric == metric }?.unit
        ?: if (nutrition) Nutrients.unit(metric).orEmpty() else area.unit
    val readings = remember(values, metric, unit) { values.filter { it.metric == metric && it.unit == unit } }
    val lastObservation = if (nutrition || setup || metric.isBlank()) null else key(area, metric, unit, day) {
        val saved by remember(area, metric, unit, day) {
            vm.lastObserved(area, metric, unit, day)
        }.collectAsStateWithLifecycle(null)
        saved ?: readings.lastOrNull { it.date <= day }
    }
    val points = remember(readings, period, today) { trend(readings, period, today) }
    val point = points.first { it.date == day }
    val title = if (nutrition) context.nutrient(metric) else if (area == Area.CUSTOM && field != null) field.first
        else stringResource(area.label)
    val viewport = window.viewport()
    val problems = snapshot.issues[area].orEmpty()
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var table by rememberSaveable { mutableStateOf(false) }
    val failed by vm.failed.collectAsStateWithLifecycle()
    val targetKey = remember(area, metric, unit) { Targets.key(area, metric, unit) }
    val targets = key(targetKey) {
        val loadedTargets by remember(targetKey) { vm.targets(targetKey) }.collectAsStateWithLifecycle(null)
        loadedTargets
    }

    LazyColumn(state = state, contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (nutrition) {
                    val options = (primaryNutrients + values.map(Reading::metric) + metric).distinct()
                    MetricPicker(options, metric, context::nutrient) { selectedNutrient = it }
                } else {
                    MetricPicker(Area.scale + Area.CUSTOM, area, { resources.getString(it.label) }) { area = it }
                    TextButton(onClick = {
                        if (navigator.stack.getOrNull(navigator.stack.lastIndex - 1) is Route.BodyOverview) navigator.back()
                        else navigator.push(Route.BodyOverview(day.toString()))
                    }) { Text(stringResource(R.string.hc_overview)) }
                }
                if (!setup) TextButton(onClick = { vm.refresh.value++ }, enabled = !snapshot.refreshing) {
                    Text(stringResource(if (snapshot.refreshing) R.string.hc_reading else R.string.hc_recent))
                }
            }
            if (area == Area.CUSTOM && field != null) MetricPicker(fields, field, ::label) { selectedField = fieldKeys.getValue(it) }
        }
        if (failed) item { Text(stringResource(R.string.hc_failed_save), color = MaterialTheme.colorScheme.error) }
        if (setup) item {
            SectionCard(stringResource(R.string.hc_choose)) { SourceEditor(vm, area, sources) }
        }
        if (!setup && Problem.DENIED in problems) item {
            ReadAgain(vm, area)
        }
        if (!setup || values.isNotEmpty() || sources.any { it.area == area && it.origin.isNotEmpty() }) {
            item {
                SectionCard(null) {
                    DayPicker(window, today)
                    TrendSummary(point, lastObservation, unit, kcal, nutrition, GlossaryMetric.forArea(area, metric))
                    if (lastObservation != null && lastObservation.date !in period) {
                        TextButton(onClick = { window.choose(lastObservation.date, today) }) {
                            Text(stringResource(R.string.hc_show_last))
                        }
                    }
                    targets?.on(day)?.let {
                        Text(stringResource(R.string.hc_target_label, amount(it.value, unit, kcal, locale)))
                    }
                    if (points.any { it.daily != null || it.rolling != null }) {
                        val switches = sources.filter { it.area == area && it.since in period }.map { it.since }
                        DailyChart(points, title, unit, kcal, window, today, viewport, nutrition, switches,
                            targets = targets ?: Targets())
                    } else if (!snapshot.refreshing && problems.none { it != Problem.HISTORY }) {
                        Muted(stringResource(when {
                            nutrition -> R.string.hc_no_food
                            area == Area.CUSTOM || current?.origin == Origins.OPEN_SCALE -> R.string.hc_no_local_measurements
                            else -> R.string.hc_origin_not_found
                        }))
                    }
                    PeriodPicker(window, today)
                    OriginNote(sources.at(area, day), snapshot, area, day)
                    HealthStatus(vm, problems - Problem.DENIED)
                }
            }
            if (nutrition) item {
                SectionCard(stringResource(R.string.hc_details_day)) {
                    IntakeRows(values.filter { it.date == day }, kcal) { key ->
                        selectedNutrient = key
                        scope.launch { state.animateScrollToItem(0) }
                    }
                    EnergyChoice(vm)
                }
            } else item {
                SectionCard(stringResource(R.string.hc_details, day.label(locale))) {
                    if (point.samples.isEmpty()) Muted(stringResource(R.string.hc_daily_missing))
                    for (sample in point.samples) {
                        val whenText = sample.instant?.let { Format.time(it.toEpochMilli(), sample.zone) }
                            ?: stringResource(R.string.hc_date_only)
                        MetricRow(whenText, amount(sample.value, sample.unit, kcal, locale),
                            context.sourceName(sample.origin) + " · " + sample.zone.id,
                            stringResource(R.string.hc_at, Format.dateTime(sample.readAt.toEpochMilli(), sample.zone)),
                            metric = GlossaryMetric.forArea(area, metric))
                        if (Origins.healthConnect(sample.origin) && sample.revision > 0) {
                            Muted(stringResource(R.string.hc_source_updated, Format.dateTime(sample.revision, sample.zone)))
                        }
                        if (sample.origin == Origins.LOCAL) key(sample.id) {
                            Disclosure(stringResource(R.string.hc_raw_trials)) {
                                val session by produceState<Result<BodySession>?>(null, sample.id, sample.revision) {
                                    value = try {
                                        Result.success(checkNotNull(vm.ownSession(sample.id.substringBefore('/'))))
                                    } catch (e: kotlinx.coroutines.CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        Result.failure(e)
                                    }
                                }
                                session?.getOrNull()?.let { SessionValues(it) } ?: Muted(stringResource(
                                    if (session == null) R.string.hc_loading_trials else R.string.hc_missing_trials))
                            }
                        }
                    }
                    if (area == Area.BMR) {
                        Muted(stringResource(R.string.hc_bmr_note))
                        EnergyChoice(vm)
                    }
                    if (area == Area.LEAN || area == Area.WATER) Muted(stringResource(R.string.hc_mass_note))
                }
            }
            item {
                if (targets != null && metric.isNotEmpty() && unit.isNotEmpty()) {
                    TargetEditor(vm, targetKey, day, targets, unit, kcal, area)
                }
                Disclosure(stringResource(R.string.hc_method)) {
                    Text(stringResource(if (nutrition) R.string.hc_intake_method else R.string.hc_method_text))
                }
                OutlinedButton(onClick = { table = !table }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.hc_table) + if (table) "  ▴" else "  ▾")
                }
                if (table) {
                    Muted(stringResource(R.string.hc_table_hint))
                    HealthCsv(R.string.hc_days_csv, R.string.hc_day_csv_hint,
                        "athlete-${area.name.lowercase()}-${period.first}-${period.last}.csv") {
                        trendTable(points.filter { it.date <= today }, area, metric, unit, kcal, sources, snapshot)
                    }
                }
            }
            if (table) items(points.asReversed().filter { it.date <= today }, key = { it.date.toEpochDay() }) { entry ->
                Column(Modifier.fillMaxWidth().clickable(role = Role.Button) {
                    window.choose(entry.date, today)
                    scope.launch { state.animateScrollToItem(0) }
                }.padding(vertical = 6.dp)) {
                    Text(entry.date.label(locale), style = MaterialTheme.typography.titleSmall)
                    Text(listOf(amount(entry.daily, unit, kcal, locale), amount(entry.rolling, unit, kcal, locale),
                        stringResource(R.string.hc_coverage, entry.coverage)).joinToString("  ·  "),
                        style = MaterialTheme.typography.bodyMedium.tabular())
                    if (entry.partial) Muted(stringResource(R.string.hc_partial))
                    if (entry.rollingPartial) Muted(stringResource(R.string.hc_partial_week))
                    Muted(context.sourceName(sources.at(area, entry.date)?.origin))
                }
                HorizontalDivider()
            }
        }
        item {
            if (!nutrition) NavigationRow(stringResource(R.string.hc_measurements_title),
                stringResource(R.string.hc_quick_measurement), R.drawable.ic_note) { navigator.push(Route.BodyMeasurements) }
            if (!setup) Disclosure(stringResource(R.string.hc_change),
                summary = context.sourceName(current.origin), icon = R.drawable.ic_sliders) {
                SourceEditor(vm, area, sources)
            }
            NavigationRow(stringResource(R.string.hc_sources), stringResource(R.string.hc_sources_hint),
                R.drawable.ic_sliders) { navigator.push(Route.HealthSources) }
            NavigationRow(stringResource(R.string.hc_pick_data), icon = R.drawable.ic_note) { navigator.push(Route.HealthFiles) }
            NavigationRow(stringResource(R.string.hc_day), icon = R.drawable.ic_today) { navigator.push(Route.HealthDay(day.toString())) }
        }
    }
}
