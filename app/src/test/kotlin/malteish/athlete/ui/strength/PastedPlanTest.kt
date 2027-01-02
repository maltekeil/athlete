package malteish.athlete.ui.strength

import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertIs
import malteish.athlete.plan.RoutineExchange
import malteish.athlete.strength.Catalogue
import malteish.athlete.ui.strength.PastedPlan.Problem
import org.junit.Test

class PastedPlanTest {
    private val catalogue = Catalogue(emptyList())
    private val plan = File("../docs/formats/training-routines-v2.example.json").readText().trim()

    private fun read(copied: String?) = readPastedPlan(copied, catalogue)

    @Test fun plainFencedAndPaddedTextGiveWhatTheFileGives() {
        val file = PastedPlan.Read(readPlan(plan, catalogue))
        assertEquals("Laufband und Kraft", file.routines.single().name)
        for (copied in listOf(
            plan, "\n\n  $plan \n\n", "```\n$plan\n```", "```json\n$plan\n```", " \n```json\n\n$plan\n\n```\n ",
            "```json\r\n${plan.replace("\n", "\r\n")}\r\n```\r\n",
        )) assertEquals(file, read(copied), copied.take(12))
    }

    @Test fun emptyClipboardAndOtherContentAreToldApart() {
        assertEquals(Problem.EMPTY, read(""))
        assertEquals(Problem.EMPTY, read(" \n\t"))
        assertEquals(Problem.NO_TEXT, read(null))
    }

    @Test fun cutOffTextIsRefusedWhereverItEnds() {
        for (end in 1 until plan.length) assertEquals(Problem.INVALID, read(plan.take(end)), "$end")
        assertEquals(Problem.INVALID, read("```json\n${plan.dropLast(20)}"))
        assertEquals(Problem.INVALID, read("```json\n${plan.dropLast(20)}\n```"))
    }

    @Test fun nothingBeyondTheFenceIsRepaired() {
        for (copied in listOf(
            "Hier ist der Plan:\n$plan", "$plan\nViel Erfolg!", "```json\n$plan", "$plan\n```", "json\n$plan", "```kotlin\n$plan\n```",
            "```", "``````", "{}", plan.replace("\"version\": 2", "\"version\": 3"), plan.replace("2027-01-05", "5.1.2027"),
            plan.replace("athlete:pull-up", "athlete:not-an-exercise"), plan.replace("run 1200", "run fast"),
        )) assertEquals(Problem.INVALID, read(copied), copied.take(24))
    }

    @Test fun sizeLimitIsTheOneForFilesAndCountsBytesOfThePlan() {
        val room = RoutineExchange.MAX_BYTES - plan.toByteArray().size
        // Blank space inside the object belongs to the plan, blank space and the fence around it do not.
        fun padded(extra: Int) = plan.dropLast(1) + " ".repeat(extra) + "}"
        assertIs<PastedPlan.Read>(read(padded(room)))
        assertIs<PastedPlan.Read>(read("```json\n${padded(room)}\n```"))
        assertEquals(Problem.TOO_LARGE, read(padded(room + 1)))
        assertEquals(Problem.TOO_LARGE, read("ä".repeat(RoutineExchange.MAX_BYTES / 2 + 1)))
    }
}
