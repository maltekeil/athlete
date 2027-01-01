package malteish.athlete.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import malteish.athlete.R
import malteish.athlete.plan.Activity
import malteish.athlete.plan.MOVEMENTS
import malteish.athlete.plan.exerciseMs
import malteish.athlete.strength.Catalogue
import malteish.athlete.training.DayEntry
import malteish.athlete.ui.morning.MorningViewModel
import malteish.athlete.ui.plan.PlanViewModel
import malteish.athlete.ui.plan.dateText
import malteish.athlete.ui.plan.openActivity
import malteish.athlete.ui.strength.StrengthViewModel
import malteish.athlete.ui.strength.UnifiedViewModel
import malteish.athlete.ui.strength.catalogueLanguage
import malteish.athlete.ui.training.DaysViewModel

/** Every training, or the ones with a movement in them. Search lives in the same list. */
@Composable
fun SessionsScreen(
    enduranceOnly: Boolean, app: AppViewModel, navigator: Navigator, plan: PlanViewModel = viewModel(), strength: StrengthViewModel = viewModel(),
) {
    val activities by plan.activities.collectAsStateWithLifecycle()
    val data by strength.data.collectAsStateWithLifecycle()
    val d = data
    val list = remember(activities, enduranceOnly) {
        activities.orEmpty().filter { !enduranceOnly || it.recordings.isNotEmpty() }.asReversed()
    }
    val catalogue = remember(d?.exercises) { d?.let(strength::catalogue) }
    val today = Instant.ofEpochMilli(app.nowUtcMs()).atZone(ZoneId.systemDefault()).toLocalDate()
    var query by rememberSaveable { mutableStateOf("") }
    val terms = remember(query) { searchTerms(query) }
    val searching = terms.isNotEmpty()
    val general = searching && !enduranceOnly
    val hidden = LocalHrvHidden.current
    // Permission to include morning notes is local to this search and is never saved or restored.
    var morning by remember(general, hidden) { mutableStateOf(false) }
    val includeMorning = general && !hidden && morning
    val daysVm = if (general) viewModel<DaysViewModel>() else null
    val days = daysVm?.days?.collectAsStateWithLifecycle()?.value
    val mornings = if (includeMorning) viewModel<MorningViewModel>().list.collectAsStateWithLifecycle().value else null
    val routines = if (searching) viewModel<UnifiedViewModel>().routines.collectAsStateWithLifecycle().value else emptyList()
    val templates = d?.templates.orEmpty()
    val language = catalogueLanguage()
    val movements = MOVEMENTS.associateWith { stringResource(movementName(it)) } + LocalActivityTypes.current.mapValues { it.value.name }
    val ready = activities != null && catalogue != null && (!general || days != null) && (!includeMorning || mornings != null)
    // Drop old snippets immediately, including when a source becomes hidden, is edited or is deleted.
    val results = remember(terms, list, catalogue, language, movements, days, mornings, includeMorning, templates, routines, ready) {
        mutableStateOf<List<HistoryHit>?>(null)
    }
    if (searching && ready) LaunchedEffect(results) {
        delay(120)
        results.value = withContext(Dispatchers.Default) {
            searchHistory(terms, list, catalogue, language, movements, days.orEmpty(), mornings.orEmpty(), includeMorning, templates, routines)
        }
    }
    var order by rememberSaveable { mutableStateOf(ListOrder.NEWEST) }
    val oldestFirst = order == ListOrder.OLDEST
    val matches = results.value?.let { if (oldestFirst) it.asReversed() else it }
    var openDay by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    val state = rememberLazyListState()
    val focus = LocalFocusManager.current
    LazyColumn(state = state, contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item("search") {
            val clear = stringResource(R.string.history_clear)
            OutlinedTextField(
                query, { query = it.take(256); state.requestScrollToItem(0) },
                Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(stringResource(R.string.action_search)) },
                supportingText = if (searching) null else ({
                    Text(stringResource(if (enduranceOnly) R.string.history_search_endurance else R.string.history_search))
                }),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                trailingIcon = if (query.isEmpty()) null else ({
                    IconButton(onClick = { query = ""; state.requestScrollToItem(0) }) {
                        Text("×", Modifier.clearAndSetSemantics { contentDescription = clear }, style = MaterialTheme.typography.headlineSmall)
                    }
                }),
            )
        }
        item("order") {
            SortMenu(order, listOf(ListOrder.NEWEST, ListOrder.OLDEST)) { order = it; state.requestScrollToItem(0) }
        }
        if (general) item("sources") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (hidden) Muted(stringResource(R.string.history_morning_hidden))
                    else ChoiceChip(morning, { morning = !morning }, { Text(stringResource(R.string.history_morning)) })
                }
                HrvEye()
            }
        }
        when {
            !ready || (searching && matches == null) -> item { Muted(stringResource(R.string.ux_loading)) }
            searching && matches != null -> {
                item("count") {
                    Text(
                        if (matches.isEmpty()) stringResource(R.string.history_no_results)
                        else pluralStringResource(R.plurals.history_matches, matches.size, matches.size),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium,
                    )
                }
                items(matches, key = { it.key }) { hit ->
                    HistoryResult(hit, terms) {
                        focus.clearFocus()
                        if (hit.route != null) navigator.push(hit.route) else openDay = hit.date
                    }
                }
            }
            list.isEmpty() -> item { Muted(stringResource(R.string.insights_empty)) }
            else -> items(if (oldestFirst) list.asReversed() else list, key = { it.kind + ":" + it.id }) { TrainingLine(it, catalogue, today, navigator, details = true) }
        }
    }
    if (openDay != null && daysVm != null) days?.firstOrNull { it.date == openDay }?.let {
        DayNoteDialog(it, daysVm) { openDay = null }
    }
}

