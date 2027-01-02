package malteish.athlete.ui.strength

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.ZoneId
import malteish.athlete.R
import malteish.athlete.plan.MeasurementProfile
import malteish.athlete.strength.Best
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.DatedSet
import malteish.athlete.strength.Exercise
import malteish.athlete.strength.ExerciseDay
import malteish.athlete.strength.LoadConvention
import malteish.athlete.strength.Workout
import malteish.athlete.strength.allowedFields
import malteish.athlete.strength.canMerge
import malteish.athlete.strength.equipmentName
import malteish.athlete.strength.hasStoredSets
import malteish.athlete.strength.isAddedLoad
import malteish.athlete.strength.personalBests
import malteish.athlete.strength.progress
import malteish.athlete.strength.setsByExercise
import malteish.athlete.strength.setsOf
import malteish.athlete.ui.ChoiceChip
import malteish.athlete.ui.Disclosure
import malteish.athlete.ui.ExerciseValues
import malteish.athlete.ui.Format
import malteish.athlete.ui.GlossaryMetric
import malteish.athlete.ui.MetricRow
import malteish.athlete.ui.Muted
import malteish.athlete.ui.Navigator
import malteish.athlete.ui.Route
import malteish.athlete.ui.SectionCard
import malteish.athlete.ui.chart.CalendarAxis
import malteish.athlete.ui.chart.ChartPoint
import malteish.athlete.ui.chart.ChartPointPicker
import malteish.athlete.ui.chart.ChartSelection
import malteish.athlete.ui.chart.ChartSeries
import malteish.athlete.ui.chart.SeriesHit
import malteish.athlete.ui.chart.SeriesStyle
import malteish.athlete.ui.chart.TimeSeriesChart
import malteish.athlete.ui.chart.rememberChartViewport
import malteish.athlete.ui.dayLabel
import malteish.athlete.ui.tabular

private const val DAY_MS = 86_400_000L
private const val MAX_GAP_DAYS = 30

private fun LazyListScope.insetItem(key: String? = null, content: @Composable () -> Unit) {
    item(key = key) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { content() }
    }
}

/** What the progress chart of an exercise shows; one series at a time (spec 3.8). */
enum class ProgressMetric { TOP_LOAD, TOTAL_REPS, WORKING_SETS, MAX_DURATION, UNLOADED_DURATION, MAX_DISTANCE }

fun metricsFor(profile: MeasurementProfile): List<ProgressMetric> {
    // A time with added weight or assistance is not comparable with one without, so it is no point of the same line.
    if (profile == MeasurementProfile.BODYWEIGHT_TIME) return listOf(ProgressMetric.UNLOADED_DURATION, ProgressMetric.TOP_LOAD, ProgressMetric.WORKING_SETS)
    val f = allowedFields(profile)
    return buildList {
        if ("load" in f) add(ProgressMetric.TOP_LOAD)
        // For a skill the best hold says more than the number of attempts.
        if (profile == MeasurementProfile.ATTEMPTS_TIME) add(ProgressMetric.MAX_DURATION)
        if ("reps" in f) add(ProgressMetric.TOTAL_REPS)
        if ("durationSeconds" in f && ProgressMetric.MAX_DURATION !in this) add(ProgressMetric.MAX_DURATION)
        if ("distanceMeters" in f) add(ProgressMetric.MAX_DISTANCE)
        add(ProgressMetric.WORKING_SETS)
    }
}

fun ExerciseDay.value(m: ProgressMetric): Double? = when (m) {
    ProgressMetric.TOP_LOAD -> topLoadMilli?.let { it / 1000.0 }
    ProgressMetric.TOTAL_REPS -> totalReps?.toDouble()
    ProgressMetric.WORKING_SETS -> workingSets.toDouble()
    ProgressMetric.MAX_DURATION -> maxDurationS?.toDouble()
    ProgressMetric.UNLOADED_DURATION -> maxUnloadedDurationS?.toDouble()
    ProgressMetric.MAX_DISTANCE -> maxDistanceM?.toDouble()
}

