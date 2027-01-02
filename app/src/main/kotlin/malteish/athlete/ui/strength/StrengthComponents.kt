package malteish.athlete.ui.strength

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.text.DecimalFormatSymbols
import java.util.Locale
import malteish.athlete.R
import malteish.athlete.plan.MeasurementProfile
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.EffectiveEntry
import malteish.athlete.strength.EffectiveSet
import malteish.athlete.strength.Exercise
import malteish.athlete.strength.ExerciseCategory
import malteish.athlete.strength.LastTime
import malteish.athlete.strength.LoadConvention
import malteish.athlete.strength.Muscle
import malteish.athlete.strength.SetFlags
import malteish.athlete.strength.SetValues
import malteish.athlete.strength.TemplateItem
import malteish.athlete.strength.allowedFields
import malteish.athlete.strength.allowsNegativeLoad
import malteish.athlete.strength.formatMilli
import malteish.athlete.strength.formatRir
import malteish.athlete.strength.isAddedLoad
import malteish.athlete.strength.loadUnit
import malteish.athlete.strength.newLocalRef
import malteish.athlete.strength.normaliseRir
import malteish.athlete.strength.ownInstruction
import malteish.athlete.strength.parseMilli
import malteish.athlete.strength.prefill
import malteish.athlete.strength.problem
import malteish.athlete.ui.ChoiceChip
import malteish.athlete.ui.Disclosure
import malteish.athlete.ui.Muted
import malteish.athlete.ui.rememberKeepAboveKeyboard
import malteish.athlete.ui.tabular

/** Language tag for catalogue texts: German if the app shows German, else English. */
@Composable
fun catalogueLanguage(): String = if (LocalConfiguration.current.locales[0].language == "de") "de" else "en"

@Composable
fun locale(): Locale = LocalConfiguration.current.locales[0]

/** A decimal in the display locale, e.g. "42,5" in German (spec 3.3: display localised, storage uniform). */
fun decimal(milli: Long, locale: Locale): String {
    // Only a comma or a point, the two separators parseMilli reads back (e.g. not the Arabic '٫').
    val sep = if (DecimalFormatSymbols.getInstance(locale).decimalSeparator == ',') ',' else '.'
    return formatMilli(milli).replace('.', sep)
}

fun unitLabel(profile: MeasurementProfile, levelText: String): String = when (loadUnit(profile)) {
    "kg" -> "kg"
    null -> ""
    else -> levelText
}

/** A load as it is read aloud: "60 kg", "+10 kg" on top of the body weight, "Stufe 7" on a machine. */
@Composable
fun loadText(milli: Long, profile: MeasurementProfile): String = loadText(milli, profile, locale(), stringResource(R.string.strength_unit_level))

private fun loadText(milli: Long, profile: MeasurementProfile, locale: Locale, level: String): String {
    val value = decimal(milli, locale)
    return when {
        profile == MeasurementProfile.MACHINE_LEVEL -> "$level $value"
        isAddedLoad(profile) && milli > 0 -> "+$value kg"
        else -> "$value kg"
    }
}

/** A text resource with its arguments; a plural takes its quantity from the first one. */
internal typealias Texts = (id: Int, args: Array<Any>) -> String

/** What a template asks for, e.g. "5 × 6 mit 32,5 kg", "3 × 0:40 min" or just "3 Sätze". */
@Composable
internal fun targetText(item: TemplateItem, exercise: Exercise): String {
    val resources = LocalResources.current
    return targetText(item, exercise, locale()) { id, args ->
        if (id == R.plurals.target_attempts || id == R.plurals.summary_sets) resources.getQuantityString(id, args.first() as Int, *args) else resources.getString(id, *args)
    }
}

