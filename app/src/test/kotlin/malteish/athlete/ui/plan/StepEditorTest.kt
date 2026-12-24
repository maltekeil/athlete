package malteish.athlete.ui.plan

import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import malteish.athlete.plan.Step
import malteish.athlete.plan.StepType
import org.junit.Test

class StepEditorTest {
    private val run = Step("run-id", StepType.INTERVAL, "run", 60, note = "Relax")
    private val walk = Step("walk-id", StepType.INTERVAL, "walk", 90, note = "Easy")
    private val group = Step("group", StepType.REPEAT, count = 8, note = "Out",
        steps = listOf(run, walk))
    private fun parse(text: String, old: List<Step> = emptyList()) =
        stepsFromText(text, old, "jog", mutableSetOf("jog", "jog-step"))

    @Test
    fun movesCarryAllFieldsAndTheSavedDraftRetainsNestedGroupNotes() {
        val changed = group.copy(steps = group.steps.shift(0, 1))
        assertEquals(listOf(walk, run), changed.steps)
        val saved = listOf(changed)
        assertEquals(saved, decodeSteps(encodeSteps(saved)))
        assertEquals("8x(walk 90; run 60)", saved.program()?.encode())
        assertEquals(saved, parse(stepsText(saved), saved))
    }

    @Test
    fun expertTextKeepsIdentifiableKeysButNeverMovesNotesToDifferentMovements() {
        val previous = listOf(run, walk)
        assertEquals(listOf(walk, run.copy(durationSeconds = 75)), parse("walk 90; run 75", previous))
        val replacement = assertNotNull(parse("row 60; walk 90", previous))
        assertTrue(replacement.first().key !in listOf(run.key, walk.key, "jog-step"))
        assertNull(replacement.first().note)
        assertEquals(walk, replacement.last())
        val nested = assertNotNull(parse("10x(run 75; walk 90)", listOf(group))).single()
        assertEquals(group.key, nested.key)
        assertEquals(group.note, nested.note)
        assertEquals(run.copy(durationSeconds = 75), nested.steps.first())
    }

    @Test
    fun distanceTargetSurvivesConvertingATimedStepAndSavingTheDraft() {
        val text = "run 200m@z3; walk 90@p360"
        val steps = assertNotNull(parse(text, listOf(run, walk)))
        assertEquals(run.copy(durationSeconds = null, distanceMeters = 200, targetZone = 3), steps.first())
        assertEquals(walk.copy(paceSecondsPerKm = 360), steps.last())
        assertEquals(text, stepsText(decodeSteps(encodeSteps(steps))))
        assertEquals(text, steps.program()?.encode())
        assertNull(parse("walk 60@z0"))
    }

    @Test
    fun expertTextDistinguishesAmbiguousDuplicatesAndRespectsLimits() {
        val distinct = run.copy(key = "different", durationSeconds = 300, note = "Easy start")
        assertEquals(listOf(distinct, run), parse("run 300;run 60", listOf(run, distinct)))
        val ambiguous = assertNotNull(parse("run 30", listOf(run, distinct))).single()
        assertNull(ambiguous.note)
        assertEquals(emptyList(), parse(""))
        assertNotNull(parse("2x(2x(run 86400))"))
        assertNull(parse("2x(2x(2x(run 1)))"))
        assertNull(parse("walk 86401"))
        assertNull(parse("walk 0"))
        assertNull(parse("101x(run 1)"))
        assertNull(parse("100x(100x(" + "2x(".repeat(2000) + "walk 1))"))
        assertEquals(2_000, parse("100x(20x(walk 60))")?.program()?.steps?.size)
        assertNull(parse("100x(21x(walk 60))"))
    }

    @Test
    fun importedOversizedGroupSurvivesOpenAndSaveWithoutExpandingOrDroppingContent() {
        val tooLong = listOf(Step("outer", StepType.REPEAT, count = 100,
            steps = listOf(group.copy(count = 100))))
        assertNull(tooLong.program())
        assertEquals("100x(100x(run 60; walk 90))", stepsText(tooLong))
        assertEquals(tooLong, parse(stepsText(tooLong), tooLong))
        assertEquals(tooLong, decodeSteps(encodeSteps(tooLong)))
        assertEquals(1600, parse("100x(8x(run 60;walk 90))", tooLong)?.program()?.steps?.size)
    }
}