@Composable
private fun HistoryResult(hit: HistoryHit, terms: List<String>, onOpen: () -> Unit) {
    val source = stringResource(when (hit.source) {
        HistorySource.TRAINING -> if (hit.snippet == null) R.string.unified_title else R.string.strength_workout_note
        HistorySource.EXERCISE -> R.string.history_exercise
        HistorySource.MOVEMENT -> R.string.history_movement
        HistorySource.DAY -> R.string.history_day
        HistorySource.MORNING -> R.string.morning_title
    })
    val time = hit.startMs?.let { Format.shortTime(it, runCatching { ZoneId.of(hit.zone) }.getOrDefault(ZoneId.systemDefault())) }
    val highlight = SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
    fun highlighted(text: String) = buildAnnotatedString {
        append(text)
        for (term in terms) {
            var start = text.indexOf(term, ignoreCase = true)
            while (start >= 0) {
                addStyle(highlight, start, start + term.length)
                start = text.indexOf(term, start + term.length, ignoreCase = true)
            }
        }
    }
    TileSurface {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).heightIn(min = 56.dp).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Muted(listOfNotNull(dateText(hit.date), time).joinToString(" · "))
                Text(highlighted(listOfNotNull(source, hit.name).joinToString(" · ")), style = MaterialTheme.typography.titleMedium)
                hit.snippet?.let { Text(highlighted(it), style = MaterialTheme.typography.bodyLarge) }
            }
            Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(20.dp))
        }
    }
}

/** Open the matching day itself, including entries older than the recent-days list. Keep its pause marker intact. */
@Composable
private fun DayNoteDialog(day: DayEntry, vm: DaysViewModel, dismiss: () -> Unit) {
    var draft by rememberSaveable(day.date) { mutableStateOf(day.note.orEmpty()) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(dateText(day.date)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    draft, { draft = it.take(2_000) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.history_day)) },
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = draft.trim() != day.note.orEmpty(),
                onClick = { vm.setDay(day.date, day.pause, draft); dismiss() },
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** One training by what was done in it. [details] adds the time of day, distance and heart rate. */
@Composable
internal fun TrainingLine(a: Activity, catalogue: Catalogue, today: LocalDate, navigator: Navigator, details: Boolean = false) {
    val locale = LocalConfiguration.current.locales[0]
    val zone = runCatching { ZoneId.of(a.timeZone) }.getOrDefault(ZoneId.systemDefault())
    val info = listOfNotNull(
        dayLabel(a.localDate, today) + if (details && a.startKnown) ", " + Format.shortTime(a.startUtcMs, zone) else "",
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