internal fun targetText(item: TemplateItem, exercise: Exercise, locale: Locale, text: Texts): String {
    val v = item.values
    val measures = listOfNotNull(
        v.reps?.let { if (exercise.profile == MeasurementProfile.ATTEMPTS_TIME) text(R.plurals.target_attempts, arrayOf(it)) else it.toString() },
        v.distanceM?.let { "$it m" },
        v.durationS?.let { malteish.athlete.ui.Format.duration(it * 1000L) + if (it < 3600) " min" else " h" },
    ).joinToString(" · ")
    val sets = if (measures.isEmpty()) text(R.plurals.summary_sets, arrayOf(item.sets)) else "${item.sets} × $measures"
    val load = v.loadMilli?.let { loadText(it, exercise.profile, locale, text(R.string.strength_unit_level, emptyArray())) } ?: return sets
    val side = exercise.loadConvention == LoadConvention.PER_SIDE && loadUnit(exercise.profile) == "kg"
    return text(R.string.target_with_load, arrayOf(sets, if (side) text(R.string.target_per_side, arrayOf(load)) else load))
}

@Composable
fun setText(values: SetValues, profile: MeasurementProfile): String = setsText(listOf(values), profile)

/** Sets in order with a repeated load named once: "60 kg × 8, 8, 7; 50 kg × 10", "+10 kg × 0:30, 0:25". */
@Composable
fun setsText(sets: List<SetValues>, profile: MeasurementProfile): String {
    val parts = mutableListOf<Pair<Long?, MutableList<SetValues>>>()
    for (set in sets) {
        if (parts.isEmpty() || parts.last().first != set.loadMilli) parts += set.loadMilli to mutableListOf()
        parts.last().second += set
    }
    return parts.map { (loadMilli, group) ->
        val onlyReps = group.all { it.reps != null && it.durationS == null && it.distanceM == null }
        val load = loadMilli?.let { loadText(it, profile) }
        val attempts = profile == MeasurementProfile.ATTEMPTS_TIME
        if (onlyReps && !attempts) {
            val reps = group.joinToString { it.reps.toString() }
            if (load != null) "$load × $reps" else stringResource(R.string.strength_reps_list, reps)
        } else {
            val measures = group.map { v ->
                listOfNotNull(
                    v.reps?.let { stringResource(if (attempts) R.string.strength_attempts_value else R.string.strength_reps_value, it) },
                    v.durationS?.let { malteish.athlete.ui.Format.duration(it * 1000L) },
                    v.distanceM?.let { "$it m" },
                ).joinToString(" · ")
            }.joinToString()
            listOfNotNull(load, measures.ifEmpty { null }).joinToString(if (profile == MeasurementProfile.BODYWEIGHT_TIME) " × " else " · ")
        }
    }.joinToString("; ")
}

@Composable
fun muscleName(m: Muscle): String = stringResource(
    when (m) {
        Muscle.CHEST -> R.string.muscle_chest
        Muscle.LATS -> R.string.muscle_lats
        Muscle.UPPER_BACK -> R.string.muscle_upper_back
        Muscle.LOWER_BACK -> R.string.muscle_lower_back
        Muscle.FRONT_DELTS -> R.string.muscle_front_delts
        Muscle.SIDE_DELTS -> R.string.muscle_side_delts
        Muscle.REAR_DELTS -> R.string.muscle_rear_delts
        Muscle.ROTATOR_CUFF -> R.string.muscle_rotator_cuff
        Muscle.BICEPS -> R.string.muscle_biceps
        Muscle.TRICEPS -> R.string.muscle_triceps
        Muscle.FOREARMS -> R.string.muscle_forearms
        Muscle.ABS -> R.string.muscle_abs
        Muscle.OBLIQUES -> R.string.muscle_obliques
        Muscle.GLUTES -> R.string.muscle_glutes
        Muscle.ABDUCTORS -> R.string.muscle_abductors
        Muscle.ADDUCTORS -> R.string.muscle_adductors
        Muscle.HIP_FLEXORS -> R.string.muscle_hip_flexors
        Muscle.QUADRICEPS -> R.string.muscle_quadriceps
        Muscle.HAMSTRINGS -> R.string.muscle_hamstrings
        Muscle.CALVES -> R.string.muscle_calves
        Muscle.SHINS -> R.string.muscle_shins
        Muscle.FEET -> R.string.muscle_feet
    },
)

