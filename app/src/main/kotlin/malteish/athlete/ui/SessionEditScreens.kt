package malteish.athlete.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import malteish.athlete.R
import malteish.athlete.data.ManualSession
import malteish.athlete.data.SessionDao
import malteish.athlete.data.SessionEditing
import malteish.athlete.data.SessionEntity
import malteish.athlete.data.toCorrection
import malteish.athlete.plan.movementSport
import malteish.athlete.plan.ownActivity
import malteish.athlete.recording.CorrectionField
import malteish.athlete.recording.CorrectionLayer
import malteish.athlete.recording.RecordingEngine
import malteish.athlete.recording.SessionSummaries
import malteish.athlete.recording.Sport
import malteish.athlete.ui.strength.ExercisePicker
import malteish.athlete.ui.strength.StrengthViewModel
import malteish.athlete.ui.strength.catalogueLanguage

/** Lets screens deep in the tree navigate without passing the navigator through every signature. */
val LocalNavigator = compositionLocalOf<Navigator?> { null }

@HiltViewModel
class ManualEntryViewModel @Inject constructor(
    private val editing: SessionEditing,
    private val engine: RecordingEngine,
) : ViewModel() {
    fun now(): Long = engine.clock.nowUtcMs()

    suspend fun overlapping(entry: ManualSession): List<SessionEntity> = withContext(Dispatchers.IO) {
        entry.startUtcMs?.let { start -> entry.endUtcMs?.let { editing.overlapping(start, it) } }.orEmpty()
    }

    suspend fun save(entry: ManualSession): String = withContext(Dispatchers.IO) { editing.createManual(entry, now()) }
}

