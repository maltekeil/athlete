package malteish.athlete.strength

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CoachReportTest {
    private val from = LocalDate.parse("2026-11-30")
    private val catalogue = Catalogue(listOf(Fixtures.pullUp))

    @Test
    fun weeklyReportKeepsCorrectionsAndExcludesFreeTextAndIdentifiers() {
        val period = CoachPeriod(Fixtures.data.workouts, from, from.plusDays(3))
        val report = period.report(catalogue, setOf("athlete:barbell-row", Fixtures.pullUp.ref), false, "en")
        assertEquals(1, report.sessionCount)
        assertEquals(4, report.setCount)
        val csv = report.toCsv()
        val rows = csv.trim().lines().map { it.split(',') }
        assertFalse("Day" in rows.first())
        assertEquals("7", rows[2][rows.first().indexOf("Reps")])
        assertEquals("", rows[1][rows.first().indexOf("Superset")])
        assertEquals("Custom exercise 1", report.names[Fixtures.pullUp.ref])
        for (privateText in listOf("2026-", "Europe/", "Felt fine", "Grip", "upper-a", "Weighted pull-up",
            "local:", "athlete:", "78400", Fixtures.workout1.id, "Bench press", "belt", Fixtures.T0.toString())) {
            assertFalse(csv.contains(privateText, ignoreCase = true), privateText)
        }
        assertTrue(csv.contains(",-10,kg,added load,7,"))
    }

    @Test
    fun inclusivePeriodRelativeDaysAndRenumbering() {
        val later = Fixtures.workout2.copy(localDate = from.plusDays(10).toString())
        val active = Fixtures.workout1.copy(state = WorkoutState.ACTIVE)
        val workouts = listOf(later, active, Fixtures.workout1)
        val period = CoachPeriod(workouts, from, from.plusDays(10))
        val report = period.report(catalogue, period.references.toSet(), true, "de")
        assertEquals(2, report.sessionCount)
        assertEquals(12, report.setCount)
        val rows = report.toCsv().trim().lines()
        assertTrue(rows[1].startsWith("1,2,1,11,1,1,"))
        assertTrue(rows.last().startsWith("2,2,11,11,2,1,"))
        assertEquals("1", rows[1].split(',')[8])
        assertEquals("1", rows[5].split(',')[8])
        assertEquals(listOf("athlete:incline-dumbbell-press"), CoachPeriod(workouts, from.plusDays(10), from.plusDays(10)).references)
        assertTrue(CoachPeriod(workouts, from.plusDays(1), from.plusDays(9)).references.isEmpty())
        assertTrue(CoachPeriod(workouts, from.plusDays(1), from).references.isEmpty())
        assertTrue(Fixtures.pullUp.hasUpperBodyFocus())
        assertFalse(catalogue["athlete:squat"]!!.hasUpperBodyFocus())
    }

    @Test
    fun weeklyTotalsCombineSessionsWithoutDisclosingDetails() {
        val original = Fixtures.workout1
        val period = CoachPeriod(listOf(original, original.copy(localDate = from.plusDays(6).toString()),
            original.copy(localDate = from.plusDays(7).toString())), from, from.plusDays(7))
        val csv = period.report(catalogue, setOf("athlete:barbell-row"), true, "en",
            exact = true, comments = true, weekly = true, effort = true).toCsv()
        val rows = csv.trim().lines()
        assertEquals(3, rows.size)
        assertTrue(rows[1].contains(",4,30,41.25,kg,"))
        assertTrue(rows[2].startsWith("2,"))
        assertTrue(rows[2].contains(",2,15,41.25,kg,"))
        for (text in listOf("Session", "2026", "Grip", "Felt fine", "RPE", "Day", "Bench")) assertFalse(text in csv)
    }

    @Test
    fun notesAndDateAreIndependentAndMixedWorkoutNoteStaysPrivate() {
        val period = CoachPeriod(listOf(Fixtures.workout1), from, from)
        val bench = setOf("athlete:bench-press")
        val dated = period.report(catalogue, bench, false, "de", exact = true).toCsv()
        assertTrue("2026-11-30" in dated)
        assertFalse("Grip" in dated)
        val notes = period.report(catalogue, bench, false, "de", comments = true).toCsv()
        assertTrue("Grip" in notes)
        assertFalse("Felt fine" in notes)
        assertFalse("2026" in notes)
        assertTrue("Felt fine" in period.report(catalogue, period.references.toSet(), false, "de", comments = true).toCsv())
    }
}