@Composable
fun profileName(p: MeasurementProfile): String = stringResource(
    when (p) {
        MeasurementProfile.WEIGHT_REPS -> R.string.profile_weight_reps
        MeasurementProfile.BODYWEIGHT_REPS -> R.string.profile_bodyweight_reps
        MeasurementProfile.REPS -> R.string.profile_reps
        MeasurementProfile.TIME -> R.string.profile_time
        MeasurementProfile.WEIGHT_TIME -> R.string.profile_weight_time
        MeasurementProfile.BODYWEIGHT_TIME -> R.string.profile_bodyweight_time
        MeasurementProfile.DISTANCE_WEIGHT -> R.string.profile_distance_weight
        MeasurementProfile.DISTANCE_TIME -> R.string.profile_distance_time
        MeasurementProfile.MACHINE_LEVEL -> R.string.profile_machine_level
        MeasurementProfile.ATTEMPTS_TIME -> R.string.profile_attempts_time
    },
)

@Composable
fun categoryName(c: ExerciseCategory): String = stringResource(
    when (c) {
        ExerciseCategory.STRENGTH -> R.string.category_strength
        ExerciseCategory.SKILL -> R.string.category_skill
        ExerciseCategory.MOBILITY -> R.string.category_mobility
        ExerciseCategory.ENDURANCE -> R.string.category_endurance
        ExerciseCategory.WELLNESS -> R.string.category_wellness
    },
)

// The built-in sauna and one the user created before it was built in.
private val Exercise.isSauna: Boolean
    get() = profile == MeasurementProfile.TIME && names.values.any { it.trim().equals("Sauna", ignoreCase = true) }

/** [plan]: [item] comes from a plan, so it is offered before what was done the last time. */
internal fun Exercise.suggestedValues(last: LastTime?, item: TemplateItem?, sets: List<EffectiveSet>, plan: Boolean = false): SetValues? {
    if (isSauna) return SetValues(durationS = sets.lastOrNull { it.counts }?.values?.durationS ?: item?.values?.durationS?.takeIf { plan } ?: (15 * 60))
    return prefill(sets.count { it.counts }, last, item, sets, profile.takeIf { plan })
}

