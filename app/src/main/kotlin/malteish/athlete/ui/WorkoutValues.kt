package malteish.athlete.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import malteish.athlete.R
import malteish.athlete.plan.Activity
import malteish.athlete.plan.LEVEL_UNIT
import malteish.athlete.plan.TableCsv
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.Exercise
import malteish.athlete.strength.ExerciseDay
import malteish.athlete.strength.LoadConvention
import malteish.athlete.strength.StrengthField
import malteish.athlete.strength.Workout
import malteish.athlete.strength.effectiveEntries
import malteish.athlete.strength.formatMilli
import malteish.athlete.strength.formatRir
import malteish.athlete.strength.isAddedLoad
import malteish.athlete.strength.loadUnit
import malteish.athlete.training.SubjectiveLoads
import malteish.athlete.ui.strength.ProgressMetric
import malteish.athlete.ui.strength.StrengthViewModel
import malteish.athlete.ui.strength.catalogueLanguage
import malteish.athlete.ui.strength.metricLabel
import malteish.athlete.ui.strength.value

internal enum class SetView { CURRENT, WORKING, ORIGINAL }

private fun Exercise.weightType(): String? = when {
    isAddedLoad(profile) -> "added_or_assistance"
    loadUnit(profile) == "kg" -> loadConvention.id
    else -> null
}

internal fun setValues(
    workouts: List<Workout>, catalogue: Catalogue, language: String, mode: SetView, exerciseRef: String? = null,
): DetailValues {
    val original = mode == SetView.ORIGINAL
    val rows = buildList {
        for (w in workouts.sortedByDescending { it.startUtcMs }) {
            for (entry in w.effectiveEntries()) {
                // Keep the selected variant fixed, including when a correction reassigned the entry.
                if (exerciseRef != null && exerciseRef != entry.exerciseRef) continue
                val ref = if (original) entry.entry.exerciseRef else entry.exerciseRef
                val exercise = catalogue[ref]
                // A load logged after the exercise was changed belongs to the new one, even if the change was taken back.
                val changedTo = w.corrections.filter { it.targetId == entry.entry.id && it.field == StrengthField.EXERCISE }.mapNotNull { it.value }
                val loaded = (listOf(ref, entry.exerciseRef) + changedTo).firstNotNullOfOrNull { key -> catalogue[key]?.takeIf { loadUnit(it.profile) != null } }
                val unit = loaded?.profile?.let(::loadUnit)
                for (s in entry.sets) {
                    if (!original && !s.counts) continue
                    if (mode == SetView.WORKING && !s.isWorkingSet) continue
                    val values = if (original) s.set.values else s.values
                    val flags = if (original) s.set.flags else s.flags
                    val rir = if (original) s.set.rir else s.rir
                    add(listOf(
                        w.localDate, exercise?.name(language) ?: ref, (s.position + 1).toString(),
                        values.loadMilli?.let(::formatMilli), unit.takeIf { values.loadMilli != null },
                        values.reps?.toString(), values.durationS?.toString(), values.distanceM?.toString(),
                        rir?.let(::formatRir), flags.encode().ifEmpty { null },
                        (entry.exerciseCorrected || s.corrected.isNotEmpty()).toString(), s.withdrawn.toString(),
                        loaded?.weightType()?.takeIf { values.loadMilli != null },
                        (w.manual || s.set.addedLater).toString(), Instant.ofEpochMilli(s.set.confirmedUtcMs).toString(),
                        entry.entry.note, ref, w.id, s.set.id,
                    ))
                }
            }
        }
    }
    return DetailValues(
        "strength-sets",
        listOf(
            ValueColumn("date", R.string.compare_col_date), ValueColumn("exercise", R.string.strength_field_exercise),
            ValueColumn("set", R.string.values_set), ValueColumn("load", R.string.q_load), ValueColumn("unit", R.string.values_unit),
            ValueColumn("reps", R.string.q_reps, "count"), ValueColumn("duration", R.string.q_duration, "s"),
            ValueColumn("distance", R.string.q_distance, "m"), ValueColumn("rir", R.string.strength_field_rir, "count"),
            ValueColumn("flags", R.string.strength_field_flags), ValueColumn("corrected", R.string.hrv_show_corrected),
            ValueColumn("withdrawn", R.string.values_withdrawn), ValueColumn("convention", R.string.values_convention),
            ValueColumn("added_later", R.string.state_manual), ValueColumn("confirmed_utc", R.string.values_confirmed),
            ValueColumn("entry_note", R.string.strength_exercise_note), ValueColumn("exercise_ref", R.string.values_ref),
            ValueColumn("workout_id", R.string.values_workout_id), ValueColumn("set_id", R.string.values_set_id),
        ),
        rows,
        filter = (exerciseRef?.let { "current exercise $it" } ?: "one workout") + ", " + when (mode) {
            SetView.CURRENT -> "current exercise and values, excluding withdrawals"
            SetView.WORKING -> "current working sets, excluding withdrawals, warm-ups and drop parts"
            SetView.ORIGINAL -> "exercise and values at confirmation, including withdrawn sets, current correction and withdrawal flags"
        },
        timeBase = R.string.values_set_date,
    )
}