@HiltViewModel
class SessionEditViewModel @Inject constructor(
    private val editing: SessionEditing,
    private val dao: SessionDao,
    private val summaries: SessionSummaries,
    private val engine: RecordingEngine,
) : ViewModel() {
    private val id = MutableStateFlow<String?>(null)
    private val _recordedDistanceM = MutableStateFlow<Double?>(null)

    /** Distance from GPS or a training machine, before any correction. */
    val recordedDistanceM: StateFlow<Double?> = _recordedDistanceM.asStateFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val session: StateFlow<SessionEntity?> = id.filterNotNull().flatMapLatest { dao.observeSession(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val layer: StateFlow<CorrectionLayer?> = id.filterNotNull()
        .flatMapLatest { dao.observeCorrections(it) }
        .map { rows -> CorrectionLayer(rows.mapNotNull { it.toCorrection() }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun load(sessionId: String) {
        if (id.value == sessionId) return
        id.value = sessionId
        viewModelScope.launch(Dispatchers.IO) {
            _recordedDistanceM.value = runCatching { summaries.details(sessionId, engine.clock.nowUtcMs())?.recordedDistanceM }.getOrNull()
        }
    }

    fun correct(field: CorrectionField, storedValue: String?) {
        val sessionId = id.value ?: return
        viewModelScope.launch(Dispatchers.IO) { editing.correct(sessionId, field, storedValue, engine.clock.nowUtcMs()) }
    }

    fun revoke(correctionId: String) {
        val sessionId = id.value ?: return
        viewModelScope.launch(Dispatchers.IO) { editing.revoke(sessionId, correctionId, engine.clock.nowUtcMs()) }
    }
}

/** Enter a past session without sensor data (spec 3.3). Overlapping sessions are shown before saving. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualEntryScreen(onSaved: (String) -> Unit, onWorkoutSaved: (String) -> Unit) {
    val vm: ManualEntryViewModel = viewModel()
    val scope = rememberCoroutineScope()
    val zone = ZoneId.systemDefault()
    val now = vm.now()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()

    val favorites = quickFavorites()
    var movement by rememberSaveable { mutableStateOf(Sport.WALKING.name) }
    val strength: StrengthViewModel = viewModel()
    val data by strength.data.collectAsStateWithLifecycle()
    val catalogue = remember(data?.exercises) { strength.catalogue(data) }
    val language = catalogueLanguage()
    // The manual session format stores sports and custom activities, without a machine subtype.
    val sports = remember { Sport.entries.map { it.name } }
    var picking by rememberSaveable { mutableStateOf(false) }
    var exerciseRef by rememberSaveable { mutableStateOf<String?>(null) }
    val sets = exerciseRef != null
    fun chooseMovement(key: String) {
        movement = key
        exerciseRef = null
        picking = false
    }
    var editing by rememberSaveable { mutableStateOf(false) }
    val types = LocalActivityTypes.current
    var outdoor by rememberSaveable { mutableStateOf(true) }
    var dateEpochDay by rememberSaveable { mutableStateOf(today.toEpochDay()) }
    var timeKnown by rememberSaveable { mutableStateOf(false) }
    var minuteOfDay by rememberSaveable {
        mutableStateOf(Instant.ofEpochMilli(now).atZone(zone).toLocalTime().let { it.hour * 60 + it.minute }.let { (it - 60).coerceAtLeast(0) })
    }
    var durationMin by rememberSaveable { mutableStateOf("") }
    var distanceKm by rememberSaveable { mutableStateOf("") }
    var rpe by rememberSaveable { mutableStateOf<Int?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var pickTime by rememberSaveable { mutableStateOf(false) }
    var duplicates by remember { mutableStateOf<List<String>?>(null) }
    var saving by remember { mutableStateOf(false) }

    val date = LocalDate.ofEpochDay(dateEpochDay)
    val time = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
    val distanceStored = distanceKm.trim().takeIf { it.isNotEmpty() }?.let { km ->
        km.replace(',', '.').toDoubleOrNull()?.let { CorrectionField.DISTANCE_M.validate((it * 1000).toString()) }
    }
    val distanceInvalid = distanceKm.isNotBlank() && distanceStored == null
    // Without a duration only the day is stored: a start alone would look like a measured time.
    val durationKnown = durationMin.isNotBlank()
    val minutes = durationMin.trim().toLongOrNull()?.takeIf { it in 1L..1440L }
    val entry = if (durationKnown && minutes == null) null else ManualSession(
        sport = movementSport(movement), outdoor = outdoor, date = date, startTime = time.takeIf { (sets || timeKnown) && durationKnown },
        durationMs = minutes?.let { it * 60_000 }, zone = zone, distanceM = distanceStored, rpe = rpe?.toString(),
        note = CorrectionField.NOTE.validate(note)?.takeIf { it.isNotEmpty() }, activity = ownActivity(movement),
    )
    val problem = if (entry == null) ManualSession.Problem.DURATION else entry.problem(now)

    fun save(e: ManualSession) {
        saving = true
        scope.launch {
            val id = runCatching { vm.save(e) }.getOrNull()
            saving = false
            if (id != null) onSaved(id)
        }
    }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(stringResource(R.string.manual_what)) {
            OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.log_all))
            }
            val pins = favorites.keys.filter { it in sports || it == BIKE_PRESET || it in types || catalogue[it]?.archived == false }
            val selected = exerciseRef ?: movement
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (pins + selected).distinct().forEach { key ->
                    val exercise = catalogue[key]
                    val name = exercise?.name(language) ?: if (key == BIKE_PRESET) BIKE_NAME else movementTitle(key)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ChoiceChip(selected = selected == key, onClick = {
                            if (exercise != null) exerciseRef = key else favorites.select(key, ::chooseMovement)
                        }, label = { Text(name) })
                        favorites.Star(key, name)
                    }
                }
            }
            if (!sets) {
                if (movement in types) TextButton(onClick = { editing = true }) { Text(stringResource(R.string.activity_edit)) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip(selected = outdoor, onClick = { outdoor = true }, label = { Text(stringResource(R.string.env_outdoor)) })
                    ChoiceChip(selected = !outdoor, onClick = { outdoor = false }, label = { Text(stringResource(R.string.env_indoor)) })
                }
            }
        }
        SectionCard(stringResource(R.string.manual_when)) {
            val locale = LocalConfiguration.current.locales[0]
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickDate = true }) {
                    Text(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(date))
                }
                if (sets || (timeKnown && durationKnown)) OutlinedButton(onClick = { pickTime = true }) {
                    Text(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(time))
                }
            }
            if (!sets && durationKnown) ChoiceChip(selected = !timeKnown, onClick = { timeKnown = !timeKnown }, label = { Text(stringResource(R.string.manual_time_unknown)) })
            NumberField(stringResource(R.string.manual_duration_min), durationMin, Modifier.fillMaxWidth()) { durationMin = it }
            if (!sets) NumberField(stringResource(R.string.log_distance), distanceKm, Modifier.fillMaxWidth(), decimal = true) { distanceKm = it }
            if (!sets && distanceInvalid) Text(stringResource(R.string.edit_distance_invalid), color = MaterialTheme.colorScheme.error)
            if (sets) Muted(stringResource(R.string.log_sets_hint))
            else if (!durationKnown) Muted(stringResource(R.string.manual_no_duration))
            when (problem) {
                ManualSession.Problem.DURATION -> Text(stringResource(R.string.manual_problem_duration), color = MaterialTheme.colorScheme.error)
                ManualSession.Problem.IN_FUTURE -> Text(stringResource(R.string.manual_problem_future), color = MaterialTheme.colorScheme.error)
                null -> Unit
            }
        }
        if (!sets) Disclosure(stringResource(R.string.manual_optional), summary = if (distanceInvalid) stringResource(R.string.edit_distance_invalid) else null) {
            Text(stringResource(R.string.edit_rpe), style = MaterialTheme.typography.titleSmall)
            RpeChooser(rpe) { rpe = it }
            OutlinedTextField(
                value = note, onValueChange = { note = it.take(CorrectionField.MAX_NOTE_LENGTH) },
                label = { Text(stringResource(R.string.edit_note)) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp).then(rememberKeepAboveKeyboard(below = 88.dp)),
            )
        }
        Button(
            enabled = entry != null && problem == null && !saving &&
                (if (sets) minutes != null && exerciseRef?.let { catalogue[it] } != null else !distanceInvalid),
            onClick = {
                val e = entry ?: return@Button
                val first = exerciseRef
                if (first != null) {
                    val duration = minutes?.toInt() ?: return@Button
                    saving = true
                    strength.createManual(date, time, duration, first, onWorkoutSaved)
                    return@Button
                }
                scope.launch {
                    val overlap = vm.overlapping(e)
                    if (overlap.isEmpty()) save(e) else duplicates = overlap.map { s -> describe(s) }
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) { Text(stringResource(if (sets) R.string.log_sets else R.string.action_save)) }
        if (!sets) Muted(stringResource(R.string.manual_explain))
    }

    if (picking) ExercisePicker(
        catalogue, onDismiss = { picking = false },
        onPick = { exerciseRef = it.ref; picking = false },
        onCreate = { strength.saveExercise(it) }, createdUtcMs = strength::createdNow,
        onMove = ::chooseMovement, movementKeys = sports, title = stringResource(R.string.log_all),
    )
    if (editing) ActivityTypeDialog(types[movement], onDismiss = { editing = false }) {
        movement = it
        editing = false
    }
    if (pickDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { dateEpochDay = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() }
                    pickDate = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(state) }
    }
    if (pickTime) {
        val state = rememberTimePickerState(initialHour = time.hour, initialMinute = time.minute)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            confirmButton = {
                TextButton(onClick = {
                    minuteOfDay = state.hour * 60 + state.minute
                    pickTime = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text(stringResource(R.string.action_cancel)) } },
            text = { TimePicker(state) },
        )
    }
    duplicates?.let { list ->
        AlertDialog(
            onDismissRequest = { duplicates = null },
            title = { Text(stringResource(R.string.manual_duplicate_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.manual_duplicate_text))
                    list.forEach { Muted(it) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    duplicates = null
                    entry?.let(::save)
                }) { Text(stringResource(R.string.manual_duplicate_save_anyway)) }
            },
            dismissButton = { TextButton(onClick = { duplicates = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

private fun describe(s: SessionEntity): String {
    val zone = runCatching { ZoneId.of(s.timeZone) }.getOrDefault(ZoneId.systemDefault())
    val end = s.endUtcMs ?: s.lastPersistedUtcMs
    return Format.dateTime(s.startUtcMs, zone) + (end?.let { " – " + Format.time(it, zone) } ?: "") + " · " + s.sport.lowercase(Locale.ROOT)
}

/** Exertion 0–10 with labelled anchors (spec 3.1); every value is a labelled radio row, no colour needed. */
@Composable
fun RpeChooser(selected: Int?, onSelect: (Int?) -> Unit) {
    Column {
        (0..10).forEach { v ->
            val anchor = rpeAnchor(v)
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(selected = selected == v, role = Role.RadioButton) { onSelect(if (selected == v) null else v) }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = selected == v, onClick = null)
                Text("$v" + (anchor?.let { "  " + stringResource(it) } ?: ""), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** Anchors of the category-ratio scale 0–10. */
fun rpeAnchor(v: Int): Int? = when (v) {
    0 -> R.string.rpe_0
    1 -> R.string.rpe_1
    2 -> R.string.rpe_2
    3 -> R.string.rpe_3
    5 -> R.string.rpe_5
    7 -> R.string.rpe_7
    10 -> R.string.rpe_10
    else -> null
}

/**
 * Exertion, note and distance after a session, and corrections later (spec 3.1, 3.3). Every change is a new row in
 * the correction layer; the history below shows all of them and lets the one in force be taken back.
 */
@Composable
fun SessionEditScreen(sessionId: String) {
    val vm: SessionEditViewModel = viewModel(key = "edit-$sessionId")
    LaunchedEffect(sessionId) { vm.load(sessionId) }
    val session by vm.session.collectAsStateWithLifecycle()
    val layer by vm.layer.collectAsStateWithLifecycle()
    val recordedM by vm.recordedDistanceM.collectAsStateWithLifecycle()
    val s = session
    val l = layer
    if (s == null || l == null) {
        Column(Modifier.padding(16.dp)) { Muted("…") }
        return
    }
    val locale = LocalConfiguration.current.locales[0]
    val zone = runCatching { ZoneId.of(s.timeZone) }.getOrDefault(ZoneId.systemDefault())

    val training: malteish.athlete.ui.strength.UnifiedViewModel = viewModel()
    val log by training.log.collectAsStateWithLifecycle()
    val child = log.parts.any { it.sessionId == sessionId }
    val wattValue = l.active(CorrectionField.POWER_W)?.value.orEmpty()
    val speedValue = l.active(CorrectionField.SPEED_KMH)?.value.orEmpty()
    var watt by rememberSaveable(wattValue) { mutableStateOf(wattValue) }
    var speed by rememberSaveable(speedValue) { mutableStateOf(speedValue) }
    val powerStored = CorrectionField.POWER_W.validate(watt)
    val speedStored = CorrectionField.SPEED_KMH.validate(speed)
    val invalidEquipment = (watt.isNotBlank() && powerStored == null) || (speed.isNotBlank() && speedStored == null)
    var rpe by rememberSaveable(l.rpe()) { mutableStateOf(l.rpe()) }
    var note by rememberSaveable(l.note()) { mutableStateOf(l.note().orEmpty()) }
    val currentKm = l.distanceM(recordedM)?.let { String.format(locale, "%.2f", it / 1000) }.orEmpty()
    var distanceKm by rememberSaveable(currentKm) { mutableStateOf(currentKm) }

    val storedDistance = distanceKm.trim().replace(',', '.').toDoubleOrNull()?.let { CorrectionField.DISTANCE_M.validate((it * 1000).toString()) }
    val invalidDistance = distanceKm.isNotBlank() && storedDistance == null
    val hasChanges = watt != wattValue || speed != speedValue || rpe != l.rpe() || note.trim() != l.note().orEmpty() || (storedDistance != null && distanceKm != currentKm)
    val navigator = LocalNavigator.current
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "${sportTitle(s.sport, s.activity)} · ${if (s.untimedDurationMs != null) s.localDate else Format.dateTime(s.startUtcMs, zone)}",
                style = MaterialTheme.typography.titleMedium,
            )

            if (child && !s.outdoor) {
                NumberField(stringResource(R.string.unified_speed), speed, Modifier.fillMaxWidth(), decimal = true) { speed = it }
                NumberField(stringResource(R.string.unified_watts), watt, Modifier.fillMaxWidth(), decimal = true) { watt = it }
                if (invalidEquipment) Text(stringResource(R.string.unified_invalid), color = MaterialTheme.colorScheme.error)
            }
            if (!child) Disclosure(stringResource(R.string.edit_rpe), summary = rpe?.let { "$it / 10" }, initiallyExpanded = true) {
                RpeChooser(rpe) { rpe = it }
                Button(enabled = rpe != l.rpe(), onClick = { vm.correct(CorrectionField.RPE, rpe?.toString()) }) {
                    Text(stringResource(R.string.action_save))
                }
            }
            Disclosure(stringResource(R.string.edit_note), summary = note.takeIf { it.isNotBlank() }, icon = R.drawable.ic_note) {
                OutlinedTextField(
                    value = note, onValueChange = { note = it.take(CorrectionField.MAX_NOTE_LENGTH) },
                    label = { Text(stringResource(R.string.edit_note)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp).then(rememberKeepAboveKeyboard(below = 64.dp)),
                )
                Button(enabled = note.trim() != l.note().orEmpty(), onClick = { vm.correct(CorrectionField.NOTE, CorrectionField.NOTE.validate(note)) }) {
                    Text(stringResource(R.string.action_save))
                }
            }
            Disclosure(stringResource(R.string.edit_distance), initiallyExpanded = child, summary = currentKm.takeIf { it.isNotBlank() }?.let { "$it km" }) {
                recordedM?.let {
                    val label = if (s.outdoor) R.string.edit_distance_recorded else R.string.machine_distance
                    val origin = if (s.outdoor) R.string.origin_calculated_gps else R.string.machine_origin
                    MetricRow(stringResource(label), Format.distanceKm(it, locale) + " km", stringResource(origin))
                }
                NumberField(stringResource(R.string.edit_distance_km), distanceKm, Modifier.fillMaxWidth(), decimal = true) { distanceKm = it }
                if (invalidDistance) Text(stringResource(R.string.edit_distance_invalid), color = MaterialTheme.colorScheme.error)
                Button(enabled = storedDistance != null && distanceKm != currentKm, onClick = { vm.correct(CorrectionField.DISTANCE_M, storedDistance) }) {
                    Text(stringResource(R.string.action_save))
                }
            }
            Disclosure(stringResource(R.string.edit_history)) {
                Muted(stringResource(R.string.edit_explain))
                if (l.history.isEmpty()) Muted(stringResource(R.string.edit_history_empty))
                l.history.asReversed().forEach { c ->
                    HorizontalDivider()
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text("${stringResource(fieldLabel(c.field))}: ${displayValue(c.field, c.value, locale)}", style = MaterialTheme.typography.bodyMedium)
                        Muted(stringResource(R.string.edit_history_at, Format.dateTime(c.createdUtcMs)))
                        when {
                            c.revokedUtcMs != null -> Muted(stringResource(R.string.edit_history_revoked, Format.dateTime(c.revokedUtcMs!!)))
                            c.field == CorrectionField.RECORDED_DISTANCE_M -> Muted(stringResource(R.string.edit_history_recorded_kept))
                            l.active(c.field)?.id == c.id -> TextButton(onClick = { vm.revoke(c.id) }) { Text(stringResource(R.string.action_revoke)) }
                            else -> Muted(stringResource(R.string.edit_history_replaced))
                        }
                    }
                }
            }
        }
        if (navigator != null) Surface(color = MaterialTheme.colorScheme.background) {
            Button(
                enabled = !invalidDistance && !invalidEquipment,
                onClick = {
                    if (watt != wattValue) vm.correct(CorrectionField.POWER_W, powerStored)
                    if (speed != speedValue) vm.correct(CorrectionField.SPEED_KMH, speedStored)
                    if (rpe != l.rpe()) vm.correct(CorrectionField.RPE, rpe?.toString())
                    if (note.trim() != l.note().orEmpty()) vm.correct(CorrectionField.NOTE, CorrectionField.NOTE.validate(note))
                    if (storedDistance != null && distanceKm != currentKm) vm.correct(CorrectionField.DISTANCE_M, storedDistance)
                    navigator.back()
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 54.dp),
            ) { Text(stringResource(if (hasChanges) R.string.ux_save_and_done else R.string.ux_done)) }
        }
    }
}

private fun fieldLabel(f: CorrectionField): Int = when (f) {
    CorrectionField.DISTANCE_M -> R.string.edit_distance
    CorrectionField.SPEED_KMH -> R.string.unified_speed
    CorrectionField.POWER_W -> R.string.unified_watts
    CorrectionField.RPE -> R.string.edit_rpe
    CorrectionField.NOTE -> R.string.edit_note
    CorrectionField.RECORDED_DISTANCE_M -> R.string.edit_recorded_distance
}

private fun displayValue(f: CorrectionField, value: String?, locale: Locale): String = when {
    value == null -> "–"
    f == CorrectionField.DISTANCE_M || f == CorrectionField.RECORDED_DISTANCE_M -> value.toDoubleOrNull()?.let { Format.distanceKm(it, locale) + " km" } ?: value
    f == CorrectionField.NOTE -> "„" + value.take(80) + (if (value.length > 80) "…" else "") + "“"
    else -> value
}

/**
 * Values entered or corrected after the session (exertion, note, corrected distance), shown on the session page
 * with the way to change them. Kept apart from the figures so the measured values stay as measured.
 */
@Composable
fun SessionEntriesCard(sessionId: String, child: Boolean, activeMs: Long, machineDistanceM: Double?) {
    val vm: SessionEditViewModel = viewModel(key = "edit-$sessionId")
    LaunchedEffect(sessionId) { vm.load(sessionId) }
    val layer by vm.layer.collectAsStateWithLifecycle()
    val session by vm.session.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    val locale = LocalConfiguration.current.locales[0]
    val l = layer ?: return
    SectionCard(stringResource(R.string.edit_card_title)) {
        if (session?.manual == true) Muted(stringResource(R.string.edit_manual_origin))
        if (child) {
            l.active(CorrectionField.POWER_W)?.value?.let { MetricRow(stringResource(R.string.unified_watts), it) }
            l.active(CorrectionField.SPEED_KMH)?.value?.let { MetricRow(stringResource(R.string.unified_speed), it) }
            val distance = l.movementDistanceM(machineDistanceM, activeMs)
            if (distance != null && distance > 0 && activeMs > 0) {
                if (machineDistanceM == null && l.active(CorrectionField.DISTANCE_M) == null) {
                    MetricRow(stringResource(R.string.edit_distance), Format.distanceKm(distance, locale) + " km", stringResource(R.string.origin_calculated))
                }
                MetricRow(stringResource(R.string.metric_avg_pace), Format.pace(activeMs / distance) + " min/km", stringResource(R.string.origin_calculated))
            }
        }
        if (!child) MetricRow(stringResource(R.string.edit_rpe), l.rpe()?.let { v -> v.toString() + (rpeAnchor(v)?.let { " (" + stringResource(it) + ")" } ?: "") } ?: "–")
        l.active(CorrectionField.DISTANCE_M)?.let { c ->
            MetricRow(stringResource(R.string.edit_distance), displayValue(CorrectionField.DISTANCE_M, c.value, locale), stringResource(R.string.origin_entered))
        }
        l.note()?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        if (navigator != null) {
            OutlinedButton(onClick = { navigator.push(Route.EditSession(sessionId)) }) { Text(stringResource(R.string.action_edit_entries)) }
        }
    }
}