/** Text of the input row of one set; kept as text so a half-typed "42," is not lost. */
data class SetDraft(
    val load: String = "",
    val reps: String = "",
    val duration: String = "",
    val distance: String = "",
    val rir: String = "",
    val flags: SetFlags = SetFlags(),
    // Store the unit with the draft so typing "1" then "5" never changes units between keystrokes.
    val minutes: Boolean = false,
    private val fixedDurationUnit: Boolean = false,
) {
    private fun durationSeconds(): Int? {
        val number = duration.trim().toIntOrNull() ?: return null
        if (!minutes) return number
        return number.takeIf { it in 0..Int.MAX_VALUE / 60 }?.times(60)
    }

    /** Switch only when an exact conversion is possible, including when editing an old set. */
    fun withDurationUnit(inMinutes: Boolean): SetDraft? =
        convertDuration(inMinutes)?.copy(fixedDurationUnit = true)

    private fun convertDuration(inMinutes: Boolean): SetDraft? {
        if (duration.isBlank()) return copy(minutes = inMinutes)
        val seconds = durationSeconds() ?: return null
        if (inMinutes && seconds % 60 != 0) return null
        return copy(duration = (if (inMinutes) seconds / 60 else seconds).toString(), minutes = inMinutes)
    }

    fun stepDuration(direction: Int): SetDraft {
        val current = autoMinutes()
        val seconds = durationSeconds() ?: if (duration.isBlank()) 0 else return this
        // The two sides of the boundary are 295 s and 5 min, in either direction.
        val belowThreshold = !fixedDurationUnit && seconds == MINUTE_THRESHOLD && direction < 0
        val minuteStep = current.minutes && !belowThreshold
        val next = (seconds + direction * (if (minuteStep) 60L else 5L)).coerceAtLeast(0)
        if (next > Int.MAX_VALUE) return this
        if (minuteStep) return current.copy(duration = (next / 60).toString())
        return copy(duration = next.toString(), minutes = false).autoMinutes()
    }

    private fun autoMinutes(): SetDraft {
        if (minutes || fixedDurationUnit || (durationSeconds() ?: 0) < MINUTE_THRESHOLD) return this
        return convertDuration(true) ?: this
    }

    fun values(): SetValues = SetValues(
        loadMilli = load.takeIf { it.isNotBlank() }?.let(::parseMilli),
        reps = reps.trim().toIntOrNull(),
        durationS = durationSeconds(),
        distanceM = distance.trim().toIntOrNull(),
    )

    fun rirValue(): Double? = rir.trim().replace(',', '.').toDoubleOrNull()?.let(::normaliseRir)

    /** Whether the text can be stored for [profile]; a template's values need not be [complete]. */
    fun valid(profile: MeasurementProfile, complete: Boolean = true): Boolean {
        if (load.isNotBlank() && parseMilli(load) == null) return false
        if (reps.isNotBlank() && reps.trim().toIntOrNull() == null) return false
        if (duration.isNotBlank() && durationSeconds() == null) return false
        if (distance.isNotBlank() && distance.trim().toIntOrNull() == null) return false
        if (rir.isNotBlank() && rirValue() == null) return false
        val p = problem(values(), profile) ?: return true
        return !complete && p.startsWith("missing:")
    }

    companion object {
        private const val MINUTE_THRESHOLD = 5 * 60

        fun of(
            values: SetValues?, locale: Locale, rir: Double? = null, flags: SetFlags = SetFlags(), exercise: Exercise? = null,
        ) = SetDraft(
            load = values?.loadMilli?.let { decimal(it, locale) }.orEmpty(),
            reps = values?.reps?.toString().orEmpty(),
            duration = values?.durationS?.toString().orEmpty(),
            distance = values?.distanceM?.toString().orEmpty(),
            rir = rir?.let(::formatRir).orEmpty(),
            flags = flags,
        ).let { draft ->
            if (exercise?.isSauna == true) draft.withDurationUnit(true) ?: draft else draft.autoMinutes()
        }
    }
}

private fun step(text: String, deltaMilli: Long, allowNegative: Boolean, locale: Locale): String {
    val current = parseMilli(text) ?: 0
    val next = (current + deltaMilli).let { if (allowNegative) it else it.coerceAtLeast(0) }
    return decimal(next, locale)
}

private fun stepInt(text: String, delta: Int): String = ((text.trim().toIntOrNull() ?: 0) + delta).coerceAtLeast(0).toString()

/**
 * The input fields of one set as the exercise's profile asks for them (spec 3.2), each with − and + buttons and a
 * number keyboard; decimal comma, an external keyboard and a screen reader work alike (spec 6). Two fields share a
 * line, unless a narrow window or large text would squeeze them. [kind]: warm-up, drop and failure below the fields.
 */
