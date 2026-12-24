package malteish.athlete.ui

import androidx.annotation.StringRes
import malteish.athlete.R.string
import malteish.athlete.health.Area
import malteish.athlete.hrv.BaselineParams
import malteish.athlete.hrv.Dfa
import malteish.athlete.hrv.HrvParams
import malteish.athlete.hrv.MorningParams
import malteish.athlete.hrv.RrCorrectionParams
import malteish.athlete.recording.TrackFilterParams
import malteish.athlete.training.EfficiencyParams
import malteish.athlete.training.LoadParams
import malteish.athlete.training.RecoveryParams
import malteish.athlete.training.SimilarHrParams
import malteish.athlete.training.TestKind
import malteish.athlete.training.ZoneParams

/** Bump when changing the content of either translation. Method revisions are separate. */
internal const val GLOSSARY_VERSION = 1

enum class GlossaryTopic(@param:StringRes val title: Int) {
    TIME(string.glossary_topic_time),
    ROUTE(string.glossary_topic_route),
    DEVICES(string.glossary_topic_devices),
    STRENGTH(string.glossary_topic_strength),
    HEART(string.glossary_topic_heart),
    HRV(string.glossary_topic_hrv),
    LOAD(string.glossary_topic_load),
    TESTS(string.glossary_topic_tests),
    PLAN(string.glossary_topic_plan),
    BODY(string.glossary_topic_body),
    FOOD(string.glossary_topic_food),
}

