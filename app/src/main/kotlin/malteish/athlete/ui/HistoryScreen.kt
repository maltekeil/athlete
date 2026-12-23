package malteish.athlete.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import malteish.athlete.R
import malteish.athlete.plan.Activity
import malteish.athlete.plan.exerciseMs
import malteish.athlete.strength.Catalogue
import malteish.athlete.ui.plan.PlanViewModel
import malteish.athlete.ui.plan.openActivity
import malteish.athlete.ui.strength.StrengthViewModel
import malteish.athlete.ui.strength.catalogueLanguage

/** Every training, or the ones with a movement in them. Each row says what was done. */
@Composable
fun SessionsScreen(
    enduranceOnly: Boolean, app: AppViewModel, navigator: Navigator, plan: PlanViewModel = viewModel(), strength: StrengthViewModel = viewModel(),
) {
    val activities by plan.activities.collectAsStateWithLifecycle()
    val data by strength.data.collectAsStateWithLifecycle()
    val d = data
    val list = activities.orEmpty().filter { !enduranceOnly || it.recordings.isNotEmpty() }.asReversed()
    val catalogue = remember(d?.exercises) { d?.let(strength::catalogue) }
    val today = Instant.ofEpochMilli(app.nowUtcMs()).atZone(ZoneId.systemDefault()).toLocalDate()
    LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when {
            activities == null || catalogue == null -> item { Muted(stringResource(R.string.ux_loading)) }
            list.isEmpty() -> item { Muted(stringResource(R.string.insights_empty)) }
            else -> items(list, key = { it.kind + ":" + it.id }) { TrainingLine(it, catalogue, today, navigator, details = true) }
        }
    }
}

/** One training by what was done in it. [details] adds the time of day, distance and heart rate. */
@Composable
internal fun TrainingLine(a: Activity, catalogue: Catalogue, today: LocalDate, navigator: Navigator, details: Boolean = false) {
    val locale = LocalConfiguration.current.locales[0]
    val zone = runCatching { ZoneId.of(a.timeZone) }.getOrDefault(ZoneId.systemDefault())
    val info = listOfNotNull(
        dayLabel(a.localDate, today) + if (details) ", " + Format.shortTime(a.startUtcMs, zone) else "",
        if (!a.finished) stringResource(R.string.plan_status_running) else a.exerciseMs.takeIf { it > 0 }?.let { minutesText(it) },
        a.distanceM?.takeIf { details && it > 0 }?.let { Format.distanceKm(it, locale) + " km" },
        a.avgHr?.takeIf { details }?.let { "${it.toInt()} bpm" },
        if (a.manual) stringResource(R.string.plan_entered_later) else null,
    )
    NavigationRow(
        a.names(catalogue, catalogueLanguage()).ifEmpty { stringResource(R.string.unified_title) }, info.joinToString(" · "),
        if (a.hasStrength) R.drawable.ic_dumbbell else R.drawable.ic_endurance, titleLines = 3,
    ) { navigator.openActivity(a) }
}
