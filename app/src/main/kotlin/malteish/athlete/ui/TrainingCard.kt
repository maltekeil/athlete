package malteish.athlete.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import malteish.athlete.R
import malteish.athlete.plan.Activity
import malteish.athlete.plan.PlanInfo
import malteish.athlete.plan.Routine
import malteish.athlete.plan.Session
import malteish.athlete.plan.SessionKind
import malteish.athlete.plan.TrainingRow
import malteish.athlete.plan.lastTraining
import malteish.athlete.plan.movement
import malteish.athlete.plan.rows
import malteish.athlete.plan.trainingWeek
import malteish.athlete.recording.Sport
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.effectiveEntries
import malteish.athlete.ui.plan.AppointmentRow
import malteish.athlete.ui.plan.PlanViewModel
import malteish.athlete.ui.plan.dueTemplates
import malteish.athlete.ui.plan.todayAppointments
import malteish.athlete.ui.strength.StrengthViewModel
import malteish.athlete.ui.strength.UnifiedViewModel
import malteish.athlete.ui.strength.catalogueLanguage
import malteish.athlete.ui.strength.SavedRoutine
import malteish.athlete.ui.strength.sourceName

/** What the training card offers, in this order: the plan's session, the dated template, the last training again. */
private sealed interface Offer {
    data class Planned(val plan: PlanInfo, val session: Session) : Offer
    data class Dated(val template: SavedRoutine) : Offer
    data class Again(val activity: Activity) : Offer
}

