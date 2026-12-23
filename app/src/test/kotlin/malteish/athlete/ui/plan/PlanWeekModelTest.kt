package malteish.athlete.ui.plan

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import malteish.athlete.data.EnduranceRow
import malteish.athlete.data.TrainingLog
import malteish.athlete.data.TrainingPart
import malteish.athlete.plan.Activity
import malteish.athlete.plan.ActivityRef
import malteish.athlete.plan.BalanceEntry
import malteish.athlete.plan.BalanceStatus
import malteish.athlete.plan.KIND_STRENGTH
import malteish.athlete.plan.PlanWeek
import malteish.athlete.plan.Routine
import malteish.athlete.plan.RoutineExercise
import malteish.athlete.plan.Session
import malteish.athlete.plan.SessionKind
import malteish.athlete.strength.LoggedSet
import malteish.athlete.strength.SetFlags
import malteish.athlete.strength.SetValues
import malteish.athlete.strength.StrengthData
import malteish.athlete.strength.Workout
import malteish.athlete.strength.WorkoutEntry
import malteish.athlete.strength.WorkoutState
import malteish.athlete.strength.asRoutine
import malteish.athlete.ui.strength.SavedRoutine
import malteish.athlete.ui.strength.programSteps
import malteish.athlete.ui.strength.withMoved
import org.junit.Test

class PlanWeekModelTest {
    private val minute = 60_000L
    private val today = LocalDate.parse("2026-12-23") // a Wednesday
    private val wednesday = today.toString()

    private fun at(day: String, hour: Int) = LocalDate.parse(day).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() + hour * 60 * minute
    private fun workout(id: String, day: String, hour: Int = 9, sets: Int = 1, state: WorkoutState = WorkoutState.FINISHED) = Workout(
        id, state, at(day, hour), at(day, hour + 1), "UTC", day,
        entries = listOf(WorkoutEntry("$id-e", "athlete:squat", sets = List(sets) { LoggedSet("$id-$it", SetValues(40_000, 8), null, SetFlags(), at(day, hour) + 30 * minute) })),
    )
    private fun activities(vararg workouts: Workout) = Activity.build(emptyList(), emptyList(), StrengthData(workouts = workouts.toList()), TrainingLog())
    private fun template(id: String, name: String, vararg dates: String) = SavedRoutine(id, null, Routine(name, listOf(RoutineExercise("athlete:squat", sets = 3)), dates.toList()))
    private fun startedFrom(name: String, training: String) = SavedRoutine("copy-$training", training, Routine(name, listOf(RoutineExercise("athlete:squat", sets = 3))))
    private fun session(key: String, day: String, status: BalanceStatus = BalanceStatus.OPEN, kind: SessionKind = SessionKind.STRENGTH) =
        Session(key = key, title = key, kind = kind, localDate = day).let { BalanceEntry(key, day, status, it, it, false) }

    private fun List<WeekDay>.on(date: String) = single { it.date.toString() == date }
    private fun WeekDay.text() = entries.map {
        when (it) {
            is DayEntry.Done -> "done " + it.training.id
            is DayEntry.Appointment -> "plan " + it.entry.sessionKey + (if (it.running) " running" else "") + if (it.startable) " start" else ""
            is DayEntry.Template -> "template " + it.row.routine.name + if (it.startable) " start" else ""
        }
    }

    @Test
    fun withoutAPlanTheWeekRunsFromMondayToSundayAndShowsTemplates() {
        val days = weekDays(mondayWeek(today), today, activities(workout("w", "2026-12-21")), listOf(template("a", "Full body", wednesday, "2026-12-25")))
        assertEquals((21..27).map { "2026-12-$it" }, days.map { it.date.toString() })
        assertEquals(listOf("done w"), days.on("2026-12-21").text())
        assertEquals(emptyList(), days.on("2026-12-22").text())
        assertEquals(listOf("template Full body start"), days.on(wednesday).text())
        assertEquals(listOf("template Full body"), days.on("2026-12-25").text(), "only today's entry can be started")
    }

    @Test
    fun aPlanWeekKeepsItsOwnDays() {
        val week = PlanWeek(LocalDate.parse("2026-12-23"), LocalDate.parse("2026-12-26"))
        val days = weekDays(week, today, activities(workout("before", "2026-12-22")), emptyList(), listOf(session("a", "2026-12-24")))
        assertEquals(listOf("2026-12-23", "2026-12-24", "2026-12-25", "2026-12-26"), days.map { it.date.toString() })
        assertEquals(listOf(emptyList(), listOf("plan a"), emptyList(), emptyList()), days.map { it.text() })
    }

    @Test
    fun aTemplateIsDoneOnlyByAFinishedTrainingStartedFromItThatDay() {
        val rows = listOf(template("a", "Full body", "2026-12-21", wednesday), template("b", "Legs", wednesday))
        fun wednesdayWith(routines: List<SavedRoutine>, vararg workouts: Workout) = weekDays(mondayWeek(today), today, activities(*workouts), rows + routines).on(wednesday).text()
        val done = workout("w", wednesday)
        assertEquals(listOf("done w", "template Legs start"), wednesdayWith(listOf(startedFrom("Full body", "w")), done))
        assertEquals(listOf("done w", "template Full body start", "template Legs start"), wednesdayWith(emptyList(), done), "another training does not count")
        assertEquals(
            listOf("template Full body start", "template Legs start"),
            wednesdayWith(listOf(startedFrom("Full body", "w")), workout("w", "2026-12-22")), "nor does one of another day",
        )
        val running = workout("w", wednesday, state = WorkoutState.ACTIVE)
        assertEquals(listOf("template Full body start", "template Legs start"), wednesdayWith(listOf(startedFrom("Full body", "w")), running))
        assertEquals(listOf("template Full body start", "template Legs start"), wednesdayWith(listOf(startedFrom("Full body", "w")), workout("w", wednesday, sets = 0)))
    }

