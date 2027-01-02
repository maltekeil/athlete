package malteish.athlete.ui

import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import malteish.athlete.plan.Activity
import malteish.athlete.plan.KIND_STRENGTH
import malteish.athlete.plan.MeasurementProfile
import malteish.athlete.plan.TableCsv
import malteish.athlete.plan.TrainingTime
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.Exercise
import malteish.athlete.strength.LoadConvention
import malteish.athlete.strength.LoggedSet
import malteish.athlete.strength.SetFlags
import malteish.athlete.strength.SetValues
import malteish.athlete.strength.StrengthCorrection
import malteish.athlete.strength.StrengthField
import malteish.athlete.strength.Workout
import malteish.athlete.strength.WorkoutEntry
import malteish.athlete.strength.WorkoutState
import malteish.athlete.strength.progress
import malteish.athlete.strength.setsOf
import malteish.athlete.ui.strength.ProgressMetric
import org.junit.Test

class WorkoutValuesTest {
    private val first = Exercise("local:one", mapOf("en" to "One"), MeasurementProfile.WEIGHT_REPS, LoadConvention.TOTAL)
    private val other = first.copy(ref = "local:other", names = mapOf("en" to "Other"), loadConvention = LoadConvention.PER_SIDE)
    private val machine = first.copy(ref = "local:stack", profile = MeasurementProfile.MACHINE_LEVEL)
    private val catalogue = Catalogue(listOf(first, other, machine))
    private fun set(id: String, load: Long, flags: SetFlags = SetFlags()) =
        LoggedSet(id, SetValues(load, 5), rir = 2.5, flags = flags, confirmedUtcMs = 1000)
    private val workout = Workout(
        "w", WorkoutState.FINISHED, 0L, 3_600_000L, "UTC", "1970-01-01",
        entries = listOf(
            WorkoutEntry("e1", first.ref, note = "=text", sets = listOf(
                set("warm", 70_000, SetFlags(warmup = true)), set("main", 50_125),
                set("drop", 30_000, SetFlags(drop = true)), set("deleted", 95_000),
            )),
            WorkoutEntry("e2", machine.ref, sets = listOf(set("level", 7_500))),
        ),
        corrections = listOf(
            StrengthCorrection("c1", "main", StrengthField.LOAD, "41.25", 1200),
            StrengthCorrection("c2", "main", StrengthField.RIR, null, 1300),
            StrengthCorrection("c3", "deleted", StrengthField.WITHDRAWN, "true", 1400),
            StrengthCorrection("c4", "e1", StrengthField.EXERCISE, other.ref, 1500),
            StrengthCorrection("c5", "main", StrengthField.LOAD, "90", 1600, revokedUtcMs = 1700),
        ),
    )
    private fun rows(mode: SetView, ref: String? = null) = setValues(listOf(workout), catalogue, "en", mode, ref)
        .table { "metadata" }.let { table -> table.rows.map { row -> table.columns.map { it.name }.zip(row).toMap() } }

    @Test
    fun currentAndOriginalShareTheSelectionButNotTheValuesOrTheExerciseName() {
        val current = rows(SetView.CURRENT, other.ref)
        assertEquals(listOf("warm", "main", "drop"), current.map { it["set_id"] })
        assertEquals("41.25", current[1]["load"])
        assertNull(current[1]["rir"])
        assertEquals("per_side", current[1]["convention"])
        assertEquals("true", current[1]["corrected"])
        assertTrue(rows(SetView.CURRENT, first.ref).isEmpty())
        val raw = rows(SetView.ORIGINAL, other.ref)
        assertEquals("50.125", raw[1]["load"])
        assertEquals("2.5", raw[1]["rir"])
        assertEquals(first.ref, raw[1]["exercise_ref"])
        assertEquals("total", raw[1]["convention"])
        assertEquals("true", raw.last()["withdrawn"])
    }

    @Test
    fun workingFilterUsesProfileUnitsAndAllowsSelectionWithNotes() {
        val working = rows(SetView.WORKING)
        assertEquals(listOf("main", "level"), working.map { it["set_id"] })
        assertEquals(listOf("kg", "level"), working.map { it["unit"] })
        assertEquals("7.5", working.last()["load"])
        val table = setValues(listOf(workout), catalogue, "en", SetView.WORKING).table { "metadata" }
        val csv = TableCsv.write(table.select(listOf(0)))
        assertTrue(csv.contains("'=text"))
        assertTrue(csv.contains("41.25,kg,5"))
        assertTrue("local:stack" !in csv)
    }