internal fun workoutTotals(activity: Activity): DetailValues {
    val duration = activity.loadDurationMs
    val load = duration?.let { SubjectiveLoads.of(activity.rpe, it, activity.rpeRatedUtcMs) }
    val sets = activity.workout?.effectiveEntries().orEmpty().flatMap { it.sets }
    fun seconds(ms: Long?) = ms?.let { formatMilli(it) }
    return DetailValues(
        "strength-workout",
        listOf(
            ValueColumn("date", R.string.compare_col_date), ValueColumn("elapsed", R.string.strength_duration, "s"),
            ValueColumn("load_duration", R.string.values_load_duration, "s"), ValueColumn("strength", R.string.training_strength, "s"),
            ValueColumn("paused", R.string.unified_rest, "s"), ValueColumn("transition", R.string.unified_switching, "s"),
            ValueColumn("sets", R.string.q_sets, "count"), ValueColumn("working_sets", R.string.strength_metric_working_sets, "count"),
            ValueColumn("rpe", R.string.values_rpe, "0–10"), ValueColumn("subjective_load", R.string.load_subjective, "AU"),
            ValueColumn("rated_utc", R.string.values_rated), ValueColumn("manual", R.string.state_manual),
            ValueColumn("note", R.string.strength_workout_note),
            ValueColumn("start_utc", R.string.values_start), ValueColumn("workout_id", R.string.values_workout_id),
        ),
        listOf(listOf(
            activity.localDate.toString(), seconds(activity.elapsedMs), seconds(duration), seconds(activity.strengthMs),
            seconds(activity.timing?.paused), seconds(activity.timing?.transition), sets.count { it.counts }.toString(),
            sets.count { it.isWorkingSet }.toString(), activity.rpe?.toString(), TableCsv.number(load?.au, 4),
            activity.rpeRatedUtcMs?.let { Instant.ofEpochMilli(it).toString() }, activity.manual.toString(), activity.note,
            if (!activity.startKnown) null else Instant.ofEpochMilli(activity.startUtcMs).toString(), activity.id,
        )),
        filter = "one workout including movements, current durations and sets, subjective load = RPE × load_duration / 60",
    )
}

internal fun exerciseValues(exercise: Exercise, days: List<ExerciseDay>, metric: ProgressMetric): DetailValues {
    val column = when (metric) {
        ProgressMetric.TOP_LOAD -> ValueColumn("top_load", R.string.strength_metric_top_load, loadUnit(exercise.profile))
        ProgressMetric.TOTAL_REPS -> ValueColumn("total_reps", R.string.strength_metric_total_reps, "count")
        ProgressMetric.WORKING_SETS -> ValueColumn("working_sets", R.string.strength_metric_working_sets, "count")
        ProgressMetric.MAX_DURATION -> ValueColumn("max_duration", R.string.strength_metric_max_duration, "s")
        ProgressMetric.UNLOADED_DURATION -> ValueColumn("max_duration_without_load", R.string.strength_metric_unloaded_duration, "s")
        ProgressMetric.MAX_DISTANCE -> ValueColumn("max_distance", R.string.strength_metric_max_distance, "m")
    }
    return DetailValues(
        "exercise-progress",
        listOf(
            ValueColumn("date", R.string.compare_col_date), column, ValueColumn("exercise_ref", R.string.values_ref),
            ValueColumn("start_utc", R.string.values_start), ValueColumn("workout_id", R.string.values_workout_id),
        ),
        days.asReversed().map { d ->
            listOf(d.localDate, TableCsv.number(d.value(metric), 3), exercise.ref, if (d.startKnown) Instant.ofEpochMilli(d.startUtcMs).toString() else null, d.workoutId)
        },
        filter = "current sets per workout, no withdrawals or warm-ups, zero reps excluded from top load, " +
            "drop parts excluded from working set count" + exercise.weightType()?.let { ", weight convention $it" }.orEmpty(),
    )
}

