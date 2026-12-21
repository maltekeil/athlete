package malteish.athlete.ui.health

import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import malteish.athlete.plan.Activity
import malteish.athlete.plan.KIND_ENDURANCE
import malteish.athlete.recording.Sport
import malteish.athlete.ui.IntervalSetup
import org.junit.Test

class TrainingMinutesTest {
    private val session = Activity(
        "qa", KIND_ENDURANCE, LocalDate.parse("2026-12-19"), "Europe/Berlin", 0L,
        finished = true, manual = true, sport = Sport.RUNNING, program = IntervalSetup().program(),
        activeMs = 30 * 60_000L, elapsedMs = 35 * 60_000L,
    )

    @Test fun comparisonKeepsPausesOutAndShowsBothMovements() {
        val logged = listOf(session, session.copy(finished = false))
        assertEquals(30.0, TrainingMinutes.ALL.calculate(logged))
        assertEquals(8.0, TrainingMinutes.RUN.calculate(logged))
        assertEquals(22.0, TrainingMinutes.WALK.calculate(logged))
        assertEquals(30.0, TrainingMinutes.AEROBIC.calculate(logged))
        assertNull(TrainingMinutes.STRENGTH.calculate(logged))
    }

    @Test fun missingTimeAndActualZeroDiffer() {
        assertNull(TrainingMinutes.RUN.calculate(emptyList()))
        assertNull(TrainingMinutes.RUN.calculate(listOf(session.copy(activeMs = null))))
        assertEquals(0.0, TrainingMinutes.RUN.calculate(listOf(session.copy(activeMs = 10_000L))))
    }
}