    @Test
    fun aDonePlanAppointmentIsShownByItsTraining() {
        val entries = listOf(session("a", wednesday, BalanceStatus.COMPLETED), session("b", wednesday), session("c", wednesday), session("race", wednesday, kind = SessionKind.EVENT))
        val linked = mapOf("a" to ActivityRef(KIND_STRENGTH, "w"), "c" to ActivityRef(KIND_STRENGTH, "open"))
        val days = weekDays(mondayWeek(today), today, activities(workout("w", wednesday)), emptyList(), entries, linked)
        assertEquals(listOf("done w", "plan b start", "plan c running", "plan race"), days.on(wednesday).text())
        // Its training took place a day later: both days say so, and the appointment is not due again.
        val later = weekDays(mondayWeek(today), today, activities(workout("w", "2026-12-24")), emptyList(), entries.take(1), linked)
        assertEquals(listOf("plan a"), later.on(wednesday).text())
        assertEquals(listOf("done w"), later.on("2026-12-24").text())
    }

    @Test
    fun severalOnOneDayComeInTheirOrder() {
        val days = weekDays(
            mondayWeek(today), today, activities(workout("evening", wednesday, 18), workout("morning", wednesday, 7)),
            listOf(template("a", "Legs", wednesday)), listOf(session("run", wednesday)),
        )
        assertEquals(listOf("done morning", "done evening", "plan run start", "template Legs start"), days.on(wednesday).text())
    }

    @Test
    fun nothingIsStartedOnAPausedDay() {
        val day = weekDays(
            mondayWeek(today), today, emptyList(), listOf(template("a", "Legs", wednesday)), listOf(session("run", wednesday, BalanceStatus.PAUSED)), paused = setOf(wednesday),
        ).on(wednesday)
        assertTrue(day.paused)
        assertEquals(listOf("plan run", "template Legs"), day.text())
    }

    @Test
    fun aMixedTrainingBecomesATemplateWithItsMovements() {
        val run = EnduranceRow("run", "RUNNING", true, "FINISHED", at(wednesday, 9), at(wednesday, 9) + 20 * minute, "UTC", wednesday, false, "run 1200", 20 * minute, 20 * minute, null, null, null, 1)
        val log = TrainingLog(parts = listOf(TrainingPart("run", "w", false, true, "main")))
        val routine = Activity.build(listOf(run), emptyList(), StrengthData(workouts = listOf(workout("w", wednesday))), log).single().asRoutine("Mixed", log)
        routine.validate()
        assertEquals(listOf("RUNNING", null), routine.exercises.map { it.sport })
        assertEquals(listOf(null, "athlete:squat"), routine.exercises.map { it.exercise })
        assertEquals(emptyList(), routine.dates)
        assertEquals("run 1200", routine.exercises.first().program)
        assertEquals(routine, Routine.decode(routine.encode()))
    }

    @Test
    fun templateProgrammesSurviveTheStepEditor() {
        for (text in listOf("run 1200", "walk 300; 3x(run 60; walk 30); walk 300")) assertEquals(text, stepsText(programSteps(text)!!))
        assertEquals("walk 300; 3x(run 60; walk 30)", programSteps("walk 300; 3x(run 60; walk 30)")?.program()?.encode())
        assertEquals(emptyList(), programSteps(null))
    }

    @Test
    fun aProgrammeTheStepEditorCannotShowIsNotTakenForAnEmptyOne() {
        val deep = "2x(2x(2x(run 60)))"
        val routine = Routine("Deep", listOf(RoutineExercise(sport = "RUNNING", program = deep)))
        routine.validate()
        assertNull(programSteps(deep))
        assertEquals(deep, Routine.decode(routine.encode()).exercises.single().program)
    }

    @Test
    fun rowsOfATemplateMoveWithTheirContent() {
        val rows = listOf("a" to 1, "b" to 2, "c" to 3)
        assertEquals(listOf("b" to 2, "c" to 3, "a" to 1), rows.withMoved("a", 2))
        assertEquals(listOf("c" to 3, "a" to 1, "b" to 2), rows.withMoved("c", 0))
        assertEquals(rows, rows.withMoved("b", 1))
        assertEquals(listOf("a" to 1, "c" to 3, "b" to 2), rows.withMoved("b", 9), "an index past the end is the end")
        assertEquals(rows, rows.withMoved("gone", 0))
        assertEquals(emptyList(), emptyList<Pair<String, Int>>().withMoved("a", 0))
    }

    @Test
    fun everyDayOfAMonthHasItsWeekday() {
        val rows = monthRows(YearMonth.of(2027, 2))
        assertEquals(28, rows.flatten().filterNotNull().size)
        for (row in rows) row.forEachIndexed { i, day -> if (day != null) assertEquals(DayOfWeek.of(i + 1), day.dayOfWeek) }
        assertEquals(5, monthRows(YearMonth.of(2026, 12)).size)
    }
}