/** The same sheet is used by the index, labelled metrics and standalone help buttons. */
enum class GlossaryMetric(
    val topic: GlossaryTopic,
    @param:StringRes val title: Int,
    @param:StringRes val method: Int,
    @param:StringRes val limits: Int,
    val methodVersion: Int? = null,
    @param:StringRes val uncertainty: Int? = string.glossary_unknown,
    val nutrient: String? = null,
) {
    DURATION(GlossaryTopic.TIME, string.gl_duration, string.gl_duration_method, string.gl_duration_limits, uncertainty = string.glossary_personal),
    ACTIVE(GlossaryTopic.TIME, string.gl_active, string.gl_active_method, string.gl_active_limits, uncertainty = string.glossary_personal),
    EXERCISE_TIME(GlossaryTopic.TIME, string.gl_exercise_time, string.gl_exercise_time_method, string.gl_exercise_time_limits, uncertainty = string.glossary_personal),
    BREAKS(GlossaryTopic.TIME, string.gl_breaks, string.gl_breaks_method, string.gl_breaks_limits, uncertainty = string.glossary_personal),
    INTERVAL(GlossaryTopic.TIME, string.gl_interval, string.gl_interval_method, string.gl_interval_limits, uncertainty = string.glossary_personal),
    LAP(GlossaryTopic.TIME, string.gl_lap, string.gl_lap_method, string.gl_lap_limits, 1),
    VOLUME(GlossaryTopic.TIME, string.gl_volume, string.gl_volume_method, string.gl_volume_limits, uncertainty = string.glossary_personal),
    TRAININGS(GlossaryTopic.TIME, string.gl_trainings, string.gl_trainings_method, string.gl_trainings_limits, uncertainty = string.glossary_personal),

    DISTANCE(GlossaryTopic.ROUTE, string.gl_distance, string.gl_distance_method, string.gl_distance_limits),
    GPS(GlossaryTopic.ROUTE, string.gl_gps, string.gl_gps_method, string.gl_gps_limits, TrackFilterParams.CURRENT_VERSION),
    FIXES(GlossaryTopic.ROUTE, string.gl_fixes, string.gl_fixes_method, string.gl_fixes_limits, TrackFilterParams.CURRENT_VERSION, uncertainty = string.glossary_personal),
    ACCURACY(GlossaryTopic.ROUTE, string.gl_accuracy, string.gl_accuracy_method, string.gl_accuracy_limits, TrackFilterParams.CURRENT_VERSION),
    JUMP_FILTER(GlossaryTopic.ROUTE, string.gl_jump_filter, string.gl_jump_filter_method, string.gl_jump_filter_limits, TrackFilterParams.CURRENT_VERSION, uncertainty = string.glossary_personal),
    SEGMENTS(GlossaryTopic.ROUTE, string.gl_segments, string.gl_segments_method, string.gl_segments_limits, TrackFilterParams.CURRENT_VERSION, uncertainty = string.glossary_personal),
    PACE(GlossaryTopic.ROUTE, string.gl_pace, string.gl_pace_method, string.gl_pace_limits, 1),
    SPEED(GlossaryTopic.ROUTE, string.gl_speed, string.gl_speed_method, string.gl_speed_limits),
    PRESSURE(GlossaryTopic.ROUTE, string.gl_pressure, string.gl_pressure_method, string.gl_pressure_limits, 1),
    ELEVATION(GlossaryTopic.ROUTE, string.gl_elevation, string.gl_elevation_method, string.gl_elevation_limits, 1),
    ASCENT(GlossaryTopic.ROUTE, string.gl_ascent, string.gl_ascent_method, string.gl_ascent_limits, 1),

    MACHINE_DISTANCE(GlossaryTopic.DEVICES, string.gl_machine_distance, string.gl_machine_distance_method, string.gl_machine_distance_limits),
    POWER(GlossaryTopic.DEVICES, string.gl_power, string.gl_power_method, string.gl_power_limits),
    CADENCE(GlossaryTopic.DEVICES, string.gl_cadence, string.gl_cadence_method, string.gl_cadence_limits),
    GRADE(GlossaryTopic.DEVICES, string.gl_grade, string.gl_grade_method, string.gl_grade_limits),
    MACHINE_ENERGY(GlossaryTopic.DEVICES, string.gl_machine_energy, string.gl_machine_energy_method, string.gl_machine_energy_limits),
    MACHINE_SAMPLES(GlossaryTopic.DEVICES, string.gl_machine_samples, string.gl_machine_samples_method, string.gl_machine_samples_limits, uncertainty = string.glossary_personal),
    ECG(GlossaryTopic.DEVICES, string.gl_ecg, string.gl_ecg_method, string.gl_ecg_limits),
    ACCELERATION(GlossaryTopic.DEVICES, string.gl_acceleration, string.gl_acceleration_method, string.gl_acceleration_limits),
    RAW_SIZE(GlossaryTopic.DEVICES, string.gl_raw_size, string.gl_raw_size_method, string.gl_raw_size_limits, uncertainty = string.glossary_personal),

    STRENGTH_LOAD(GlossaryTopic.STRENGTH, string.gl_strength_load, string.gl_strength_load_method, string.gl_strength_load_limits, uncertainty = string.glossary_personal),
    REPS(GlossaryTopic.STRENGTH, string.gl_reps, string.gl_reps_method, string.gl_reps_limits, uncertainty = string.glossary_personal),
    WORK_SETS(GlossaryTopic.STRENGTH, string.gl_work_sets, string.gl_work_sets_method, string.gl_work_sets_limits, uncertainty = string.glossary_personal),
    RIR(GlossaryTopic.STRENGTH, string.gl_rir, string.gl_rir_method, string.gl_rir_limits),
    BEST_LOAD(GlossaryTopic.STRENGTH, string.gl_best_load, string.gl_best_load_method, string.gl_best_load_limits, uncertainty = string.glossary_personal),
    BEST_REPS(GlossaryTopic.STRENGTH, string.gl_best_reps, string.gl_best_reps_method, string.gl_best_reps_limits, uncertainty = string.glossary_personal),
    BEST_DURATION(GlossaryTopic.STRENGTH, string.gl_best_duration, string.gl_best_duration_method, string.gl_best_duration_limits, uncertainty = string.glossary_personal),
    BEST_DISTANCE(GlossaryTopic.STRENGTH, string.gl_best_distance, string.gl_best_distance_method, string.gl_best_distance_limits, uncertainty = string.glossary_personal),
    SET_CLOCK(GlossaryTopic.STRENGTH, string.gl_set_clock, string.gl_set_clock_method, string.gl_set_clock_limits, uncertainty = string.glossary_personal),

    HR(GlossaryTopic.HEART, string.gl_hr, string.gl_hr_method, string.gl_hr_limits),
    MEAN_HR(GlossaryTopic.HEART, string.gl_mean_hr, string.gl_mean_hr_method, string.gl_mean_hr_limits),
    MAX_HR(GlossaryTopic.HEART, string.gl_max_hr, string.gl_max_hr_method, string.gl_max_hr_limits),
    MIN_HR(GlossaryTopic.HEART, string.gl_min_hr, string.gl_min_hr_method, string.gl_min_hr_limits),
    HR_COVERAGE(GlossaryTopic.HEART, string.gl_hr_coverage, string.gl_hr_coverage_method, string.gl_hr_coverage_limits, uncertainty = string.glossary_personal),
    HR_GAPS(GlossaryTopic.HEART, string.gl_hr_gaps, string.gl_hr_gaps_method, string.gl_hr_gaps_limits, uncertainty = string.glossary_personal),
    ZONES(GlossaryTopic.HEART, string.gl_zones, string.gl_zones_method, string.gl_zones_limits, ZoneParams.VERSION),
    ZONE_TIME(GlossaryTopic.HEART, string.gl_zone_time, string.gl_zone_time_method, string.gl_zone_time_limits, ZoneParams.VERSION, uncertainty = string.glossary_personal),
    RESERVE(GlossaryTopic.HEART, string.gl_reserve, string.gl_reserve_method, string.gl_reserve_limits, ZoneParams.VERSION),
    PERCENT_MAX(GlossaryTopic.HEART, string.gl_percent_max, string.gl_percent_max_method, string.gl_percent_max_limits, ZoneParams.VERSION),
    TANAKA(GlossaryTopic.HEART, string.gl_tanaka, string.gl_tanaka_method, string.gl_tanaka_limits, ZoneParams.VERSION, uncertainty = null),
    FRIEL(GlossaryTopic.HEART, string.gl_friel, string.gl_friel_method, string.gl_friel_limits, ZoneParams.VERSION),
    RECOVERY(GlossaryTopic.HEART, string.gl_recovery, string.gl_recovery_method, string.gl_recovery_limits, RecoveryParams.VERSION),

    RR(GlossaryTopic.HRV, string.gl_rr, string.gl_rr_method, string.gl_rr_limits),
    ARTIFACTS(GlossaryTopic.HRV, string.gl_artifacts, string.gl_artifacts_method, string.gl_artifacts_limits, RrCorrectionParams.VERSION),
    RR_TIME(GlossaryTopic.HRV, string.gl_rr_time, string.gl_rr_time_method, string.gl_rr_time_limits, RrCorrectionParams.VERSION, uncertainty = string.glossary_personal),
    RR_LONGEST(GlossaryTopic.HRV, string.gl_rr_longest, string.gl_rr_longest_method, string.gl_rr_longest_limits, RrCorrectionParams.VERSION, uncertainty = string.glossary_personal),
    RMSSD(GlossaryTopic.HRV, string.gl_rmssd, string.gl_rmssd_method, string.gl_rmssd_limits, HrvParams.VERSION),
    LN_RMSSD(GlossaryTopic.HRV, string.gl_ln_rmssd, string.gl_ln_rmssd_method, string.gl_ln_rmssd_limits, HrvParams.VERSION),
    SDNN(GlossaryTopic.HRV, string.gl_sdnn, string.gl_sdnn_method, string.gl_sdnn_limits, HrvParams.VERSION),
    RESTING_HR(GlossaryTopic.HRV, string.gl_resting_hr, string.gl_resting_hr_method, string.gl_resting_hr_limits, MorningParams.VERSION),
    BASELINE(GlossaryTopic.HRV, string.gl_baseline, string.gl_baseline_method, string.gl_baseline_limits, BaselineParams.VERSION),
    HR_TREND(GlossaryTopic.HRV, string.gl_hr_trend, string.gl_hr_trend_method, string.gl_hr_trend_limits, BaselineParams.VERSION),

    RPE(GlossaryTopic.LOAD, string.gl_rpe, string.gl_rpe_method, string.gl_rpe_limits),
    SUBJECTIVE_LOAD(GlossaryTopic.LOAD, string.gl_subjective_load, string.gl_subjective_load_method, string.gl_subjective_load_limits, LoadParams.VERSION),
    TRIMP(GlossaryTopic.LOAD, string.gl_trimp, string.gl_trimp_method, string.gl_trimp_limits, LoadParams.VERSION),
    LOAD_MEAN(GlossaryTopic.LOAD, string.gl_load_mean, string.gl_load_mean_method, string.gl_load_mean_limits, LoadParams.VERSION, uncertainty = string.glossary_personal),
    LOAD_DIFFERENCE(GlossaryTopic.LOAD, string.gl_load_difference, string.gl_load_difference_method, string.gl_load_difference_limits, LoadParams.VERSION, uncertainty = string.glossary_personal),
    EFFICIENCY(GlossaryTopic.LOAD, string.gl_efficiency, string.gl_efficiency_method, string.gl_efficiency_limits, EfficiencyParams.VERSION),
    DRIFT(GlossaryTopic.LOAD, string.gl_drift, string.gl_drift_method, string.gl_drift_limits, EfficiencyParams.VERSION),
    SIMILAR_HR(GlossaryTopic.LOAD, string.gl_similar_hr, string.gl_similar_hr_method, string.gl_similar_hr_limits, SimilarHrParams.VERSION),

    PEAK(GlossaryTopic.TESTS, string.gl_peak, string.gl_peak_method, string.gl_peak_limits, TestKind.HR_PEAK.version),
    TIME_TRIAL(GlossaryTopic.TESTS, string.gl_time_trial, string.gl_time_trial_method, string.gl_time_trial_limits, TestKind.TIME_TRIAL_30.version),
    TALK(GlossaryTopic.TESTS, string.gl_talk, string.gl_talk_method, string.gl_talk_limits, TestKind.TALK.version),
    ROCKPORT(GlossaryTopic.TESTS, string.gl_rockport, string.gl_rockport_method, string.gl_rockport_limits, TestKind.ROCKPORT.version, uncertainty = null),
    COOPER(GlossaryTopic.TESTS, string.gl_cooper, string.gl_cooper_method, string.gl_cooper_limits, TestKind.COOPER.version),
    RUN_2400(GlossaryTopic.TESTS, string.gl_run_2400, string.gl_run_2400_method, string.gl_run_2400_limits, TestKind.RUN_2400.version),
    CRITICAL_SPEED(GlossaryTopic.TESTS, string.gl_critical_speed, string.gl_critical_speed_method, string.gl_critical_speed_limits, TestKind.CRITICAL_SPEED.version, uncertainty = null),
    DFA(GlossaryTopic.TESTS, string.gl_dfa, string.gl_dfa_method, string.gl_dfa_limits, Dfa.VERSION),
    DFA_THRESHOLD(GlossaryTopic.TESTS, string.gl_dfa_threshold, string.gl_dfa_threshold_method, string.gl_dfa_threshold_limits, Dfa.VERSION),
    BENCHMARK(GlossaryTopic.TESTS, string.gl_benchmark, string.gl_benchmark_method, string.gl_benchmark_limits, uncertainty = string.glossary_personal),

    TARGET(GlossaryTopic.PLAN, string.gl_target, string.gl_target_method, string.gl_target_limits, uncertainty = string.glossary_personal),
    LIMIT(GlossaryTopic.PLAN, string.gl_limit, string.gl_limit_method, string.gl_limit_limits, 1, uncertainty = string.glossary_personal),
    RUN_COMPARISON(GlossaryTopic.PLAN, string.gl_run_comparison, string.gl_run_comparison_method, string.gl_run_comparison_limits, 1),
    JUMPS(GlossaryTopic.PLAN, string.gl_jumps, string.gl_jumps_method, string.gl_jumps_limits, uncertainty = string.glossary_personal),
    DESCENT(GlossaryTopic.PLAN, string.gl_descent, string.gl_descent_method, string.gl_descent_limits, 1),
    SURFACE(GlossaryTopic.PLAN, string.gl_surface, string.gl_surface_method, string.gl_surface_limits, uncertainty = string.glossary_personal),
    COMPARISON(GlossaryTopic.PLAN, string.gl_comparison, string.gl_comparison_method, string.gl_comparison_limits, uncertainty = string.glossary_personal),

    WEIGHT(GlossaryTopic.BODY, string.gl_weight, string.gl_weight_method, string.gl_weight_limits),
    BODY_FAT(GlossaryTopic.BODY, string.gl_body_fat, string.gl_body_fat_method, string.gl_body_fat_limits),
    WATER(GlossaryTopic.BODY, string.gl_water, string.gl_water_method, string.gl_water_limits),
    LEAN(GlossaryTopic.BODY, string.gl_lean, string.gl_lean_method, string.gl_lean_limits),
    BONE(GlossaryTopic.BODY, string.gl_bone, string.gl_bone_method, string.gl_bone_limits),
    BMR(GlossaryTopic.BODY, string.gl_bmr, string.gl_bmr_method, string.gl_bmr_limits),
    TRIALS(GlossaryTopic.BODY, string.gl_trials, string.gl_trials_method, string.gl_trials_limits),
    ROLLING(GlossaryTopic.BODY, string.gl_rolling, string.gl_rolling_method, string.gl_rolling_limits, uncertainty = string.glossary_personal),

    ENERGY(GlossaryTopic.FOOD, string.gl_energy, string.gl_energy_method, string.gl_energy_limits, nutrient = "kilojoules"),
    EXPENDITURE(GlossaryTopic.FOOD, string.gl_expenditure, string.gl_expenditure_method, string.gl_expenditure_limits, nutrient = "burned-kilojoules"),
    NUTRIENT(GlossaryTopic.FOOD, string.gl_nutrient, string.gl_nutrient_method, string.gl_nutrient_limits),

    // Per-nutrient entries retain the translated diary labels and share the calculation for their unit.
    FAT(GlossaryTopic.FOOD, string.hc_n_fat, string.gl_food_g_method, string.gl_food_fat_limit, nutrient = "fat"),
    SATURATED_FAT(GlossaryTopic.FOOD, string.hc_n_saturated_fat, string.gl_food_g_method, string.gl_food_fat_limit, nutrient = "saturated-fat"),
    CARBOHYDRATES(GlossaryTopic.FOOD, string.hc_n_carbohydrates, string.gl_food_g_method, string.gl_food_sugar_limit, nutrient = "carbohydrates"),
    SUGARS(GlossaryTopic.FOOD, string.hc_n_sugars, string.gl_food_g_method, string.gl_food_sugar_limit, nutrient = "sugars"),
    FIBER(GlossaryTopic.FOOD, string.hc_n_fiber, string.gl_food_g_method, string.gl_food_limit, nutrient = "fiber"),
    PROTEINS(GlossaryTopic.FOOD, string.hc_n_proteins, string.gl_food_g_method, string.gl_food_limit, nutrient = "proteins"),
    TRANS_FAT(GlossaryTopic.FOOD, string.hc_n_trans_fat, string.gl_food_g_method, string.gl_food_fat_limit, nutrient = "trans-fat"),
    MONOUNSATURATED_FAT(GlossaryTopic.FOOD, string.hc_n_monounsaturated_fat, string.gl_food_g_method, string.gl_food_fat_limit, nutrient = "monounsaturated-fat"),
    POLYUNSATURATED_FAT(GlossaryTopic.FOOD, string.hc_n_polyunsaturated_fat, string.gl_food_g_method, string.gl_food_fat_limit, nutrient = "polyunsaturated-fat"),
    SODIUM(GlossaryTopic.FOOD, string.hc_n_sodium, string.gl_food_mg_method, string.gl_food_salt_limit, nutrient = "sodium"),
    SALT(GlossaryTopic.FOOD, string.hc_n_salt, string.gl_food_g_method, string.gl_food_salt_limit, nutrient = "salt"),
    CHOLESTEROL(GlossaryTopic.FOOD, string.hc_n_cholesterol, string.gl_food_mg_method, string.gl_food_limit, nutrient = "cholesterol"),
    VITAMIN_B1(GlossaryTopic.FOOD, string.hc_n_vitamin_b1, string.gl_food_mg_method, string.gl_food_limit, nutrient = "vitamin-b1"),
    VITAMIN_B2(GlossaryTopic.FOOD, string.hc_n_vitamin_b2, string.gl_food_mg_method, string.gl_food_limit, nutrient = "vitamin-b2"),
    VITAMIN_PP(GlossaryTopic.FOOD, string.hc_n_vitamin_pp, string.gl_food_mg_method, string.gl_food_limit, nutrient = "vitamin-pp"),
    PANTOTHENIC_ACID(GlossaryTopic.FOOD, string.hc_n_pantothenic_acid, string.gl_food_mg_method, string.gl_food_limit, nutrient = "pantothenic-acid"),
    VITAMIN_B6(GlossaryTopic.FOOD, string.hc_n_vitamin_b6, string.gl_food_mg_method, string.gl_food_limit, nutrient = "vitamin-b6"),
    VITAMIN_C(GlossaryTopic.FOOD, string.hc_n_vitamin_c, string.gl_food_mg_method, string.gl_food_limit, nutrient = "vitamin-c"),
    VITAMIN_E(GlossaryTopic.FOOD, string.hc_n_vitamin_e, string.gl_food_mg_method, string.gl_food_limit, nutrient = "vitamin-e"),
    POTASSIUM(GlossaryTopic.FOOD, string.hc_n_potassium, string.gl_food_mg_method, string.gl_food_limit, nutrient = "potassium"),
    CHLORIDE(GlossaryTopic.FOOD, string.hc_n_chloride, string.gl_food_mg_method, string.gl_food_limit, nutrient = "chloride"),
    CALCIUM(GlossaryTopic.FOOD, string.hc_n_calcium, string.gl_food_mg_method, string.gl_food_limit, nutrient = "calcium"),
    PHOSPHORUS(GlossaryTopic.FOOD, string.hc_n_phosphorus, string.gl_food_mg_method, string.gl_food_limit, nutrient = "phosphorus"),
    IRON(GlossaryTopic.FOOD, string.hc_n_iron, string.gl_food_mg_method, string.gl_food_limit, nutrient = "iron"),
    MAGNESIUM(GlossaryTopic.FOOD, string.hc_n_magnesium, string.gl_food_mg_method, string.gl_food_limit, nutrient = "magnesium"),
    ZINC(GlossaryTopic.FOOD, string.hc_n_zinc, string.gl_food_mg_method, string.gl_food_limit, nutrient = "zinc"),
    COPPER(GlossaryTopic.FOOD, string.hc_n_copper, string.gl_food_mg_method, string.gl_food_limit, nutrient = "copper"),
    MANGANESE(GlossaryTopic.FOOD, string.hc_n_manganese, string.gl_food_mg_method, string.gl_food_limit, nutrient = "manganese"),
    CAFFEINE(GlossaryTopic.FOOD, string.hc_n_caffeine, string.gl_food_mg_method, string.gl_food_limit, nutrient = "caffeine"),
    VITAMIN_A(GlossaryTopic.FOOD, string.hc_n_vitamin_a, string.gl_food_ug_method, string.gl_food_limit, nutrient = "vitamin-a"),
    BIOTIN(GlossaryTopic.FOOD, string.hc_n_biotin, string.gl_food_ug_method, string.gl_food_limit, nutrient = "biotin"),
    VITAMIN_B9(GlossaryTopic.FOOD, string.hc_n_vitamin_b9, string.gl_food_ug_method, string.gl_food_limit, nutrient = "vitamin-b9"),
    VITAMIN_B12(GlossaryTopic.FOOD, string.hc_n_vitamin_b12, string.gl_food_ug_method, string.gl_food_limit, nutrient = "vitamin-b12"),
    VITAMIN_D(GlossaryTopic.FOOD, string.hc_n_vitamin_d, string.gl_food_ug_method, string.gl_food_limit, nutrient = "vitamin-d"),
    VITAMIN_K(GlossaryTopic.FOOD, string.hc_n_vitamin_k, string.gl_food_ug_method, string.gl_food_limit, nutrient = "vitamin-k"),
    SELENIUM(GlossaryTopic.FOOD, string.hc_n_selenium, string.gl_food_ug_method, string.gl_food_limit, nutrient = "selenium"),
    IODINE(GlossaryTopic.FOOD, string.hc_n_iodine, string.gl_food_ug_method, string.gl_food_limit, nutrient = "iodine"),
    ALCOHOL(GlossaryTopic.FOOD, string.hc_n_alcohol, string.gl_food_g_method, string.gl_food_limit, nutrient = "alcohol"),
    FLUORIDE(GlossaryTopic.FOOD, string.hc_n_fluoride, string.gl_food_mg_method, string.gl_food_limit, nutrient = "fluoride");

    companion object {
        private val nutrition = entries.filter { it.nutrient != null }.associateBy { it.nutrient }

        fun forArea(area: Area, field: String = area.metric): GlossaryMetric = when (area) {
            Area.WEIGHT -> WEIGHT
            Area.FAT -> BODY_FAT
            Area.WATER -> WATER
            Area.LEAN -> LEAN
            Area.BONE -> BONE
            Area.BMR -> BMR
            Area.CUSTOM -> TRIALS
            Area.NUTRITION -> nutrition[field] ?: NUTRIENT
        }

        fun forTest(test: TestKind): GlossaryMetric = when (test) {
            TestKind.HR_PEAK -> PEAK
            TestKind.TIME_TRIAL_30 -> TIME_TRIAL
            TestKind.TALK -> TALK
            TestKind.ROCKPORT -> ROCKPORT
            TestKind.COOPER -> COOPER
            TestKind.RUN_2400 -> RUN_2400
            TestKind.CRITICAL_SPEED -> CRITICAL_SPEED
        }
    }
}
