package malteish.athlete.ui.strength

import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.time.LocalDate
import java.util.zip.ZipInputStream
import kotlin.test.*
import kotlinx.coroutines.test.runTest
import malteish.athlete.health.Area
import malteish.athlete.recording.Sport
import malteish.athlete.training.MaxSource
import malteish.athlete.training.ZoneAnchor
import malteish.athlete.training.ZoneSet
import org.junit.Test

class CoachProfileTest {
    @Test fun sexIsOptionalAndOnlyExportedWhenShared() {
        val today = LocalDate.of(2027, 1, 2)
        assertNull(personalValue(Share.SEX, "", today))
        val values = mapOf(Share.SEX to personalValue(Share.SEX, "  free text  ", today)!!)
        assertTrue(personalRows(emptySet(), values, emptyList(), today).isEmpty())
        assertEquals(listOf(PersonalRow("sex", "free text")), personalRows(setOf(Share.SEX), values, emptyList(), today))
    }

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

    @Test fun ageDoesNotReleaseBirthdayOrOtherDetails() {
        val today = LocalDate.parse("2027-01-01")
        assertNull(personalValue(Share.BIRTH, "29.02.2025", today))
        assertNull(personalValue(Share.BIRTH, "02.01.2027", today))
        assertEquals("180.5", personalValue(Share.HEIGHT, "180,5", today))
        val values = mapOf(Share.BIRTH to personalValue(Share.BIRTH, "02.01.2000", today)!!, Share.SEX to "secret")
        assertEquals(listOf(PersonalRow("age_years", "26")), personalRows(setOf(Share.AGE), values, emptyList(), today))
        assertEquals(listOf(PersonalRow("birth_date", "2000-01-02")), personalRows(setOf(Share.BIRTH), values, emptyList(), today))
        assertTrue(personalRows(emptySet(), values, emptyList(), today).isEmpty())
    }

    @Test fun pulseReferencesUseSeparateGrantsAndRespectEndAndManualValues() {
        val end = LocalDate.parse("2027-01-01")
        val zone = ZoneSet("private", Sport.RUNNING, end, ZoneAnchor.HEART_RATE_RESERVE,
            restBpm = 55, maxBpm = 185, maxSource = MaxSource.ENTERED, source = "private note", threshold1Bpm = 140)
        val zones = listOf(zone, zone.copy(validFrom = end.plusDays(1), maxBpm = 199))
        val values = mapOf(Share.REST to "52")
        assertEquals(listOf(PersonalRow("resting_bpm", "52")), personalRows(setOf(Share.REST), values, zones, end))
        assertEquals(listOf(PersonalRow("max_bpm", "185", "RUNNING", "ENTERED")),
            personalRows(setOf(Share.MAX), values, zones, end))
        assertEquals(listOf(PersonalRow("lt1_bpm", "140", "RUNNING")),
            personalRows(setOf(Share.THRESHOLDS), values, zones, end))
        assertTrue(personalRows(setOf(Share.HR), values, zones, end).isEmpty())
    }
}