    @Test
    fun assistanceRetainsItsSignAndIsSeparateFromTotalMass() {
        for (profile in listOf(MeasurementProfile.BODYWEIGHT_REPS, MeasurementProfile.BODYWEIGHT_TIME)) assistanceRetainsItsSign(first.copy(profile = profile))
    }

    private fun assistanceRetainsItsSign(body: Exercise) {
        val assisted = workout.copy(entries = listOf(WorkoutEntry("body", body.ref, sets = listOf(set("assisted", -5_250)))))
        val table = setValues(listOf(assisted), Catalogue(listOf(body)), "en", SetView.CURRENT).table { "metadata" }
        val row = table.columns.map { it.name }.zip(table.rows.single()).toMap()
        assertEquals("-5.25", row["load"])
        assertEquals("kg", row["unit"])
        assertEquals("added_or_assistance", row["convention"])
    }

    @Test
    fun aLoadLoggedAfterTheExerciseWasChangedKeepsItsUnitInTheOriginalView() {
        val plank = first.copy(ref = "local:plank", profile = MeasurementProfile.TIME)
        val hang = first.copy(ref = "local:hang", profile = MeasurementProfile.BODYWEIGHT_TIME)
        val changed = workout.copy(
            entries = listOf(WorkoutEntry("e", plank.ref, sets = listOf(LoggedSet("s", SetValues(10_000, durationS = 30), confirmedUtcMs = 2)))),
            corrections = listOf(StrengthCorrection("c", "e", StrengthField.EXERCISE, hang.ref, 1)),
        )
        val back = changed.copy(corrections = listOf(changed.corrections[0].copy(revokedUtcMs = 3), StrengthCorrection("l", "s", StrengthField.LOAD, null, 2)))
        for (w in listOf(changed, back)) {
            val table = setValues(listOf(w), Catalogue(listOf(plank, hang)), "en", SetView.ORIGINAL).table { "metadata" }
            val row = table.columns.map { it.name }.zip(table.rows.single()).toMap()
            assertEquals(listOf(plank.ref, "kg", "added_or_assistance"), listOf(row["exercise_ref"], row["unit"], row["convention"]))
        }
    }

    @Test
    fun chartTableUsesItsMetricAndPreservesMissingDays() {
        val days = progress(setsOf(other.ref, listOf(workout)))
        val load = exerciseValues(other, days + days.single().copy(topLoadMilli = null), ProgressMetric.TOP_LOAD)
        assertEquals("top_load [kg]", load.table { "metadata" }.columns[1].header)
        assertEquals(listOf(null, "41.25"), load.rows.map { it[1] })
        assertEquals("10", exerciseValues(other, days, ProgressMetric.TOTAL_REPS).rows.single()[1])
        assertEquals("1", exerciseValues(other, days, ProgressMetric.WORKING_SETS).rows.single()[1])
    }

    @Test
    fun workoutSummaryUsesSectionsOnceAndNeverInventsPauses() {
        val a = Activity(
            "w", KIND_STRENGTH, LocalDate.ofEpochDay(0), "UTC", 0L, true, false,
            elapsedMs = 3_600_000L, rpe = 5, workout = workout, timing = TrainingTime(3_000_000L, 2_400_000L, 500_000L, 100_000L),
        )
        fun totals(activity: Activity) = workoutTotals(activity).table { "metadata" }.let { table ->
            table.columns.map { it.name }.zip(table.rows.single()).toMap()
        }
        val timed = totals(a)
        assertEquals("3600", timed["elapsed"])
        assertEquals("3000", timed["load_duration"])
        assertEquals("250", timed["subjective_load"])
        assertEquals("4", timed["sets"])
        assertEquals("2", timed["working_sets"])
        val legacy = totals(a.copy(timing = null, rpe = null))
        assertEquals("3600", legacy["load_duration"])
        assertNull(legacy["paused"])
        assertNull(legacy["subjective_load"])
    }
}
