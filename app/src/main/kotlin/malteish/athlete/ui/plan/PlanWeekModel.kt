package malteish.athlete.ui.plan

import java.time.LocalDate
import malteish.athlete.plan.Activity
import malteish.athlete.plan.ActivityRef
import malteish.athlete.plan.BalanceEntry
import malteish.athlete.plan.BalanceStatus
import malteish.athlete.plan.PlanWeek
import malteish.athlete.plan.SessionKind
import malteish.athlete.plan.mondayOf
import malteish.athlete.plan.performed
import malteish.athlete.ui.strength.SavedRoutine

/** One line of a day in the week: what was done, or what is due. */
sealed interface DayEntry {
    data class Done(val training: Activity) : DayEntry

    /** A plan appointment. Done only if its training is not on this day's list, for example because it took place on another day. */
    data class Appointment(val entry: BalanceEntry, val running: Boolean, val startable: Boolean) : DayEntry

    /** A template with this day. */
    data class Template(val row: SavedRoutine, val startable: Boolean) : DayEntry
}

data class WeekDay(val date: LocalDate, val paused: Boolean, val entries: List<DayEntry>)

/** Monday to Sunday, the week without a plan. */
fun mondayWeek(date: LocalDate): PlanWeek = mondayOf(date).let { PlanWeek(it, it.plusDays(6)) }

/** Templates of [day] a finished training was started from on that day; the training's own copy carries the name. */
fun trainedTemplates(routines: List<SavedRoutine>, activities: List<Activity>, day: LocalDate): Set<String> {
    val trainings = activities.filter { it.localDate == day && it.performed }.map { it.id }.toSet()
    return routines.filter { it.owner in trainings }.map { it.routine.name }.toSet()
}

/** Templates still due on [day]. */
fun dueTemplates(routines: List<SavedRoutine>, activities: List<Activity>, day: LocalDate): List<SavedRoutine> {
    val trained = trainedTemplates(routines, activities, day)
    return routines.filter { it.owner == null && day.toString() in it.routine.dates && it.routine.name !in trained }
}

/**
 * The days of [week]: first the trainings in the order they took place, then what is due. [appointments] are the dated
 * sessions of the plan's week, [linked] the training that belongs to one of them by its key. An appointment whose
 * training is listed on the same day is that training and gets no line of its own. Only today's lines can be started,
 * and none on a paused day. This is display only: nothing here counts for a plan.
 */
fun weekDays(
    week: PlanWeek, today: LocalDate, activities: List<Activity>, routines: List<SavedRoutine>,
    appointments: List<BalanceEntry> = emptyList(), linked: Map<String, ActivityRef> = emptyMap(),
    paused: Set<String> = emptySet(), planToday: LocalDate = today,
): List<WeekDay> = week.days.map { day ->
    val rest = day.toString() in paused
    val trainings = activities.filter { it.localDate == day && it.performed }.sortedBy { it.startUtcMs }
    val shown = trainings.map { ActivityRef(it.kind, it.id) }.toSet()
    val planned = appointments.filter { it.localDate == day.toString() }.mapNotNull { entry ->
        val training = linked[entry.sessionKey]
        val done = entry.status == BalanceStatus.COMPLETED
        if (done && training in shown) null
        else {
            val running = !done && training != null
            val kind = (entry.current ?: entry.target).kind
            DayEntry.Appointment(entry, running, day == planToday && !rest && !done && !running && kind != SessionKind.EVENT)
        }
    }
    val templates = dueTemplates(routines, activities, day).map { DayEntry.Template(it, day == today && !rest) }
    WeekDay(day, rest, trainings.map { DayEntry.Done(it) } + planned + templates)
}
