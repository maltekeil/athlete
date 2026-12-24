package malteish.athlete.ui.plan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import java.time.Instant
import java.time.ZoneId
import malteish.athlete.R
import malteish.athlete.plan.PlanData
import malteish.athlete.plan.PlanInfo
import malteish.athlete.plan.Session
import malteish.athlete.plan.SessionKind
import malteish.athlete.plan.SessionStatus
import malteish.athlete.plan.toProgram
import malteish.athlete.ui.Format
import malteish.athlete.ui.NavigationRow
import malteish.athlete.ui.Navigator
import malteish.athlete.ui.Route

/** Only open appointments whose planned date is today in the plan's own time zone. */
internal fun todayAppointments(d: PlanData, pausedDays: Set<String>, now: Long): List<Pair<PlanInfo, Session>> = d.plans.flatMap { plan ->
    val date = Instant.ofEpochMilli(now).atZone(ZoneId.of(plan.plan.timeZone)).toLocalDate().toString()
    if (date in pausedDays) emptyList() else plan.sessions
        .filter { it.localDate == date && d.sessionStatus(plan.planId, it.key) == SessionStatus.OPEN }
        .map { plan to it }
}

/** How much an appointment is: exercises and sets, or the duration of its programme. */
@Composable
internal fun appointmentDetail(session: Session): String = when (session.kind) {
    SessionKind.STRENGTH -> session.sets.takeIf { it.isNotEmpty() }?.let {
        val exercises = it.map { set -> set.exercise }.distinct().size
        val sets = it.sumOf { set -> set.sets }
        pluralStringResource(R.plurals.summary_exercises, exercises, exercises) + " · " + pluralStringResource(R.plurals.summary_sets, sets, sets)
    }
    else -> session.toProgram()?.let {
        if (it.hasDistance) malteish.athlete.ui.programExtent(it)
        else stringResource(R.string.ux_duration_minutes, Format.duration(it.totalMs))
    }
} ?: kindText(session.kind)

@Composable
internal fun AppointmentRow(plan: PlanInfo, session: Session, navigator: Navigator) {
    val icon = when (session.kind) {
        SessionKind.STRENGTH -> R.drawable.ic_dumbbell
        SessionKind.ENDURANCE, SessionKind.OTHER -> R.drawable.ic_endurance
        SessionKind.EVENT -> R.drawable.ic_plan
    }
    NavigationRow(session.title, appointmentDetail(session), icon, emphasized = true) { navigator.push(Route.PlannedSession(plan.planId, session.key)) }
}