/**
 * Strength progress of one exercise (spec 3.8 "Kraftverlauf je Übung"; spec 6: tapping the exercise shows all
 * earlier sets of this variant, the earlier notes and the personal bests), with its instructions (spec 3.10).
 */
@Composable
fun ExerciseDetailScreen(ref: String, vm: StrengthViewModel, navigator: Navigator, start: ProgressMetric? = null, search: String = "") {
    val data by vm.data.collectAsStateWithLifecycle()
    val d = data ?: run { Muted("…", Modifier.padding(16.dp)); return }
    val catalogue = remember(d.exercises) { vm.catalogue(d) }
    val exercise = catalogue[ref] ?: run { Muted(stringResource(R.string.strength_unknown_exercise), Modifier.padding(16.dp)); return }
    val lang = catalogueLanguage()
    val loc = locale()
    val sets = remember(d, ref) { setsOf(ref, d.workouts) }
    val byWorkout = remember(sets) { sets.groupBy { it.workoutId } }
    val days = remember(sets) { progress(sets) }
    val bests = remember(sets) { personalBests(sets) }
    val metrics = metricsFor(exercise.profile)
    var metric by rememberSaveable(ref) { mutableStateOf(start?.takeIf { it in metrics } ?: metrics.firstOrNull { m -> days.any { it.value(m) != null } } ?: metrics.first()) }
    val combined = ProgressMetric.TOP_LOAD in metrics && ProgressMetric.TOTAL_REPS in metrics &&
        sets.any { it.set.isWorkingSet && it.set.values.loadMilli != null && (it.set.values.reps ?: 0) > 0 }
    var mode by rememberSaveable(ref) { mutableStateOf(if (start == null && combined) LoadView.SETS else LoadView.STANDARD) }
    var minimum by rememberSaveable(ref) { mutableStateOf(5) }
    val view = if (combined && metric == ProgressMetric.TOP_LOAD) mode else LoadView.STANDARD
    var editing by rememberSaveable { mutableStateOf(false) }
    var merging by rememberSaveable { mutableStateOf(false) }
    var mergeInto by rememberSaveable { mutableStateOf<String?>(null) }
    var stillPlanned by rememberSaveable { mutableStateOf(false) }
    val unit = unitLabel(exercise.profile, stringResource(R.string.strength_unit_level))

    LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (days.isNotEmpty()) {
            item {
                Column(Modifier.fillMaxWidth()) {
                    Text(exercise.name(lang), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleLarge)
                    FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        fun show(v: LoadView) { metric = ProgressMetric.TOP_LOAD; mode = v }
                        if (combined) {
                            ChoiceChip(view == LoadView.SETS, { show(LoadView.SETS) }, { Text(stringResource(R.string.load_sets)) })
                            ChoiceChip(view == LoadView.MINIMUM, { show(LoadView.MINIMUM) }, { Text(stringResource(R.string.load_minimum, minimum)) })
                            if (exercise.profile == MeasurementProfile.WEIGHT_REPS) {
                                ChoiceChip(view == LoadView.ESTIMATE, { show(LoadView.ESTIMATE) }, { Text("e1RM") })
                            }
                        }
                        metrics.forEach { m ->
                            ChoiceChip(view == LoadView.STANDARD && metric == m, { metric = m; mode = LoadView.STANDARD }, { Text(metricLabel(m)) })
                        }
                    }
                    if (view == LoadView.MINIMUM) {
                        FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (n in listOf(3, 4, 5, 8, 10, 12)) {
                                ChoiceChip(minimum == n, { minimum = n }, { Text(n.toString()) })
                            }
                        }
                    }
                    if (view == LoadView.SETS) RepLegend()
                    val label = when (view) {
                        LoadView.STANDARD -> metricLabel(metric)
                        LoadView.MINIMUM -> stringResource(R.string.load_minimum, minimum)
                        LoadView.ESTIMATE -> "e1RM"
                        LoadView.SETS -> stringResource(R.string.load_sets)
                    }
                    ProgressChart(days, metric, metricUnit(metric, unit), label, byWorkout, view, minimum, exercise.profile) { id ->
                        SetDetails(byWorkout.getValue(id), exercise.profile)
                        d.workouts.firstOrNull { it.id == id }?.note?.takeIf { it.isNotBlank() }?.let {
                            Text(stringResource(R.string.strength_workout_note) + ": " + it, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            insetItem {
                when (view) {
                    LoadView.SETS -> Muted(stringResource(R.string.load_sets_hint))
                    LoadView.MINIMUM -> Muted(stringResource(R.string.load_min_hint, minimum))
                    LoadView.ESTIMATE -> Muted(stringResource(R.string.load_estimate_hint))
                    LoadView.STANDARD -> if (days.size == 1) Muted(stringResource(R.string.strength_progress_single))
                        else Muted(stringResource(R.string.progress_chart_hint, MAX_GAP_DAYS))
                }
            }
        }
        insetItem {
            SectionCard(if (days.isEmpty()) exercise.name(lang) else stringResource(R.string.progress_exercise_info)) {
                Muted(listOfNotNull(categoryName(exercise.category), profileName(exercise.profile), exercise.ref, stringResource(R.string.strength_archived).takeIf { exercise.archived }).joinToString(" · "))
                if (isAddedLoad(exercise.profile)) {
                    Muted(stringResource(R.string.values_added_weight))
                } else if (loadUnitIsMass(exercise.profile)) {
                    Muted(stringResource(if (exercise.loadConvention == LoadConvention.PER_SIDE) R.string.strength_convention_per_side else R.string.strength_convention_total))
                }
                if (exercise.primaryMuscles.isNotEmpty()) Muted(stringResource(R.string.strength_muscles_line, exercise.primaryMuscles.map { muscleName(it) }.joinToString(), exercise.secondaryMuscles.map { muscleName(it) }.joinToString().ifEmpty { "–" }))
                if (exercise.equipment != null) { Muted(stringResource(R.string.strength_equipment) + ": " + equipmentName(exercise, lang)) }
                exercise.variantOf?.let { v -> Muted(stringResource(R.string.strength_variant_of, catalogue[v]?.name(lang) ?: v)) }
                InstructionBlock(exercise)
                if (exercise.custom) OutlinedButton(onClick = { editing = true }) { Text(stringResource(R.string.strength_edit_exercise)) }
                if (exercise.custom && !exercise.archived) OutlinedButton(onClick = { merging = true }) { Text(stringResource(R.string.strength_merge)) }
                if (stillPlanned) Text(stringResource(R.string.strength_merge_planned, exercise.name(lang)), color = MaterialTheme.colorScheme.error)
            }
        }
        insetItem { FamilyCard(exercise, catalogue, d.workouts, navigator) }
        insetItem {
            Disclosure(stringResource(R.string.strength_bests)) {
                Muted(stringResource(R.string.strength_bests_info))
                if (sets.isEmpty()) Muted(stringResource(R.string.strength_no_sets_yet))
                bests.maxLoad?.let { BestRow(stringResource(R.string.strength_best_load), if (isAddedLoad(exercise.profile)) loadText(it.value, exercise.profile) else decimal(it.value, loc) + " " + unit, it) }
                bests.maxReps?.let { BestRow(stringResource(R.string.strength_best_reps), it.value.toString(), it) }
                if (exercise.profile == MeasurementProfile.BODYWEIGHT_TIME) {
                    bests.durationByLoad[0]?.let { BestRow(stringResource(R.string.strength_metric_unloaded_duration), Format.duration(it.value * 1000), it) }
                    val loaded = bests.durationByLoad.filterKeys { it != 0L }
                    if (loaded.isNotEmpty()) Text(stringResource(R.string.strength_best_duration_by_load), style = MaterialTheme.typography.titleSmall)
                    loaded.entries.reversed().forEach { (load, b) -> BestRow(loadText(load, exercise.profile), Format.duration(b.value * 1000), b) }
                } else {
                    bests.maxDuration?.let { BestRow(stringResource(R.string.strength_best_duration), Format.duration(it.value * 1000), it) }
                }
                bests.maxDistance?.let { BestRow(stringResource(R.string.strength_best_distance), "${it.value} m", it) }
                if (bests.loadByReps.isNotEmpty()) {
                    Text(stringResource(R.string.strength_best_load_by_reps), style = MaterialTheme.typography.titleSmall)
                    bests.loadByReps.forEach { (reps, b) ->
                        BestRow(stringResource(R.string.strength_reps_value, reps), decimal(b.value, loc) + " " + unit, b, GlossaryMetric.BEST_LOAD)
                    }
                }
                if (bests.repsByLoad.size > 1) {
                    Text(stringResource(R.string.strength_best_reps_by_load), style = MaterialTheme.typography.titleSmall)
                    bests.repsByLoad.entries.reversed().forEach { (load, b) ->
                        BestRow(decimal(load, loc) + " " + unit, stringResource(R.string.strength_reps_value, b.value.toInt()), b, GlossaryMetric.BEST_REPS)
                    }
                }
            }
        }
        insetItem { ExerciseValues(exercise, d.workouts, catalogue, days, metric, setsOnly = view != LoadView.STANDARD) }
        if (sets.isNotEmpty()) {
            insetItem { Text(stringResource(R.string.strength_all_sets), style = MaterialTheme.typography.titleMedium) }
            byWorkout.values.reversed().forEach { group ->
                insetItem(key = group.first().workoutId) {
                    WorkoutSets(group, exercise.profile) { navigator.push(Route.Workout(group.first().workoutId)) }
                    HorizontalDivider()
                }
            }
        }
    }
    if (merging) {
        ExercisePicker(
            catalogue, onDismiss = { merging = false }, onPick = { mergeInto = it.ref; merging = false }, onCreate = null,
            createdUtcMs = vm::createdNow, accept = { canMerge(exercise, it) },
            // The other exercise is probably called much the same. Without a match the whole list is more use.
            initialQuery = search.takeIf { s -> catalogue.search(s, lang).any { canMerge(exercise, it) } }.orEmpty(),
        )
    }
    mergeInto?.let { catalogue[it] }?.let { target ->
        AlertDialog(
            onDismissRequest = { mergeInto = null },
            title = { Text(stringResource(R.string.strength_merge_title)) },
            text = { Text(stringResource(R.string.strength_merge_text, exercise.name(lang), target.name(lang))) },
            confirmButton = {
                TextButton(onClick = {
                    mergeInto = null
                    vm.mergeExercise(exercise, target) { merged -> if (merged) navigator.replaceTop(Route.ExerciseDetail(target.ref)) else stillPlanned = true }
                }) { Text(stringResource(R.string.strength_merge_action)) }
            },
            dismissButton = { TextButton(onClick = { mergeInto = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (editing) {
        ExerciseEditDialog(exercise, catalogue, hasSets = hasStoredSets(ref, d.workouts), createdUtcMs = vm::createdNow, onDismiss = { editing = false }, onSave = { vm.saveExercise(it); editing = false })
    }
}

/** The other exercises of the same family with what was reached there, the ones trained last on top. */
@Composable
private fun FamilyCard(exercise: Exercise, catalogue: Catalogue, workouts: List<Workout>, navigator: Navigator) {
    val lang = catalogueLanguage()
    val family = remember(catalogue, exercise.ref) {
        val head = catalogue.family(exercise.ref)
        catalogue.active(lang).filter { it.ref != exercise.ref && catalogue.family(it.ref) == head }
    }
    if (family.isEmpty()) return
    val logged = remember(workouts, family) { setsByExercise(workouts, family.map { it.ref }.toSet()) }
    Disclosure(stringResource(R.string.strength_variants), summary = stringResource(R.string.strength_variants_trained, logged.size, family.size)) {
        family.sortedByDescending { e -> logged[e.ref]?.last()?.startUtcMs ?: Long.MIN_VALUE }.forEach { e ->
            val sets = logged[e.ref]
            StepLine(e.name(lang), sets?.let { listOfNotNull(dayLabel(it.last().localDate), bestText(it, e.profile)).joinToString(" · ") }) {
                navigator.push(Route.ExerciseDetail(e.ref))
            }
        }
    }
}

private fun loadUnitIsMass(p: MeasurementProfile) = malteish.athlete.strength.loadUnit(p) == "kg"

@Composable
internal fun metricLabel(m: ProgressMetric): String = stringResource(
    when (m) {
        ProgressMetric.TOP_LOAD -> R.string.strength_metric_top_load
        ProgressMetric.TOTAL_REPS -> R.string.strength_metric_total_reps
        ProgressMetric.WORKING_SETS -> R.string.strength_metric_working_sets
        ProgressMetric.MAX_DURATION -> R.string.strength_metric_max_duration
        ProgressMetric.UNLOADED_DURATION -> R.string.strength_metric_unloaded_duration
        ProgressMetric.MAX_DISTANCE -> R.string.strength_metric_max_distance
    },
)

private fun metricUnit(m: ProgressMetric, loadUnit: String): String = when (m) {
    ProgressMetric.TOP_LOAD -> loadUnit
    ProgressMetric.TOTAL_REPS, ProgressMetric.WORKING_SETS -> ""
    ProgressMetric.MAX_DURATION, ProgressMetric.UNLOADED_DURATION -> "s"
    ProgressMetric.MAX_DISTANCE -> "m"
}

@Composable
private fun BestRow(label: String, value: String, best: Best, metric: GlossaryMetric? = null) {
    MetricRow(label, value, origin = stringResource(R.string.strength_best_origin, dayLabel(best.set.localDate)), metric = metric)
}

@Composable
private fun ProgressChart(
    days: List<ExerciseDay>,
    metric: ProgressMetric,
    unit: String,
    label: String,
    byWorkout: Map<String, List<DatedSet>>,
    view: LoadView,
    minimum: Int,
    profile: MeasurementProfile,
    details: @Composable (String) -> Unit,
) {
    val loc = locale()
    val zone = remember { ZoneId.systemDefault() }
    // A missing measurement removes a point, but the workout is still reachable with the arrows.
    val measured = remember(days, byWorkout, metric, view, minimum) { loadPoints(days, byWorkout, metric, view, minimum) }
    val points = remember(measured) { measured.map { it.point } }
    val scatter = view == LoadView.SETS
    var pickedSet by rememberSaveable { mutableStateOf<String?>(null) }
    val viewport = rememberChartViewport(days.first().startUtcMs - DAY_MS, days.last().startUtcMs + DAY_MS, 7 * DAY_MS)
    var selectedId by rememberSaveable { mutableStateOf<String?>(measured.lastOrNull()?.day?.workoutId ?: days.last().workoutId) }
    val selectedIndex = days.indexOfFirst { it.workoutId == selectedId }
    val index = if (selectedIndex < 0 && (points.isEmpty() || days.size == 1 || selectedId != null)) days.lastIndex else selectedIndex
    val day = days.getOrNull(index)
    val picked = measured.indexOfFirst { it.day == day && it.source?.set?.set?.id == pickedSet }
    val pointIndex = if (picked >= 0) picked else measured.indexOfFirst { it.day == day }
    val current = measured.getOrNull(pointIndex)
    fun step(delta: Int) {
        val target = days.getOrNull(if (index < 0) days.lastIndex else index + delta) ?: return
        selectedId = target.workoutId
        viewport.show(target.startUtcMs)
    }
    if (points.isNotEmpty() && (scatter || days.size > 1)) {
        val series = remember(measured, label, scatter) {
            listOf(ChartSeries(label, points, maxGapX = MAX_GAP_DAYS * DAY_MS,
                style = if (scatter) SeriesStyle.POINTS else SeriesStyle.LINE,
                symbols = if (scatter) measured.map { repSymbol(requireNotNull(it.source?.set?.values?.reps)) } else emptyList(),
            ))
        }
        val selection = day?.let {
            val i = pointIndex
            val hit = points.getOrNull(i)?.let { point -> SeriesHit(0, i, point) }
            ChartSelection(it.startUtcMs, listOf(hit))
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            TimeSeriesChart(
                series = series,
                height = (maxWidth * 0.8f).coerceIn(280.dp, 420.dp),
                compactAxis = true,
                viewport = viewport,
                xAxis = remember(loc) { CalendarAxis(zone, loc) },
                yUnit = unit,
                description = stringResource(R.string.strength_chart_description, label, points.size),
                tooltip = { emptyList() },
                pointPicker = ChartPointPicker(
                    selection,
                    pick = { result ->
                        val hit = result.hit(0)?.let { measured[it.pointIndex] }
                        selectedId = hit?.day?.workoutId
                        pickedSet = hit?.source?.set?.set?.id
                    },
                    step = ::step,
                ),
            )
        }
    } else if (points.isEmpty()) {
        Muted(stringResource(R.string.values_metric_empty), Modifier.padding(horizontal = 16.dp))
    }
    val shown = day ?: return
    val previous = stringResource(R.string.progress_previous_workout)
    val next = stringResource(R.string.progress_next_workout)
    OutlinedCard(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (shown.startKnown) Format.dateTime(shown.startUtcMs, zone) else shown.localDate,
                style = MaterialTheme.typography.titleSmall,
            )
            val value = current?.point?.y?.let {
                if (metric == ProgressMetric.TOP_LOAD && isAddedLoad(profile)) return@let loadText(Math.round(it * 1000), profile)
                val number = if (metric == ProgressMetric.TOP_LOAD) decimal(Math.round(it * 1000), loc) else it.toLong().toString()
                if (unit.isEmpty()) number else "$number $unit"
            } ?: "–"
            if (!scatter || current == null) Muted("$label: $value")
            current?.source?.let { source ->
                val position = byWorkout.getValue(shown.workoutId).indexOf(source) + 1
                val assumed = view == LoadView.ESTIMATE && source.set.rir == null && !source.set.flags.failure
                Text(stringResource(R.string.load_source, position, setText(source.set.values, profile)))
                if (assumed) Muted(stringResource(R.string.load_unknown))
            }
            if (metric != ProgressMetric.WORKING_SETS) {
                Muted(stringResource(R.string.strength_metric_working_sets) + ": " + shown.workingSets)
            }
            if (days.size > 1) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { step(-1) }, enabled = index > 0) {
                        Text("◀", Modifier.semantics { contentDescription = previous })
                    }
                    TextButton(onClick = { step(1) }, enabled = index < days.lastIndex) {
                        Text("▶", Modifier.semantics { contentDescription = next })
                    }
                    if (points.isNotEmpty()) {
                        TextButton(onClick = { selectedId = null }) { Text(stringResource(R.string.chart_close)) }
                    }
                }
            }
            HorizontalDivider()
            details(shown.workoutId)
        }
    }
}

@Composable
private fun WorkoutSets(group: List<DatedSet>, profile: MeasurementProfile, onOpen: () -> Unit) {
    androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 6.dp)) {
        Text(dayLabel(group.first().localDate), style = MaterialTheme.typography.titleSmall)
        SetDetails(group, profile)
    }
}

@Composable
private fun SetDetails(group: List<DatedSet>, profile: MeasurementProfile) {
    group.forEachIndexed { index, s ->
        val flags = buildList {
            if (s.set.flags.warmup) add(stringResource(R.string.strength_flag_warmup))
            if (s.set.flags.drop) add(stringResource(R.string.strength_flag_drop))
            if (s.set.flags.failure) add(stringResource(R.string.strength_flag_failure))
            if (s.set.corrected.isNotEmpty()) add(stringResource(R.string.strength_corrected))
        }
        Row {
            Text(
                "${index + 1}.  " + setText(s.set.values, profile) + if (flags.isNotEmpty()) " (" + flags.joinToString() + ")" else "",
                style = MaterialTheme.typography.bodyMedium.tabular(),
            )
        }
    }
    group.mapNotNull { it.entryNote }.filter { it.isNotBlank() }.distinct().forEach { Text(stringResource(R.string.strength_note_line, it), style = MaterialTheme.typography.bodyMedium) }
}
