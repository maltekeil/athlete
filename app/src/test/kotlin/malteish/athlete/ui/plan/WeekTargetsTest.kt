package malteish.athlete.ui.plan

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class WeekTargetsTest {
    private val stored = linkedMapOf("sessions" to 4.0, "climbMetres" to 312.123456, "run_minutes" to 90.0)

    @Test
    fun unknownTargetsAndUntouchedValuesStayExactlyAsTheyWere() {
        val texts = targetTexts(stored)
        assertEquals(stored.keys.toList(), texts.keys.toList())
        assertEquals(stored, targetValues(texts, stored))
        val edited = targetValues(texts + ("sessions" to "5") + ("walkMinutes" to "37,5"), stored)!!
        assertEquals(mapOf("sessions" to 5.0, "climbMetres" to 312.123456, "run_minutes" to 90.0, "walkMinutes" to 37.5), edited)
        assertEquals(mapOf("climbMetres" to 312.123456), targetValues(texts - "sessions" - "run_minutes", stored))
    }

    @Test
    fun anEmptyOrInvalidNumberIsNotSaved() {
        assertNull(targetValues(mapOf("sessions" to ""), emptyMap()))
        assertNull(targetValues(mapOf("sessions" to "many"), stored))
    }

    @Test
    fun aTargetIsOfferedOnceWhateverItsSpelling() {
        assertFalse("runMinutes" in offeredTargets(stored.keys))
        assertFalse("sessions" in offeredTargets(stored.keys))
        assertTrue("walkMinutes" in offeredTargets(stored.keys))
    }
}
