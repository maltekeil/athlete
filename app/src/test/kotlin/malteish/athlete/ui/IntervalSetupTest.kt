package malteish.athlete.ui

import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import malteish.athlete.recording.Movement
import org.junit.Test

class IntervalSetupTest {
    @Test
    fun defaultIsAWalkRunProgram() {
        val p = assertNotNull(IntervalSetup().program())
        assertEquals("walk 300; 8x(run 60; walk 90); walk 300", p.encode())
        assertEquals(1_800_000L, p.totalMs)
        assertEquals(18, p.steps.size)
        assertEquals(mapOf(Movement.RUN to 480_000L, Movement.WALK to 1_320_000L), p.movementTotals(p.totalMs))
        val nine = assertNotNull(IntervalSetup(repeats = "9").program())
        assertEquals(1_950_000L, nine.totalMs)
        assertEquals(20, nine.steps.size)
        val longer = IntervalPart.FIRST.apply(IntervalSetup(), 75, Movement.RUN)
        assertEquals(1_920_000L, longer.program()?.totalMs)
        val stop = IntervalPart.SECOND.apply(longer, 0, Movement.WALK)
        assertEquals("walk 300; 8x(run 75); walk 300", stop.program()?.encode())
        assertNull(IntervalPart.FIRST.apply(stop, 0, Movement.RUN).program())
    }

    @Test
    fun incompleteInputsAreDistinctFromTurningOffAnInterval() {
        assertNull(stepSeconds("", "12", whole = false, planned = false))
        assertNull(stepSeconds("1", "", whole = false, planned = false))
        assertNull(stepSeconds("600", "1", whole = false, planned = false))
        assertNull(stepSeconds("0", "60", whole = false, planned = true))
        assertNull(stepSeconds("0", "0", whole = false, planned = true))
        assertEquals(0, stepSeconds("0", "0", whole = false, planned = false))
        assertEquals(36_000, stepSeconds("600", "", whole = true, planned = false))
        assertEquals(86_400, stepSeconds("1440", "0", whole = false, planned = true))
    }

    @Test
    fun settingsRoundTripAndUnknownValuesFallBack() {
        val s = IntervalSetup(warmUpMin = "0", repeats = "4", first = Movement.BIKE, firstSec = "120", second = Movement.REST, secondSec = "30", coolDownMin = "")
        assertEquals(s, IntervalSetup.decode(s.encode()))
        assertEquals("4x(bike 120; rest 30)", s.program()!!.encode())
        assertEquals(IntervalSetup(), IntervalSetup.decode("garbage;m1=swim"))
    }

    @Test
    fun invalidValuesGiveNoProgram() {
        assertNull(IntervalSetup(repeats = "0").program())
        assertNull(IntervalSetup(repeats = "101").program())
        assertNull(IntervalSetup(firstSec = "0", secondSec = "").program())
        assertNull(IntervalSetup(warmUpMin = "x").program())
    }
}
