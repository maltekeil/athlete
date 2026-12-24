package malteish.athlete.ui.training

import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import malteish.athlete.plan.Activity
import malteish.athlete.plan.KIND_ENDURANCE
import malteish.athlete.plan.KIND_STRENGTH
import malteish.athlete.plan.TableCsv
import malteish.athlete.plan.TrainingTime
import malteish.athlete.recording.Sport
import malteish.athlete.training.Benchmark
import malteish.athlete.training.BenchmarkResult
import malteish.athlete.training.BenchmarkVersion
import malteish.athlete.training.BlockOutcome
import malteish.athlete.training.Direction
import malteish.athlete.training.HrBand
import malteish.athlete.training.LoadAverages
import malteish.athlete.training.LoadSettings
import malteish.athlete.training.MaxSource
import malteish.athlete.training.Protocol
import malteish.athlete.training.SimilarHrProblem
import malteish.athlete.training.SimilarHrResult
import malteish.athlete.training.StoredTest
import malteish.athlete.training.TestKind
import malteish.athlete.training.TrimpCoefficients
import malteish.athlete.training.TrimpProblem
import malteish.athlete.training.TrimpResult
import malteish.athlete.training.ZoneAnchor
import malteish.athlete.training.ZoneSet
import malteish.athlete.ui.DetailValues
import org.junit.Test

class TrainingValuesTest {
    private val date = LocalDate.ofEpochDay(0)
    private val run = Activity(
        "run", KIND_ENDURANCE, date, "UTC", 0L, true, false, Sport.RUNNING, outdoor = true,
        activeMs = 1_200_000, distanceM = 3_000.0, avgHr = 125.0, rpe = 2,
    )

    private fun DetailValues.asMaps() = table { "metadata" }.let { data ->
        data.rows.map { row -> data.columns.map { it.name }.zip(row).toMap() }
    }

    @Test
    fun recordsCompareOnlyOneProtocolAndKeepAllDecimalsAndSeparateAttempts() {
        val p = Protocol("a", null, null, "b")
        val b = Benchmark(
            "b", "sprint", "s", Direction.LOWER, emptyList(), 0, false,
            listOf(BenchmarkVersion(1, p, 0), BenchmarkVersion(2, p.copy(setup = "c"), 1)),
            listOf(
                BenchmarkResult("old", 1, date, 1.0, null, 0),
                BenchmarkResult("new", 2, date, 12.34567, null, 1),
                BenchmarkResult("tie", 2, date, 12.34567, null, 2),
                BenchmarkResult("best", 2, date, 12.34566, "+note", 3),
            ),
        )
        val all = benchmarkValues(b, 2, false)
        assertEquals("value [s]", all.table { "metadata" }.columns[1].header)
        assertEquals(listOf("true", "false", "true"), all.asMaps().map { it["best_so_far"] })
        val bests = benchmarkValues(b, 2, true)
        assertEquals(listOf("12.34566", "12.34567"), bests.asMaps().map { it["value"] })
        assertTrue("'+note" in TableCsv.write(bests.table { "metadata" }))
    }

    private fun saved(kind: TestKind, vararg fields: Pair<String, String>) =
        StoredTest("test", kind, kind.version, date, 0L, null, mapOf(*fields), null)

    @Test
    fun talkTestAndCriticalSpeedHaveSeparateRawRowsAndResults() {
        val talk = saved(TestKind.TALK, "stages" to "126:COMFORTABLE,137:COMFORTABLE,142:UNSURE", "sport" to "RUNNING")
        val cs = saved(TestKind.CRITICAL_SPEED, "trials" to "700@150,1300@300,2500@600")
        val tests = listOf(talk, cs)
        val steps = testValues(TestKind.TALK, tests, true).asMaps()
        assertEquals(listOf("126", "137", "142"), steps.map { it["hr"] })
        assertEquals("unsure", steps.last()["answer"])
        val result = testValues(TestKind.TALK, tests, false).asMaps().single()
        assertEquals("137", result["last_comfortable"])
        assertEquals("2", result["stage"])
        val trials = testValues(TestKind.CRITICAL_SPEED, tests, true).asMaps()
        assertEquals(listOf("700", "1300", "2500"), trials.map { it["distance"] })
        assertTrue(trials.all { it["residual"] == "0" })
        val fit = testValues(TestKind.CRITICAL_SPEED, tests, false).asMaps().single()
        assertEquals("4", fit["cs"])
        assertEquals("100", fit["d_prime"])
        assertEquals("1", fit["r_squared"])
    }

    @Test
    fun walkTimeIsKeptWhenEstimationIsUnavailable() {
        val walk = saved(TestKind.ROCKPORT, "time_s" to "710.25")
        val full = walk.copy(inputs = walk.inputs + mapOf("sex" to "FEMALE", "age" to "40", "weight_kg" to "65", "end_hr" to "130"))
        val older = full.copy(inputs = full.inputs + ("age" to "70"))
        val rows = testValues(TestKind.ROCKPORT, listOf(walk, full, older, full.copy(methodVersion = 2)), false).asMaps()
        assertTrue(rows.all { it["time"] == "710.25" })
        assertEquals(listOf(false, true, false, false), rows.map { it["estimated_relative_vo2max"] != null })
    }

