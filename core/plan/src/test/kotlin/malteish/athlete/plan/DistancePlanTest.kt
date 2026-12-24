package malteish.athlete.plan

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DistancePlanTest {
    private val path = "/plan/sessions/1/steps/1/steps/0"
    private val distancePlan = edited(resource(SNAPSHOT),
        "$path/durationSeconds" to null, "$path/distanceMeters" to number(400), "$path/paceSecondsPerKm" to number(330))

    @Test
    fun distanceAndPaceSurviveImportAndRepeatsWithoutInventingTotalTime() {
        val app = Installation().apply { import(distancePlan) }
        val run = app.session("run-a")
        assertEquals(330, run.steps[1].steps.first().paceSecondsPerKm)
        assertEquals(mapOf("run" to 1600L), Compare.plannedMovementMeters(run.steps))
        assertEquals(mapOf("walk" to 1080L), Compare.plannedMovementSeconds(run.steps))
        val lines = Compare.endurance(run, ActualEndurance(1510, mapOf("run" to 430, "walk" to 1080), 2750.0)).lines
        assertEquals(1600.0, lines.single { it.subject == "run" && it.quantity == "distanceMeters" }.planned)
        assertEquals(430.0, lines.single { it.subject == "run" && it.quantity == "seconds" }.actual)
        assertNull(lines.single { it.subject == "total" && it.quantity == "seconds" }.planned)
        assertNull(lines.single { it.subject == "total" && it.quantity == "distanceMeters" }.planned)
    }

    @Test
    fun requiresOneLengthAtMostOneIntensityAndNeitherOnTheRepeat() {
        val app = Installation()
        for (edit in listOf("$path/durationSeconds" to number(10), "$path/targetZone" to number(2),
            "/plan/sessions/1/steps/1/targetZone" to number(1))) {
            assertTrue(app.errors(edited(distancePlan, edit)).any { it.code == ErrorCode.INVALID_COMBINATION })
        }
        assertTrue(app.errors(edited(distancePlan, "$path/distanceMeters" to null)).any { it.code == ErrorCode.MISSING_FIELD })
    }
}
