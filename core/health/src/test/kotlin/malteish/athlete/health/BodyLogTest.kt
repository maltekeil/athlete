package malteish.athlete.health

import java.time.Instant
import java.time.LocalDate
import kotlin.test.*

class BodyLogTest {
    private val now = Instant.parse("2026-12-21T11:00:00Z")
    private val triceps = Site("Trizeps", "mm", "rechts", "Caliper")
    private val waist = Site("Taille", "cm")
    private val session = BodySession(now.toEpochMilli(), "Europe/Berlin", listOf(
        Trials(triceps, listOf(Attempt(10.0), Attempt(11.0), Attempt(10.5))), Trials(waist, emptyList()),
    ))

    @Test fun draftsDoNotEnterTrendsAndSkippedSitesStayEmpty() {
        val log = BodyLog().save(session.copy(draft = true))
        assertTrue(log.rows(now).isEmpty())
        val saved = log.save(session)
        val point = saved.rows(now).single()
        assertEquals(10.5, point.value)
        assertEquals(triceps.label, point.metric)
        assertEquals("mm", point.unit)
        assertEquals(2, saved.versions.size)
    }

    @Test fun identicalAttemptsExclusionsSelectionCorrectionsAndTemplateHistoryRoundTrip() {
        val a = Attempt(9.0, time = now.toEpochMilli())
        val b = Attempt(9.0, time = now.toEpochMilli())
        val c = Attempt(15.0, included = false)
        val d = Attempt(12.0)
        val series = Trials(triceps, listOf(a, b, c, d))
        assertEquals(9.0, series.result)
        assertEquals(10.5, series.copy(attempts = listOf(a, c, d)).result)
        assertFails { series.copy(selected = c.id) }
        val template = BodyTemplate("Caliper", listOf(triceps))
        val log = BodyLog().save(template).save(template.copy(name = "Neu"))
            .save(session).save(session.copy(trials = listOf(series.copy(selected = d.id))))
        val restored = BodyLog.decode(log.encode())
        assertEquals(log, restored)
        assertEquals(12.0, restored.rows(now).single().value)
        assertEquals(4, restored.current.single().trials.single().attempts.size)
        assertEquals("Neu", restored.activeTemplates.single().name)
        assertEquals("Caliper", restored.templates.first().name)
        assertTrue(restored.save(session.copy(deleted = true)).rows(now).isEmpty())
    }

    @Test fun aSessionRepresentsOneObservationAndStandardMetricsAreSeparate() {
        val weight = Site("Gewicht", "kg", area = Area.WEIGHT)
        val log = BodyLog().save(session).save(BodySession(now.toEpochMilli() - 600000, "Europe/Berlin", listOf(
            Trials(triceps, listOf(Attempt(11.5))), Trials(weight, listOf(Attempt(78.0))),
        )))
        assertEquals(78.0, log.rows(now).single { it.area == Area.WEIGHT }.value)
        val day = LocalDate.of(2026, 12, 21)
        val point = trend(log.rows(now).filter { it.area == Area.CUSTOM }, Period(day, day), day).single()
        assertEquals(11.0, point.daily)
        assertEquals(1, point.coverage)
        assertFails { weight.copy(unit = "lb") }
    }
}