/** One card for the training that is running or most likely comes next, and the ways to any other one. */
@Composable
fun TrainingSection(
    app: AppViewModel, navigator: Navigator, now: Long, strength: StrengthViewModel = viewModel(),
    unified: UnifiedViewModel = viewModel(), plan: PlanViewModel = viewModel(),
) {
    val data by strength.data.collectAsStateWithLifecycle()
    val live by app.live.collectAsStateWithLifecycle()
    val morning by app.morningLive.collectAsStateWithLifecycle()
    val routines by unified.routines.collectAsStateWithLifecycle()
    val plans by plan.data.collectAsStateWithLifecycle()
    val pausedDays by plan.pausedDays.collectAsStateWithLifecycle()
    val activities by plan.activities.collectAsStateWithLifecycle()
    val d = data ?: return
    val p = plans ?: return
    val all = activities ?: return
    val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
    val catalogue = remember(d.exercises) { strength.catalogue(d) }
    val lang = catalogueLanguage()
    val active = strength.active(d)
    val moving = live.sessionId != null && live.part?.pulseOnly != true
    val running = active != null || moving
    val free = morning.measurementId == null

    val appointments = todayAppointments(p, pausedDays, now)
    // A template already trained today is not offered for the same day again.
    val due = remember(all, routines, today) { dueTemplates(routines, all, today) }
    val planned = appointments.firstOrNull { it.second.kind != SessionKind.EVENT }
    val offer = planned?.let { Offer.Planned(it.first, it.second) } ?: due.firstOrNull()?.let { Offer.Dated(it) }
        ?: remember(all) { lastTraining(all) }?.let { Offer.Again(it) }
    val open = { id: String -> navigator.training(id) }

    if (!moving) {
        Button(
            onClick = { navigator.push(Route.Movement(Sport.RUNNING.name, treadmill = true)) },
            enabled = free && live.sessionId == null, modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.treadmill), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.treadmill_auto), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    MachineReportShortcut(app.machine)
    if (running) {
        val start = active?.startUtcMs ?: live.startUtcMs
        Offered(
            stringResource(R.string.training_running), stringResource(R.string.unified_continue), Format.duration((now - start).coerceAtLeast(0)),
            stringResource(R.string.action_continue), enabled = true,
        ) { navigator.push(if (moving || active == null) Route.Live else Route.Workout(active.id)) }
    } else when (offer) {
        is Offer.Planned -> Offered(
            stringResource(R.string.training_from_plan, offer.plan.plan.name), offer.session.title,
            offer.session.sets.map { catalogue[it.exercise]?.name(lang) ?: it.exercise }.distinct().joinToString(" · "),
            stringResource(R.string.ux_attempt_start), free,
        ) {
            if (offer.session.kind == SessionKind.STRENGTH) plan.startStrength(offer.plan.planId, offer.session.key, open)
            else navigator.push(Route.PlannedSession(offer.plan.planId, offer.session.key))
        }
        is Offer.Dated -> Offered(
            stringResource(R.string.training_from_template), offer.template.routine.name, offer.template.routine.names(catalogue, lang),
            stringResource(R.string.ux_attempt_start), free,
        ) { unified.start(offer.template, open) }
        is Offer.Again -> {
            val like = likeLabel(offer.activity.localDate, today)
            val name = offer.activity.workout?.let { sourceName(it, d, routines) }
            Offered(
                stringResource(R.string.training_last), listOfNotNull(like, name).joinToString(" · "), offer.activity.names(catalogue, lang, untouched = true),
                stringResource(R.string.ux_attempt_start), free,
            ) { unified.repeat(offer.activity, name ?: like, open) }
        }
        null -> Unit
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!running) OutlinedButton(
            onClick = { navigator.push(Route.NewTraining) }, enabled = free, modifier = Modifier.weight(1f).heightIn(min = 52.dp),
        ) { Text(stringResource(R.string.training_new)) }
        OutlinedButton(onClick = { navigator.push(Route.StrengthStart) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
            Text(stringResource(R.string.training_templates))
        }
    }
    OutlinedButton(
        onClick = { navigator.push(Route.ManualEntry) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) { Text(stringResource(R.string.log_activity)) }
    OutlinedButton(onClick = { navigator.push(Route.Tests) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(stringResource(R.string.tests_title))
    }
    val further = appointments.filter { running || it != planned }
    val furtherDated = due.filter { running || offer != Offer.Dated(it) }
    if (further.isNotEmpty() || furtherDated.isNotEmpty()) {
        SectionHeading(stringResource(R.string.ux_today_appointments))
        further.forEach { (info, session) -> AppointmentRow(info, session, navigator) }
        furtherDated.forEach { row ->
            NavigationRow(row.routine.name, row.routine.names(catalogue, lang), R.drawable.ic_plan) { navigator.push(Route.RoutineEdit(row.id)) }
        }
    }
    WeekRow(all, today) { navigator.push(Route.Sessions()) }
}

@Composable
internal fun Routine.names(catalogue: Catalogue, lang: String): String = exercises.map { step ->
    step.exercise?.let { catalogue[it]?.name(lang) ?: it } ?: movementTitle(step.sport.orEmpty())
}.joinToString(" · ")

/** What was done, by name and in order. Empty if nothing was recorded. [untouched] adds the exercises without a set. */
@Composable
internal fun Activity.names(catalogue: Catalogue, lang: String, untouched: Boolean = false): String {
    val done = workout?.effectiveEntries().orEmpty().filter { e -> untouched || e.sets.any { it.counts } }.associateBy { it.entry.id }
    val moves = recordings.associateBy { it.id }
    return rows().mapNotNull { row ->
        when (row) {
            is TrainingRow.Sets -> done[row.entry]?.let { catalogue[it.exerciseRef]?.name(lang) ?: it.exerciseRef }
            is TrainingRow.Moved -> moves[row.session]?.movement?.let { movementTitle(it) }
            is TrainingRow.Planned -> null
        }
    }.joinToString(" · ")
}

@Composable
private fun Offered(origin: String, title: String, content: String, action: String, enabled: Boolean, onStart: () -> Unit) {
    val palette = LocalTheme.current.palette
    TileSurface(shape = MaterialTheme.shapes.extraLarge, accent = palette.strengthTile) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(R.drawable.ic_dumbbell), null,
                    Modifier.size(48.dp).background(palette.strengthAccent.copy(alpha = 0.13f), MaterialTheme.shapes.large).padding(10.dp),
                    tint = palette.strengthAccent,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(origin, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(title, style = MaterialTheme.typography.titleLarge)
                }
            }
            if (content.isNotEmpty()) Text(
                content, style = MaterialTheme.typography.bodyMedium.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 4, overflow = TextOverflow.Ellipsis,
            )
            Button(onClick = onStart, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(action, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** The days trained this week, how often and how long. Nothing to reach. */
@Composable
private fun WeekRow(activities: List<Activity>, today: LocalDate, onOpen: () -> Unit) {
    val week = remember(activities, today) { trainingWeek(activities, today) }
    val locale = LocalConfiguration.current.locales[0]
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).semantics(mergeDescendants = true) { }.padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.training_week) + " · " + pluralStringResource(R.plurals.training_count, week.count, week.count) +
                if (week.count > 0) " · " + stringResource(R.string.training_time, minutesText(week.totalMs)) else "",
            style = MaterialTheme.typography.bodyMedium.tabular(), color = colors.onSurfaceVariant,
        )
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
            for (day in week.days) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    day.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, locale).removeSuffix("."), style = MaterialTheme.typography.labelMedium,
                    color = if (day == today) colors.onSurface else colors.onSurfaceVariant,
                )
                Box(Modifier.size(10.dp).background(if (day in week.trained) colors.primary else colors.surfaceContainerHighest, CircleShape))
            }
        }
    }
}
