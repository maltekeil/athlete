package malteish.athlete.plan

import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class RoutineExchangeTest {
    @Test fun publishedExampleAndPulseDefaultsRoundTrip() {
        val example = File("../../docs/formats/training-routines-v2.example.json").readText()
        val document = RoutineExchange.parse(example)
        val routine = document.routines.single()
        assertEquals(2, routine.dates.size)
        assertEquals(listOf(true, false, true, false), routine.exercises.map { it.pulse })
        assertEquals(42500, routine.exercises[2].loadMilli)
        assertEquals(document, RoutineExchange.parse(document.encode()))
        assertEquals(routine, Routine.decode(routine.encode()))
        assertFails { RoutineExchange.parse(example.replace("\"version\": 2", "\"version\": 3")) }
        assertFails { RoutineExchange.parse(example.replace("\"sets\": 3", "\"sets\": 0")) }
        assertFails { RoutineExchange.parse(example.replace("\"sets\": 3", "\"sets\": 3, \"sport\": \"WALKING\"")) }
        assertFails { RoutineExchange.parse(example.replace("2027-01-12", "2027-01-05")) }
    }

    @Test fun evaluationKeepsOneTrainingAndHonoursPrivacyOptionsForAllSections() {
        val date = LocalDate.parse("2026-12-22")
        val run = EvalActivity("run", "endurance", date, "UTC", 0, note = "section note", activeSeconds = 1200,
            sport = "running", startLatitude = 12.34, startLongitude = 23.45, role = "warmup")
        val gym = EvalActivity("gym", "training", date, "UTC", 0, activeSeconds = 3900, elapsedSeconds = 4200,
            strengthSeconds = 2700, transitionSeconds = 300, sections = listOf(run, run.copy(id = "cool", role = "cooldown")))
        fun report(options: EvaluationOptions, item: EvalActivity) =
            Json.parseToJsonElement(Evaluation.write(options, listOf(item), emptyList(), emptyList(), 0)).jsonObject
        val options = EvaluationOptions(date, date)
        assertEquals(Evaluation.FORMAT, report(options, run).getValue("format").jsonPrimitive.content)
        val mixed = report(options, gym)
        assertEquals("athlete-evaluation/2", mixed.getValue("format").jsonPrimitive.content)
        val training = mixed.getValue("activities").jsonArray.single().jsonObject
        assertEquals(2, training.getValue("sections").jsonArray.size)
        assertFalse("12.34" in mixed.toString())
        assertTrue("12.34" in report(options.copy(location = true), gym).toString())
        val redacted = report(options.copy(notes = false, metrics = false), gym).toString()
        assertFalse("section note" in redacted)
        assertFalse("activeSeconds" in redacted)
        assertFalse("transitionSeconds" in redacted)
    }
}