    @Test
    fun storedFieldsRetainUnitsAndSource() {
        val tests = listOf(
            saved(TestKind.HR_PEAK, "peak_bpm" to "175", "at_ms" to "21250").copy(sessionId = "s"),
            saved(TestKind.TIME_TRIAL_30, "coverage" to "92", "mean_hr" to "152.531", "offset_min" to "7"),
            saved(TestKind.RUN_2400, "time_s" to "700.9"),
            saved(TestKind.COOPER, "distance_m" to "2900"),
        )
        val rows = tests.associate { it.kind to testValues(it.kind, tests, false).asMaps().single() }
        assertEquals("s", rows.getValue(TestKind.HR_PEAK)["session_id"])
        assertEquals("92", rows.getValue(TestKind.TIME_TRIAL_30)["coverage"])
        assertEquals("700.9", rows.getValue(TestKind.RUN_2400)["time"])
        assertEquals("2900", rows.getValue(TestKind.COOPER)["distance"])
        assertTrue("coverage [%]" in TableCsv.write(testValues(TestKind.TIME_TRIAL_30, tests, false).table { "metadata" }))
    }

    @Test
    fun missingBandDataIsNeverReplacedWithSessionTotals() {
        val band = HrBand.around(145)
        val list = listOf(
            run to SimilarHrResult.Ok(300_000, 900.0, 145.0, mapOf(BlockOutcome.GPS_GAP to 2)),
            run.copy(id = "short") to SimilarHrResult.NotAvailable(SimilarHrProblem.TOO_LITTLE_TIME, 120_000L, emptyMap()),
            run.copy(id = "no-track", distanceM = null) to SimilarHrResult.NotAvailable(SimilarHrProblem.NO_TRACK, 0L, emptyMap()),
        )
        val filtered = similarValues(list, band, false).asMaps()
        assertEquals("5.55556", filtered.first()["pace"])
        assertEquals("2", filtered.first()["gps_gap"])
        assertEquals("2", filtered[1]["time_in_band"])
        assertNull(filtered[1]["speed"])
        assertNull(filtered[1]["mean_hr"])
        assertEquals("no_track", filtered.last()["quality"])
        assertNull(filtered.last()["time_in_band"])
        assertNull(filtered.last()["gps_gap"])
        val whole = similarValues(list, band, true).asMaps()
        assertEquals("150", whole[1]["speed"])
        assertEquals("125", whole[1]["mean_hr"])
        assertNull(whole.last()["pace"])
    }

    @Test
    fun incompleteDayIsDistinctFromARestDayAndAZeroRating() {
        val list = listOf(
            run.copy(rpe = null), run.copy(id = "zero", localDate = date.plusDays(2), rpe = 0),
            run.copy(id = "partial", localDate = date.plusDays(3)), run.copy(id = "missing", localDate = date.plusDays(3), rpe = null),
        )
        val inputs = loadSources(list, LoadSeries.SUBJECTIVE, emptyMap())
        val days = LoadAverages.daily(inputs.map { it.item }, setOf(date.plusDays(1)), date.plusDays(4))
        val values = loadDays(days, inputs, LoadSeries.SUBJECTIVE, LoadSettings()).asMaps()
        assertEquals(listOf("incomplete", "rest", "load", "incomplete", "no_entry"), values.map { it["day_kind"] })
        assertEquals(listOf(null, "0", "0", "40", null), values.map { it["load"] })
    }

    @Test
    fun subjectiveLoadCountsMixedWorkoutOnceAndTrimpUsesMovementCoverageAndDatedZone() {
        val mix = Activity(
            "mix", KIND_STRENGTH, date, "UTC", 0L, true, false, movements = listOf(run),
            rpe = 4, timing = TrainingTime(1_800_000L, 600_000L, 0L, 0L),
        )
        val old = run.copy(id = "old", localDate = date.minusDays(42))
        val inputs = loadSources(listOf(mix, old), LoadSeries.SUBJECTIVE, emptyMap())
        val settings = LoadSettings(trimp = TrimpCoefficients.WOMEN)
        val rows = loadSessions(inputs, LoadSeries.SUBJECTIVE, settings, emptyList(), date).asMaps()
        assertEquals("120", rows.single()["load"])
        val zone = ZoneSet("z", Sport.RUNNING, date, ZoneAnchor.HEART_RATE_RESERVE, restBpm = 50, maxBpm = 190, maxSource = MaxSource.ENTERED, source = "manual")
        val trimp = loadSources(listOf(mix), LoadSeries.TRIMP, mapOf("run" to TrimpResult.NotAvailable(TrimpProblem.TOO_LITTLE_HR, 0.75)))
        val table = loadSessions(trimp, LoadSeries.TRIMP, settings, listOf(zone, zone.copy(validFrom = date.plusDays(1), restBpm = 55)), date)
        assertTrue("a=0.86" in table.filter)
        val movement = table.asMaps().single()
        assertEquals("run", movement["activity_id"])
        assertEquals("50", movement["rest"])
        assertEquals("75", movement["hr_coverage"])
        assertEquals("too_little_hr", movement["quality"])
        assertNull(movement["load"])
    }
}
