package malteish.athlete.ui

import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import malteish.athlete.data.EnduranceRow
import malteish.athlete.data.MorningListRow
import malteish.athlete.data.SessionCorrectionEntity
import malteish.athlete.data.StoredCorrection
import malteish.athlete.data.TrainingLog
import malteish.athlete.data.TrainingPart
import malteish.athlete.plan.Activity
import malteish.athlete.recording.Sport
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.StrengthCorrection
import malteish.athlete.strength.StrengthData
import malteish.athlete.strength.StrengthField
import malteish.athlete.strength.Template
import malteish.athlete.strength.Workout
import malteish.athlete.strength.WorkoutEntry
import malteish.athlete.strength.WorkoutState
import malteish.athlete.training.DayEntry
import org.junit.Test

class HistorySearchTest {
    private val date = LocalDate.of(2026, 12, 24)
    private val catalogue = Catalogue(emptyList())
    private val run = EnduranceRow(
        "run", "RUNNING", false, "FINISHED", 10, 20, "UTC", date.toString(), true, null, 10, 10, null, null, null, 0,
    )
    private val workout = Workout(
        "w", WorkoutState.FINISHED, 0, 40, "UTC", date.toString(), note = "Gelände nass",
        entries = listOf(WorkoutEntry("e", "old-name", note = "Schulter links")),
        corrections = listOf(StrengthCorrection("c", "e", StrengthField.EXERCISE, "new-name", 41)),
    )

    private fun note(order: Long, text: String?, revoked: Boolean = false) =
        StoredCorrection(SessionCorrectionEntity("n$order", "run", "NOTE", text, 90 - order, if (revoked) 100 else null), order)

    private fun search(
        query: String, activities: List<Activity> = emptyList(), days: List<DayEntry> = emptyList(),
        morning: List<MorningListRow> = emptyList(), optIn: Boolean = false,
    ) = searchHistory(searchTerms(query), activities, catalogue, "de", mapOf(Sport.RUNNING.name to "Laufen"), days, morning, optIn)

    @Test
    fun onlyTheEffectiveTextCanMatchIncludingAfterUndoAndClear() {
        val history = listOf(note(1, "old"), note(2, "current"), note(3, "revoked", revoked = true))
        val sessions = Activity.build(listOf(run), history, null)
        assertTrue(search("old", sessions).isEmpty())
        assertTrue(search("revoked", sessions).isEmpty())
        val result = search("  CURRENT  ", sessions).single()
        assertEquals(Route.Detail("run"), result.route)
        assertEquals("current", result.snippet)
        assertNull(search("laufen", sessions).single().snippet)
        val cleared = Activity.build(listOf(run), history + note(4, null), null)
        assertTrue(search("current", cleared).isEmpty())
        assertTrue(search("current", Activity.build(emptyList(), history, null)).isEmpty())
    }

    @Test
    fun eachNoteOpensItsOwnerAndTheCorrectedExerciseIsSearchable() {
        val sessions = Activity.build(
            listOf(run), listOf(note(1, "Wind von links")), StrengthData(workouts = listOf(workout)),
            TrainingLog(parts = listOf(TrainingPart("run", "w", false, false, "main"))),
        )
        assertEquals(HistorySource.TRAINING, search("GELÄNDE", sessions).single().source)
        val exercise = search("  new-name    LINKS", sessions).single()
        assertEquals(HistorySource.EXERCISE, exercise.source)
        assertEquals(Route.Workout("w"), exercise.route)
        assertEquals("Schulter links", exercise.snippet)
        assertTrue(search("old-name", sessions).isEmpty())
        assertTrue(search("gelände links", sessions).isEmpty())
        assertEquals(listOf(Route.Detail("run"), Route.Workout("w")), search("links", sessions).map { it.route })
        assertTrue(search("   ", sessions).isEmpty())
    }

    @Test
    fun trainingTitlesCanMatchButTemplateInstructionsAreNeverPresentedAsActualNotes() {
        val source = Template("template", "Zugtraining", note = "Anweisung", createdUtcMs = 0)
        val data = StrengthData(templates = listOf(source), workouts = listOf(workout.copy(templateId = source.id)))
        val all = Activity.build(emptyList(), emptyList(), data)
        fun find(text: String) = searchHistory(
            searchTerms(text), all, catalogue, "de", emptyMap(), emptyList(), emptyList(), false, data.templates,
        )
        val hit = find("Zug").single()
        assertEquals(Route.Workout("w"), hit.route)
        assertEquals(source.name, hit.name)
        assertNull(hit.snippet)
        assertTrue(find("Anweisung").isEmpty())
    }

    @Test
    fun dayNotesIncludeOlderDatesAndShowTheActualMatchInsideLongText() {
        val old = date.minusYears(1)
        val days = listOf(DayEntry(old, null, "x".repeat(900) + "\n  Regen  abends" + "y".repeat(300)), DayEntry(date, null, "Regen"))
        val hits = search("regen", days = days)
        assertEquals(listOf(date, old), hits.map { it.date })
        assertTrue(hits.last().snippet!!.contains("Regen abends"))
        assertTrue(hits.last().snippet!!.length < 150)
        assertTrue(search("regen", days = listOf(DayEntry(old, null, null))).isEmpty())
    }

    @Test
    fun noMorningTextOrCountsWithoutOptInAndNeverSearchMeasurementValues() {
        val row = MorningListRow(
            "m", 1, null, "COMPLETE", 100, "UTC", date.toString(), "VALID", true, 57.0, 42.0, 3.7, 0.1, "Zeitumstellung", 5,
        )
        assertTrue(search("Zeit", morning = listOf(row)).isEmpty())
        val hit = search("Zeit", morning = listOf(row), optIn = true).single()
        assertEquals(Route.MorningResult("m"), hit.route)
        assertEquals(HistorySource.MORNING, hit.source)
        assertTrue(search("57", morning = listOf(row), optIn = true).isEmpty())
        assertTrue(search("Zeit", morning = listOf(row.copy(note = null)), optIn = true).isEmpty())
    }
}
