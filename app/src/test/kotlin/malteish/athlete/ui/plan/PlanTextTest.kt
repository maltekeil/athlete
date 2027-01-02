package malteish.athlete.ui.plan

import java.util.Locale
import kotlin.test.assertEquals
import malteish.athlete.plan.ComparisonLine
import org.junit.Test

class PlanTextTest {
    @Test
    fun onlyAddedWeightShowsAPlus() {
        fun hang(load: Double?, added: Boolean) = setSpecText(3, null, 30, null, load, load?.let { "kg" }, added).substringAfter(" · ", "")
        assertEquals("+10 kg", hang(10.0, added = true))
        assertEquals("-20 kg", hang(-20.0, added = true))
        assertEquals("10 kg", hang(10.0, added = false))
        assertEquals("", hang(null, added = true))
    }

    @Test
    fun theComparisonMarksAddedWeightToo() {
        val line = ComparisonLine("athlete:dead-hang", "load", "kg", 10.0, null)
        fun text(value: Double?, added: Boolean) = comparisonValue(line, value, added, Locale.GERMAN)
        assertEquals("+10 kg", text(10.0, added = true))
        assertEquals("+7,5 kg", text(7.5, added = true))
        assertEquals("10 kg", text(10.0, added = false))
        assertEquals("-5 kg", text(-5.0, added = true))
        assertEquals("–", text(null, added = true))
    }
}
