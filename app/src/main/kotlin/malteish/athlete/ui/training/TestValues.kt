package malteish.athlete.ui.training

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import malteish.athlete.R
import malteish.athlete.plan.TableCsv
import malteish.athlete.recording.Sport
import malteish.athlete.training.Benchmark
import malteish.athlete.training.Benchmarks
import malteish.athlete.training.FieldTestParams
import malteish.athlete.training.FieldTests
import malteish.athlete.training.StoredTest
import malteish.athlete.training.TalkAnswer
import malteish.athlete.training.TestKind
import malteish.athlete.ui.DetailValues
import malteish.athlete.ui.Disclosure
import malteish.athlete.ui.Format
import malteish.athlete.ui.GlossaryMetric
import malteish.athlete.ui.MetricHelp
import malteish.athlete.ui.Muted
import malteish.athlete.ui.ValueChoices
import malteish.athlete.ui.ValueColumn
import malteish.athlete.ui.ValuesTable
import malteish.athlete.ui.yesNo

internal fun benchmarkValues(benchmark: Benchmark, version: Int, records: Boolean): DetailValues {
    val history = Benchmarks.history(benchmark, version)
    return DetailValues(
        "benchmark",
        listOf(
            ValueColumn("date", R.string.compare_col_date), ValueColumn("value", R.string.tests_result, benchmark.unit),
            ValueColumn("best_so_far", R.string.benchmark_best_so_far), ValueColumn("note", R.string.benchmark_note),
            ValueColumn("name", R.string.benchmark_title), ValueColumn("version", R.string.compare_col_protocol),
            ValueColumn("result_id", R.string.values_attempt_id),
        ),
        history.asReversed().filter { !records || it.bestSoFar }.map { (r, best) ->
            listOf(
                r.date.toString(), r.value.toBigDecimal().stripTrailingZeros().toPlainString(), best.toString(), r.note,
                benchmark.name, version.toString(), r.id,
            )
        },
        filter = "protocol v$version, ${benchmark.direction.id} is better, first attempt and strict improvements are records, " +
            if (records) "records only" else "all attempts",
        timeBase = R.string.values_test_date,
    )
}

@Composable
internal fun BenchmarkValues(benchmark: Benchmark, version: Int) {
    Disclosure(stringResource(R.string.values_open)) {
        var records by rememberSaveable(benchmark.id, version) { mutableStateOf(false) }
        ValueChoices(records, false to R.string.values_all_attempts, true to R.string.values_records) { records = it }
        Muted(stringResource(R.string.values_records_rule))
        MetricHelp(GlossaryMetric.BENCHMARK)
        val values = remember(benchmark, version, records) { benchmarkValues(benchmark, version, records) }
        if (values.rows.isEmpty()) Muted(stringResource(R.string.benchmark_no_results))
        else ValuesTable(values, stringResource(R.string.benchmark_history, version)) { name, value ->
            if (name == "best_so_far") yesNo(value) else value
        }
    }
}

private fun fields(kind: TestKind, details: Boolean): List<ValueColumn> {
    val time = ValueColumn("time", R.string.q_duration, "s")
    val distance = ValueColumn("distance", R.string.q_distance, "m")
    val sport = ValueColumn("sport", R.string.quota_sport)
    val stage = ValueColumn("stage", R.string.values_stage)
    val hr = ValueColumn("hr", R.string.detail_hr_curve, "bpm")
    return when (kind) {
        TestKind.HR_PEAK -> listOf(ValueColumn("peak", R.string.test_peak, "bpm"), ValueColumn("at", R.string.metric_elapsed, "ms"), sport)
        TestKind.TIME_TRIAL_30 -> listOf(
            ValueColumn("mean_hr", R.string.metric_avg_hr, "bpm"), ValueColumn("coverage", R.string.values_coverage, "%"),
            ValueColumn("offset", R.string.values_offset, "min"), sport,
        )
        TestKind.TALK -> if (details) listOf(stage, hr, ValueColumn("answer", R.string.values_speech), sport)
            else listOf(stage, ValueColumn("last_comfortable", R.string.talk_comfortable, "bpm"), ValueColumn("first_unsure", R.string.talk_unsure, "bpm"), sport)
        TestKind.ROCKPORT -> listOf(
            time, ValueColumn("estimated_relative_vo2max", R.string.values_estimate, "mL/kg/min"),
            ValueColumn("estimated_absolute_vo2max", R.string.values_estimate, "L/min"),
            ValueColumn("end_hr", R.string.values_end_hr, "bpm"), ValueColumn("age", R.string.values_age, "years"),
            ValueColumn("weight", R.string.values_weight, "kg"), ValueColumn("sex_coefficient", R.string.values_coefficient),
        )
        TestKind.COOPER -> listOf(distance)
        TestKind.RUN_2400 -> listOf(time)
        TestKind.CRITICAL_SPEED -> if (details) listOf(
            ValueColumn("trial", R.string.values_attempt), distance, time, ValueColumn("residual", R.string.values_residual, "m"),
        ) else listOf(
            ValueColumn("cs", R.string.test_cs, "m/s"), ValueColumn("d_prime", R.string.values_d_prime, "m"),
            ValueColumn("r_squared", R.string.values_r_squared), ValueColumn("cs_standard_error", R.string.values_error, "m/s"),
        )
    }
}