@Composable
internal fun WorkoutValues(activity: Activity) {
    val workout = activity.workout ?: return
    Disclosure(stringResource(R.string.values_open)) {
        var summary by rememberSaveable(workout.id) { mutableStateOf(false) }
        ValueChoices(summary, false to R.string.q_sets, true to R.string.unified_summary) { summary = it }
        if (summary) {
            Muted(stringResource(R.string.values_workout_rule))
            MetricHelp(GlossaryMetric.SUBJECTIVE_LOAD)
            ValuesTable(remember(activity) { workoutTotals(activity) }, stringResource(R.string.unified_summary)) { name, value ->
                if (name == "manual") yesNo(value) else value
            }
        } else {
            val vm: StrengthViewModel = viewModel()
            val data by vm.data.collectAsStateWithLifecycle()
            val d = data
            if (d == null) Muted(stringResource(R.string.ux_loading))
            else SetTable(listOf(workout), remember(d.exercises) { vm.catalogue(d) })
        }
    }
}

@Composable
internal fun ExerciseValues(exercise: Exercise, workouts: List<Workout>, catalogue: Catalogue, days: List<ExerciseDay>, metric: ProgressMetric, setsOnly: Boolean = false) {
    Disclosure(stringResource(R.string.values_open)) {
        var progress by rememberSaveable(exercise.ref) { mutableStateOf(days.isNotEmpty()) }
        if (!setsOnly) ValueChoices(progress, true to R.string.strength_progress, false to R.string.q_sets) { progress = it }
        if (progress && !setsOnly) {
            Muted(stringResource(R.string.values_progress_rule))
            MetricHelp(when (metric) {
                ProgressMetric.TOP_LOAD -> GlossaryMetric.BEST_LOAD
                ProgressMetric.TOTAL_REPS -> GlossaryMetric.REPS
                ProgressMetric.WORKING_SETS -> GlossaryMetric.WORK_SETS
                ProgressMetric.MAX_DURATION, ProgressMetric.UNLOADED_DURATION -> GlossaryMetric.BEST_DURATION
                ProgressMetric.MAX_DISTANCE -> GlossaryMetric.BEST_DISTANCE
            })
            ValuesTable(remember(exercise, days, metric) { exerciseValues(exercise, days, metric) }, metricLabel(metric))
        } else SetTable(workouts, catalogue, exercise.ref)
    }
}

@Composable
private fun SetTable(workouts: List<Workout>, catalogue: Catalogue, exercise: String? = null) {
    var mode by rememberSaveable(exercise) { mutableStateOf(SetView.CURRENT) }
    val lang = catalogueLanguage()
    ValueChoices(
        mode, SetView.CURRENT to R.string.values_current,
        SetView.WORKING to R.string.strength_metric_working_sets, SetView.ORIGINAL to R.string.values_original,
    ) { mode = it }
    Muted(stringResource(if (mode == SetView.ORIGINAL) R.string.values_original_rule else R.string.values_sets_rule))
    MetricHelp(when (mode) {
        SetView.CURRENT -> GlossaryMetric.STRENGTH_LOAD
        SetView.WORKING -> GlossaryMetric.WORK_SETS
        SetView.ORIGINAL -> GlossaryMetric.RIR
    })
    val table = remember(workouts, catalogue, lang, mode, exercise) { setValues(workouts, catalogue, lang, mode, exercise) }
    if (table.rows.isEmpty()) Muted(stringResource(R.string.values_no_sets))
    else ValuesTable(table, stringResource(R.string.q_sets)) { name, value ->
        when (name) {
            "withdrawn", "corrected", "added_later" -> yesNo(value)
            "unit" -> if (value == LEVEL_UNIT) getString(R.string.strength_unit_level) else value
            "convention" -> getString(when (value) {
                "added_or_assistance" -> R.string.values_added_weight
                LoadConvention.PER_SIDE.id -> R.string.strength_convention_per_side
                else -> R.string.strength_convention_total
            })
            "flags" -> value.split(',').joinToString { flag ->
                getString(when (flag) {
                    "warmup" -> R.string.strength_flag_warmup
                    "drop" -> R.string.strength_flag_drop
                    else -> R.string.strength_flag_failure
                })
            }
            else -> value
        }
    }
}
