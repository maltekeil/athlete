package malteish.athlete.ui

import java.text.Normalizer
import malteish.athlete.R.string
import malteish.athlete.ui.GlossaryMetric.*

/**
 * Only literal, unambiguous captions from MetricRow. Dates, user text, formatted ranges and
 * other context-dependent labels must pass a metric explicitly. Never guess from a value or unit.
 */
internal val metricCaptions = mapOf(
    string.metric_active to ACTIVE,
    string.metric_elapsed to DURATION,
    string.strength_duration to DURATION,
    string.unified_sections to EXERCISE_TIME,
    string.kind_strength to EXERCISE_TIME,
    string.training_endurance to ACTIVE,
    string.unified_switching to BREAKS,
    string.unified_rest to BREAKS,
    string.unified_total_activities to TRAININGS,
    string.movement_walk to INTERVAL,
    string.movement_run to INTERVAL,
    string.movement_hike to INTERVAL,
    string.movement_bike to INTERVAL,
    string.movement_row to INTERVAL,
    string.movement_rest to INTERVAL,
    string.movement_other to INTERVAL,
    string.metric_distance to DISTANCE,
    string.edit_distance to DISTANCE,
    string.edit_distance_recorded to GPS,
    string.metric_avg_pace to PACE,
    string.track_fixes to FIXES,
    string.track_accepted to FIXES,
    string.track_paused to FIXES,
    string.track_rejected_accuracy to ACCURACY,
    string.track_rejected_speed to JUMP_FILTER,
    string.track_segments to SEGMENTS,
    string.machine_distance to MACHINE_DISTANCE,
    string.machine_top_speed to SPEED,
    string.machine_peak_w to POWER,
    string.machine_energy to MACHINE_ENERGY,
    string.machine_samples to MACHINE_SAMPLES,
    string.unified_watts to POWER,
    string.unified_speed to SPEED,
    string.metric_avg_hr to MEAN_HR,
    string.metric_max_hr to MAX_HR,
    string.metric_min_hr to MIN_HR,
    string.metric_hr_valid to HR_COVERAGE,
    string.metric_hr_gaps to HR_GAPS,
    string.raw_hr_values to HR,
    string.raw_rr_values to RR,
    string.raw_files_total to RAW_SIZE,
    string.metric_rmssd to RMSSD,
    string.metric_ln_rmssd to LN_RMSSD,
    string.metric_sdnn to SDNN,
    string.metric_rr_corrections to ARTIFACTS,
    string.metric_hrv_valid to RR_TIME,
    string.metric_hrv_longest to RR_LONGEST,
    string.morning_resting_hr to RESTING_HR,
    string.morning_hr_trend_how to HR_TREND,
    string.morning_baseline_how to BASELINE,
    string.zone_without_hr to HR_COVERAGE,
    string.edit_rpe to RPE,
    string.load_subjective to SUBJECTIVE_LOAD,
    string.load_trimp to TRIMP,
    string.load_difference to LOAD_DIFFERENCE,
    string.efficiency_quotient to EFFICIENCY,
    string.efficiency_halves to EFFICIENCY,
    string.efficiency_drift to DRIFT,
    string.strength_best_load to BEST_LOAD,
    string.strength_best_reps to BEST_REPS,
    string.strength_best_duration to BEST_DURATION,
    string.strength_best_distance to BEST_DISTANCE,
    string.strength_weight_unit to STRENGTH_LOAD,
    string.hc_rolling to ROLLING,
    string.hc_median to TRIALS,
    string.hc_single to TRIALS,
)

internal fun metricForCaption(label: String, resolve: (Int) -> String): GlossaryMetric? = when (label) {
    "ECG" -> ECG
    "ACC" -> ACCELERATION
    else -> metricCaptions.entries.firstOrNull { resolve(it.key) == label }?.value
}

private val accents = Regex("\\p{M}+")
private val separators = Regex("[^\\p{L}\\p{Nd}]+")

private val abbreviations = mapOf(
    HR to listOf("HF", "HR", "Puls", "bpm"),
    RR to listOf("RR", "R-R", "NN"),
    RMSSD to listOf("HRV"),
    TANAKA to listOf("HFmax", "HRmax"),
    DFA to listOf("DFA", "DFA α1", "DFA a1"),
    DFA_THRESHOLD to listOf("HRVT1", "HRVT2"),
    ROCKPORT to listOf("VO₂max"),
    TRIMP to listOf("TRIMP"),
    RECOVERY to listOf("HRR60"),
    SUBJECTIVE_LOAD to listOf("sRPE"),
    BASELINE to listOf("MAD"),
    ASCENT to listOf("Höhenmeter", "Höhengewinn"),
    PROTEINS to listOf("Protein", "Eiweiss"),
)

private fun normalize(text: String): String = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFKD)
    .replace(accents, "").replace("ß", "ss").replace("α", "alpha")
    .replace(separators, " ").trim()

/** Search both languages. Prefer an actual metric name to incidental matches in a formula. */
internal class GlossaryIndex(primary: (Int) -> String, secondary: (Int) -> String) {
    private class Item(
        val metric: GlossaryMetric, val title: String, val names: List<String>, val text: String,
    )

    private val items = GlossaryMetric.entries.map { metric ->
        val captions = metricCaptions.filterValues { it == metric }.keys
        val names = listOf(primary, secondary).flatMap { language ->
            (listOf(metric.title) + captions).map { normalize(language(it)) }
        } + abbreviations[metric].orEmpty().map(::normalize)
        val text = listOf(primary, secondary).joinToString(" ") { language ->
            listOf(metric.topic.title, metric.method, metric.limits).joinToString(" ") { language(it) }
        }
        Item(metric, names.first(), names, names.joinToString(" ") + " " + normalize(text))
    }.sortedBy { it.title }

    fun search(query: String, topic: GlossaryTopic? = null): List<GlossaryMetric> {
        val phrase = normalize(query)
        val words = phrase.split(' ').map { word ->
            word to word.replace("ae", "a").replace("oe", "o").replace("ue", "u")
        }
        fun matches(text: String) = words.all { (word, alternative) -> word in text || alternative in text }
        return items.asSequence()
            .filter { topic == null || it.metric.topic == topic }
            .filter { matches(it.text) }
            .sortedBy { item ->
                when {
                    phrase.isEmpty() || phrase in item.names -> 0
                    item.names.any { it.startsWith(phrase) } -> 1
                    item.names.any(::matches) -> 2
                    else -> 3
                }
            }
            .map { it.metric }
            .toList()
    }
}