@Composable
fun SetFields(draft: SetDraft, exercise: Exercise, showRir: Boolean, kind: Boolean = true, onChange: (SetDraft) -> Unit) {
    val loc = locale()
    val profile = exercise.profile
    val allowed = allowedFields(profile)
    val attempts = profile == MeasurementProfile.ATTEMPTS_TIME
    val loadStep = if (loadUnit(profile) == "kg") (if (exercise.loadConvention == LoadConvention.PER_SIDE) 1_000L else 2_500L) else 1_000L
    val fields = buildList<@Composable (Modifier) -> Unit> {
        if ("load" in allowed) add { modifier ->
            val label = stringResource(when {
                profile == MeasurementProfile.MACHINE_LEVEL -> R.string.strength_unit_level
                isAddedLoad(profile) -> R.string.strength_kg_extra
                exercise.loadConvention == LoadConvention.PER_SIDE -> R.string.strength_kg_side
                else -> R.string.strength_kg
            })
            StepField(label, draft.load, KeyboardType.Decimal, modifier,
                emptyLoad = isAddedLoad(profile),
                onMinus = { onChange(draft.copy(load = step(draft.load, -loadStep, allowsNegativeLoad(profile), loc))) },
                onPlus = { onChange(draft.copy(load = step(draft.load, loadStep, true, loc))) },
                onValue = { onChange(draft.copy(load = it)) })
        }
        if ("reps" in allowed) add { modifier ->
            StepField(stringResource(if (attempts) R.string.strength_field_attempts else R.string.strength_field_reps), draft.reps, KeyboardType.Number, modifier,
                onMinus = { onChange(draft.copy(reps = stepInt(draft.reps, -1))) },
                onPlus = { onChange(draft.copy(reps = stepInt(draft.reps, 1))) },
                onValue = { onChange(draft.copy(reps = it)) })
        }
        if ("durationSeconds" in allowed) add { modifier ->
            val alternate = draft.withDurationUnit(!draft.minutes)
            StepField(
                stringResource(when {
                    draft.minutes -> R.string.training_time_minutes
                    attempts -> R.string.strength_field_best_time
                    else -> R.string.strength_field_duration
                }),
                draft.duration, KeyboardType.Number, modifier,
                alternateUnit = if (draft.minutes) "s" else "min",
                switchUnit = if (alternate != null) ({ onChange(alternate) }) else null,
                onMinus = { onChange(draft.stepDuration(-1)) },
                onPlus = { onChange(draft.stepDuration(1)) },
                onValue = { onChange(draft.copy(duration = it)) },
            )
        }
        if ("distanceMeters" in allowed) add { modifier ->
            StepField(stringResource(R.string.strength_field_distance), draft.distance, KeyboardType.Number, modifier,
                onMinus = { onChange(draft.copy(distance = stepInt(draft.distance, -5))) },
                onPlus = { onChange(draft.copy(distance = stepInt(draft.distance, 5))) },
                onValue = { onChange(draft.copy(distance = it)) })
        }
        if (showRir) add { modifier ->
            StepField(stringResource(R.string.strength_field_rir), draft.rir, KeyboardType.Decimal, modifier,
                onMinus = { onChange(draft.copy(rir = draft.rirValue()?.let { formatRir((it - 1).coerceAtLeast(0.0)) } ?: "")) },
                onPlus = { onChange(draft.copy(rir = formatRir(((draft.rirValue() ?: -1.0) + 1).coerceAtMost(10.0)))) },
                onValue = { onChange(draft.copy(rir = it)) })
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (setFieldsSideBySide(maxWidth.value, LocalDensity.current.fontScale)) 2 else 1
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (line in fields.chunked(columns)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                    for (field in line) field(Modifier.weight(1f))
                }
            }
            if (kind) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((label, on, flags) in setKinds(draft.flags)) {
                    ChoiceChip(on, { onChange(draft.copy(flags = flags)) }, { Text(stringResource(label)) })
                }
            }
        }
    }
}

/** Two steppers need room for "142,5" between their buttons, and that grows with the text size. */
internal fun setFieldsSideBySide(widthDp: Float, fontScale: Float): Boolean = widthDp / fontScale >= 300f