private fun StoredTest.results(details: Boolean): List<List<String?>> {
    val i = inputs
    fun number(value: Double?) = TableCsv.number(value, 8)
    fun input(key: String) = number(i[key]?.toDoubleOrNull())
    val sport = i["sport"]?.lowercase()
    val current = methodVersion == kind.version
    return when (kind) {
        TestKind.HR_PEAK -> listOf(listOf(input("peak_bpm"), input("at_ms"), sport))
        TestKind.TIME_TRIAL_30 -> listOf(listOf(input("mean_hr"), input("coverage"), input("offset_min"), sport))
        TestKind.TALK -> {
            val stages = decodeStages(i["stages"])
            val result = if (current) FieldTests.talk(stages) else null
            if (details) stages.mapIndexed { n, stage ->
                listOf((n + 1).toString(), stage.bpm.toString(), stage.answer.name.lowercase(), sport)
            } else listOf(listOf(
                result?.stage?.toString(), result?.lastComfortableBpm?.toString(), result?.firstUnsureBpm?.toString(), sport,
            ))
        }
        TestKind.ROCKPORT -> {
            val result = if (current) rockportInput(i)?.let(FieldTests::rockport) else null
            listOf(listOf(
                input("time_s"), number(result?.relativeMlKgMin), number(result?.absoluteLMin),
                input("end_hr"), input("age"), input("weight_kg"), i["sex"]?.lowercase(),
            ))
        }
        TestKind.COOPER -> listOf(listOf(input("distance_m")))
        TestKind.RUN_2400 -> listOf(listOf(input("time_s")))
        TestKind.CRITICAL_SPEED -> {
            val trials = decodeTrials(i["trials"])
            val result = if (current) FieldTests.criticalSpeed(trials).first else null
            if (details) trials.mapIndexed { n, t ->
                listOf((n + 1).toString(), number(t.distanceM), number(t.timeS), number(result?.residualsM?.get(n)))
            } else listOf(listOf(number(result?.csMps), number(result?.dPrimeM), number(result?.rSquared), number(result?.csStandardErrorMps)))
        }
    }
}

internal fun testValues(kind: TestKind, tests: List<StoredTest>, details: Boolean): DetailValues {
    val parts = details && (kind == TestKind.TALK || kind == TestKind.CRITICAL_SPEED)
    val columns = fields(kind, parts)
    val recorded = kind == TestKind.HR_PEAK || kind == TestKind.TIME_TRIAL_30
    val rows = tests.filter { it.kind == kind }.sortedByDescending { it.date }.flatMap { t ->
        t.results(parts).ifEmpty { listOf(List(columns.size) { null }) }.map { values ->
            buildList {
                add(t.date.toString())
                addAll(values)
                add(t.note)
                add(t.methodVersion.toString())
                if (recorded) add(t.sessionId)
                add(t.id)
            }
        }
    }
    val rule = when (kind) {
        TestKind.HR_PEAK -> "highest 5 s mean from 3 or more samples, at = time since recording start"
        TestKind.TIME_TRIAL_30 -> "offset from first active interval, last 20 of 30 min, HR coverage >= 90%"
        TestKind.TALK -> "last comfortable stage before first unsure or uncomfortable stage"
        TestKind.ROCKPORT -> "1 mile, Kline 1987, estimate only with full inputs and age in ${FieldTestParams.ROCKPORT_AGE_RANGE}"
        TestKind.COOPER -> "distance in 12 min"
        TestKind.RUN_2400 -> "time for 2400 m"
        TestKind.CRITICAL_SPEED -> "least squares d = CS * t + D', residual = measured minus fitted distance"
    }
    return DetailValues(
        "test-" + kind.name.lowercase() + if (parts) "-inputs" else "",
        buildList {
            add(ValueColumn("date", R.string.tests_date))
            addAll(columns)
            add(ValueColumn("note", R.string.days_note))
            add(ValueColumn("method_version", R.string.status_version))
            if (recorded) add(ValueColumn("session_id", R.string.tests_pick_session))
            add(ValueColumn("test_id", R.string.values_test_id))
        },
        rows, filter = (if (parts) "one row per stage or trial" else "one row per saved test") + ", $rule, derived values only for v${kind.version}",
        timeBase = R.string.values_test_date,
    )
}

@Composable
internal fun TestValues(kind: TestKind, tests: List<StoredTest>) {
    Disclosure(stringResource(R.string.values_open)) {
        var details by rememberSaveable(kind) { mutableStateOf(false) }
        if (kind == TestKind.TALK || kind == TestKind.CRITICAL_SPEED) {
            ValueChoices(details, false to R.string.tests_result, true to R.string.values_inputs) { details = it }
        }
        MetricHelp(GlossaryMetric.forTest(kind))
        if (kind == TestKind.ROCKPORT) Muted(stringResource(R.string.values_rockport_rule))
        val values = remember(kind, tests, details) { testValues(kind, tests, details) }
        if (values.rows.isEmpty()) Muted(stringResource(R.string.values_no_tests))
        else ValuesTable(values, testName(kind)) { name, value ->
            when (name) {
                "sport" -> Sport.entries.find { it.name.equals(value, ignoreCase = true) }?.let { getString(Format.sportLabel(it)) } ?: value
                "answer" -> getString(when (TalkAnswer.valueOf(value.uppercase())) {
                    TalkAnswer.COMFORTABLE -> R.string.talk_comfortable
                    TalkAnswer.UNSURE -> R.string.talk_unsure
                    TalkAnswer.NOT_COMFORTABLE -> R.string.talk_not_comfortable
                })
                "sex_coefficient" -> when (value) {
                    "male" -> getString(R.string.test_sex_male)
                    "female" -> getString(R.string.test_sex_female)
                    else -> value
                }
                else -> value
            }
        }
    }
}
