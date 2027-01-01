package malteish.athlete.ui.strength

import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.time.LocalDate
import java.util.zip.ZipInputStream
import kotlin.test.*
import kotlinx.coroutines.test.runTest
import malteish.athlete.health.Area
import org.junit.Test

class CoachProfileTest {
    @Test fun profilesAreIndependentAndSelectionsSurviveSerialization() {
        val minimal = CoachProfile(selected = setOf("athlete:deadlift"), weekly = true)
        val cardio = CoachProfile(selected = setOf("WALKING", "RUNNING", "local:a,b"), fields = setOf(Share.HR, Share.WEIGHT))
        for (profile in listOf(minimal, cardio, CoachProfile.full)) assertEquals(profile, CoachProfile.decode(profile.encode()))
        assertFalse(minimal.includes("RUNNING"))
        assertTrue(cardio.includes("WALKING"))
        assertFalse(cardio.includes("CYCLING"))
        assertTrue(CoachProfile.full.includes("future"))
        assertTrue(Area.entries.all(CoachProfile.full::allows))
        assertTrue(Area.entries.none(minimal::allows))
        assertEquals(listOf(Area.WEIGHT), Area.entries.filter(cardio::allows))
        assertFalse(CoachProfile(fields = setOf(Share.BODY)).allows(Area.CUSTOM))
    }

    @Test fun timeBaseUsesSameOriginAcrossTables() {
        val from = LocalDate.parse("2026-12-29")
        assertEquals("1", CoachTime.WEEK.display(from, from.plusDays(6)))
        assertEquals("2", CoachTime.WEEK.display(from, from.plusDays(7)))
        assertEquals("8", CoachTime.DAY.display(from, from.plusDays(7)))
        assertEquals("2027-01-05", CoachTime.DATE.display(from, from.plusDays(7)))
    }

    @Test fun onlyNonemptyReviewedTablesAreWritten() = runTest {
        val directory = Files.createTempDirectory("coach").toFile()
        val export = CoachExport(directory)
        try {
            export.table("empty.csv", "unused") {}
            export.table("one.csv", "a,b") { row("=SUM(1,2)", -1.5) }
            val single = ByteArrayOutputStream().also(export::write).toString("UTF-8")
            assertEquals("a,b\r\n\"'=SUM(1,2)\",-1.5\r\n", single)
            export.table("two.csv", "b") { row("ok") }
            val zip = ByteArrayOutputStream().also(export::write).toByteArray()
            ZipInputStream(zip.inputStream()).use {
                assertEquals("one.csv", it.nextEntry.name)
                assertEquals(single, it.readBytes().decodeToString())
                assertEquals("two.csv", it.nextEntry.name)
                assertNull(it.nextEntry)
            }
        } finally {
            export.discard()
        }
        assertFalse(directory.exists())
    }
}