/** Label, state and the flags after a tap for each kind of set. */
internal fun setKinds(flags: SetFlags): List<Triple<Int, Boolean, SetFlags>> = listOf(
    Triple(R.string.strength_flag_warmup, flags.warmup, flags.copy(warmup = !flags.warmup)),
    Triple(R.string.strength_flag_drop, flags.drop, flags.copy(drop = !flags.drop)),
    Triple(R.string.strength_flag_failure, flags.failure, flags.copy(failure = !flags.failure)),
)

@Composable
private fun StepField(
    label: String, value: String, keyboard: KeyboardType, modifier: Modifier, emptyLoad: Boolean = false,
    alternateUnit: String? = null, switchUnit: (() -> Unit)? = null,
    onMinus: () -> Unit, onPlus: () -> Unit, onValue: (String) -> Unit,
) {
    val less = stringResource(R.string.strength_step_less, label)
    val more = stringResource(R.string.strength_step_more, label)
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f).clearAndSetSemantics { }, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            if (alternateUnit != null) {
                val description = stringResource(R.string.training_time_switch, alternateUnit)
                TextButton(onClick = { switchUnit?.invoke() }, enabled = switchUnit != null) {
                    Text(alternateUnit, Modifier.clearAndSetSemantics { contentDescription = description })
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(MaterialTheme.shapes.medium).background(colors.surfaceContainerHigh)
                .border(1.dp, if (focused) colors.primary else colors.outline, MaterialTheme.shapes.medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            @Composable fun button(sign: String, description: String, onClick: () -> Unit) {
                Box(
                    Modifier.width(48.dp).fillMaxHeight().heightIn(min = 56.dp)
                        .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
                    contentAlignment = Alignment.Center,
                ) { Text(sign, Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.titleLarge, color = colors.primary) }
            }
            button("−", less, onMinus)
            // For bodyweight movements a blank field means no added weight. Keep the saved value
            // empty and let the athlete type a signed amount without first having to delete a zero.
            BasicTextField(
                value = if (emptyLoad && value.isBlank() && !focused) "0" else value,
                onValueChange = onValue,
                singleLine = true,
                textStyle = MaterialTheme.typography.titleLarge.tabular().copy(color = colors.onSurface, textAlign = TextAlign.Center),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused }
                    .then(rememberKeepAboveKeyboard(below = 64.dp)).semantics { contentDescription = label },
                decorationBox = { field -> Box(Modifier.heightIn(min = 56.dp), contentAlignment = Alignment.Center) { field() } },
            )
            button("+", more, onPlus)
        }
    }
}

/** Keep the correction title in sync with the visible sets after a removal. The stored ID identifies the action. */
internal fun EffectiveEntry.visibleNumber(set: EffectiveSet): Int =
    sets.takeWhile { it.set.id != set.set.id }.count { it.counts } + 1

@Composable
internal fun RemovedSets(entry: EffectiveEntry, exercise: Exercise, onRestore: (EffectiveSet) -> Unit) {
    val removed = entry.sets.filter { it.withdrawn }
    if (removed.isEmpty()) return
    Disclosure(stringResource(R.string.strength_removed_sets)) {
        removed.forEach { set ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val kinds = setKinds(set.flags).filter { it.second }.map { stringResource(it.first) }
                Muted((listOf(setText(set.values, exercise.profile)) + kinds).joinToString(" · "), Modifier.weight(1f))
                TextButton(onClick = { onRestore(set) }) { Text(stringResource(R.string.strength_restore)) }
            }
        }
    }
}

/**
 * Dialog to change a confirmed set; the change becomes correction rows (spec 3.3). The starting values of a template
 * ([requireComplete] false) have no kind of set.
 */
