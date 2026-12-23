package malteish.athlete.ui

import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class MovementSetupTest {
    @Test
    fun theLastChoiceSurvivesStorageAndUnknownTextFallsBack() {
        val setup = MovementSetup(outdoor = false, intervals = true, pulse = false)
        assertEquals(setup, MovementSetup.decode(setup.encode()))
        assertEquals(MovementSetup(), MovementSetup.decode(""))
        assertEquals(MovementSetup(outdoor = false), MovementSetup.decode("outdoor=false;future=1;pulse=maybe"))
    }

    @Test
    fun daysAreNamedWithinAWeekAndDatedBefore() {
        val today = LocalDate.parse("2026-12-23")
        assertEquals("Montag", Format.day(LocalDate.parse("2026-12-21"), today, Locale.GERMAN))
        assertEquals("16.12.", Format.day(LocalDate.parse("2026-12-16"), today, Locale.GERMAN))
        assertEquals("16.12.2025", Format.day(LocalDate.parse("2025-12-16"), today, Locale.GERMAN))
        assertEquals("16 Dec", Format.day(LocalDate.parse("2026-12-16"), today, Locale.ENGLISH))
    }
}