@Composable
fun EditSetDialog(
    title: String,
    initial: SetDraft,
    exercise: Exercise,
    showRir: Boolean,
    onDismiss: () -> Unit,
    onSave: (SetDraft) -> Unit,
    requireComplete: Boolean = true,
    onDelete: (() -> Unit)? = null,
) {
    var draft by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Keep all actions in view even when the keyboard leaves little room for the fields.
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    SetFields(draft, exercise, showRir, kind = requireComplete) { draft = it }
                }
                if (onDelete != null) {
                    HorizontalDivider()
                    TextButton(onClick = onDelete) { Text(stringResource(R.string.strength_delete_set), color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(draft) }, enabled = draft.valid(exercise.profile, requireComplete)) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/**
 * Creates or edits one of the user's own exercises (spec 3.2: "eigene Übungen und Varianten"). The profile of an
 * existing exercise cannot change, because its logged sets were measured that way. For the same reason the load
 * convention (total or per side) is fixed once [hasSets] is true.
 */
@Composable
fun ExerciseEditDialog(
    existing: Exercise?,
    catalogue: Catalogue,
    initialName: String = "",
    fixedProfile: MeasurementProfile? = null,
    hasSets: Boolean = false,
    createdUtcMs: () -> Long,
    onDismiss: () -> Unit,
    onSave: (Exercise) -> Unit,
) {
    val lang = catalogueLanguage()
    var name by rememberSaveable { mutableStateOf(existing?.name(lang) ?: initialName) }
    var profile by rememberSaveable { mutableStateOf(existing?.profile ?: fixedProfile ?: MeasurementProfile.WEIGHT_REPS) }
    var perSideDraft by rememberSaveable { mutableStateOf(existing?.loadConvention == LoadConvention.PER_SIDE) }
    val conventionLocked = existing != null && hasSets
    val perSide = if (conventionLocked) existing?.loadConvention == LoadConvention.PER_SIDE else perSideDraft
    var equipment by rememberSaveable { mutableStateOf(existing?.equipment.orEmpty()) }
    var instructions by rememberSaveable { mutableStateOf(existing?.instruction(lang)?.text.orEmpty()) }
    var primary by remember { mutableStateOf(existing?.primaryMuscles.orEmpty().toSet()) }
    var secondary by remember { mutableStateOf(existing?.secondaryMuscles.orEmpty().toSet()) }
    var category by rememberSaveable { mutableStateOf(existing?.category ?: ExerciseCategory.STRENGTH) }
    var variantOf by rememberSaveable { mutableStateOf(existing?.variantOf) }
    var archived by rememberSaveable { mutableStateOf(existing?.archived ?: false) }
    var pickVariant by remember { mutableStateOf(false) }
    // One stable window owns the IME insets. Only the form scrolls, never the action row.
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        stringResource(if (existing == null) R.string.strength_create_exercise else R.string.strength_edit_exercise),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    OutlinedTextField(name, { name = it.take(200) }, label = { Text(stringResource(R.string.strength_exercise_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.strength_profile), style = MaterialTheme.typography.labelLarge)
                    if (existing != null || fixedProfile != null) {
                        Text(profileName(profile))
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MeasurementProfile.entries.forEach { p -> ChoiceChip(profile == p, { profile = p }, { Text(profileName(p)) }) }
                        }
                    }
                    if (loadUnit(profile) == "kg" && conventionLocked) {
                        Text(stringResource(if (perSide) R.string.strength_convention_per_side else R.string.strength_convention_total))
                        Muted(stringResource(R.string.strength_convention_fixed))
                    } else if (loadUnit(profile) == "kg") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChoiceChip(!perSide, { perSideDraft = false }, { Text(stringResource(R.string.strength_convention_total)) })
                            ChoiceChip(perSide, { perSideDraft = true }, { Text(stringResource(R.string.strength_convention_per_side)) })
                        }
                    }
                    Text(stringResource(R.string.category_title), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExerciseCategory.entries.forEach { c -> ChoiceChip(category == c, { category = c }, { Text(categoryName(c)) }) }
                    }
                    // A muscle is either a main one or involved, never both.
                    MuscleChoice(stringResource(R.string.strength_primary_muscles), primary) { primary = it; secondary = secondary - it }
                    MuscleChoice(stringResource(R.string.strength_secondary_muscles), secondary) { secondary = it; primary = primary - it }
                    OutlinedTextField(equipment, { equipment = it.take(200) }, label = { Text(stringResource(R.string.strength_equipment)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.strength_variant_of, variantOf?.let { catalogue[it]?.name(lang) } ?: "–"), Modifier.weight(1f))
                        TextButton(onClick = { pickVariant = true }) { Text(stringResource(R.string.action_choose)) }
                        if (variantOf != null) TextButton(onClick = { variantOf = null }) { Text(stringResource(R.string.action_remove)) }
                    }
                    OutlinedTextField(instructions, { instructions = it.take(10_000) }, label = { Text(stringResource(R.string.strength_instructions)) }, minLines = 3, maxLines = 5, modifier = Modifier.fillMaxWidth())
                    if (existing != null) {
                        ChoiceChip(archived, { archived = !archived }, { Text(stringResource(R.string.strength_archived)) })
                    }
                }
                HorizontalDivider()
                FlowRow(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
                    Button(
                        enabled = name.isNotBlank(),
                        onClick = {
                            val ref = existing?.ref ?: newLocalRef(name, catalogue.refs.toSet())
                            onSave(
                                Exercise(
                                    ref = ref,
                                    names = mapOf(Exercise.ANY_LANGUAGE to name.trim()),
                                    profile = profile,
                                    loadConvention = if (perSide && loadUnit(profile) == "kg") LoadConvention.PER_SIDE else LoadConvention.TOTAL,
                                    primaryMuscles = Muscle.entries.filter { it in primary },
                                    secondaryMuscles = Muscle.entries.filter { it in secondary },
                                    equipment = equipment.trim().ifEmpty { null },
                                    variantOf = variantOf,
                                    instructions = instructions.trim().takeIf { it.isNotEmpty() }?.let { mapOf(Exercise.ANY_LANGUAGE to ownInstruction(it)) }.orEmpty(),
                                    custom = true,
                                    archived = archived,
                                    createdUtcMs = existing?.createdUtcMs ?: createdUtcMs(),
                                    category = category,
                                ),
                            )
                        },
                    ) { Text(stringResource(R.string.action_save)) }
                }
            }
        }
    }
    if (pickVariant) {
        ExercisePicker(catalogue, onDismiss = { pickVariant = false }, onPick = {
            variantOf = it.ref
            pickVariant = false
            // A variant usually trains the same muscles, so an empty form starts with those of the other exercise.
            if (primary.isEmpty() && secondary.isEmpty()) {
                primary = it.primaryMuscles.toSet()
                secondary = it.secondaryMuscles.toSet()
                if (category == ExerciseCategory.STRENGTH) category = it.category
            }
        }, onCreate = null, createdUtcMs = createdUtcMs, accept = { it.ref != existing?.ref })
    }
}

@Composable
private fun MuscleChoice(title: String, chosen: Set<Muscle>, onChange: (Set<Muscle>) -> Unit) {
    val names = Muscle.entries.filter { it in chosen }.map { muscleName(it) }
    Disclosure(title, summary = names.joinToString().ifEmpty { "–" }) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Muscle.entries.forEach { m -> ChoiceChip(m in chosen, { onChange(if (m in chosen) chosen - m else chosen + m) }, { Text(muscleName(m)) }) }
        }
    }
}

/** Shows where an instruction text comes from and under which licence (spec 3.10, 4 Katalogtexte). */
@Composable
fun InstructionBlock(exercise: Exercise) {
    val lang = catalogueLanguage()
    val text = exercise.instruction(lang) ?: return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text.text, style = MaterialTheme.typography.bodyLarge)
        val source = if (text.source == "own") stringResource(R.string.strength_source_own)
        else stringResource(R.string.strength_source_line, text.source, text.author, text.licence)
        Muted(source)
    }
}

@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().heightIn(min = 64.dp).widthIn(min = 64.dp)) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}
