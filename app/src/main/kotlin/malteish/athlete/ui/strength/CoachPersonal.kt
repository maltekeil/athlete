package malteish.athlete.ui.strength

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import malteish.athlete.R
import malteish.athlete.recording.Sport
import malteish.athlete.training.HrZones
import malteish.athlete.training.ZoneSet
import malteish.athlete.ui.Muted

private val personalFields = listOf(Share.BIRTH, Share.HEIGHT, Share.SEX, Share.MAX, Share.REST)
private val birthdayFormat = DateTimeFormatter.ofPattern("dd.MM.uuuu").withResolverStyle(ResolverStyle.STRICT)

internal fun personalValue(field: Share, input: String, today: LocalDate): String? {
    val value = input.trim()
    return when (field) {
        Share.BIRTH -> runCatching { LocalDate.parse(value, birthdayFormat) }.getOrNull()
            ?.takeIf { it.year > 0 && it <= today }?.toString()
        Share.HEIGHT -> value.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it <= 300 }?.toString()
        Share.SEX -> value.takeIf { it.isNotBlank() }
        Share.MAX, Share.REST -> value.toIntOrNull()?.takeIf { it in 1..300 }?.toString()
        else -> null
    }
}

private fun Context.personalStore() = getSharedPreferences("coach_personal", Context.MODE_PRIVATE)

internal fun Context.personalValues(): Map<Share, String> {
    val store = personalStore()
    return personalFields.mapNotNull { field -> store.getString(field.name, null)?.let { field to it } }.toMap()
}

internal data class PersonalRow(val metric: String, val value: String, val sport: String = "", val source: String = "")

internal fun personalRows(
    fields: Set<Share>, values: Map<Share, String>, zones: List<ZoneSet>, end: LocalDate,
): List<PersonalRow> = buildList {
    fun addValue(field: Share, metric: String) {
        if (field in fields) values[field]?.let { add(PersonalRow(metric, it)) }
    }
    addValue(Share.BIRTH, "birth_date")
    if (Share.AGE in fields) values[Share.BIRTH]?.let {
        val birth = LocalDate.parse(it)
        if (birth <= end) add(PersonalRow("age_years", Period.between(birth, end).years.toString()))
    }
    addValue(Share.HEIGHT, "height_cm")
    addValue(Share.SEX, "sex")
    addValue(Share.MAX, "max_bpm")
    addValue(Share.REST, "resting_bpm")
    for (sport in Sport.entries) {
        val zone = HrZones.validOn(zones, sport, end) ?: continue
        if (Share.MAX in fields && Share.MAX !in values) zone.maxBpm?.let {
            add(PersonalRow("max_bpm", it.toString(), sport.name, zone.maxSource?.name.orEmpty()))
        }
        if (Share.REST in fields && Share.REST !in values) zone.restBpm?.let {
            add(PersonalRow("resting_bpm", it.toString(), sport.name))
        }
        if (Share.THRESHOLDS in fields) {
            zone.threshold1Bpm?.let { add(PersonalRow("lt1_bpm", it.toString(), sport.name)) }
            zone.threshold2Bpm?.let { add(PersonalRow("lt2_bpm", it.toString(), sport.name)) }
        }
    }
}

@Composable
internal fun CoachPersonalButton(asMenuRow: Boolean = false) {
    var open by rememberSaveable { mutableStateOf(false) }
    if (asMenuRow) {
        malteish.athlete.ui.MenuRow(stringResource(R.string.coach_personal), R.drawable.ic_profile) { open = true }
    } else OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.coach_personal))
    }
    if (open) PersonalEditor { open = false }
}

@Composable
private fun PersonalEditor(close: () -> Unit) {
    val context = LocalContext.current
    var inputs by rememberSaveable {
        val values = context.personalValues()
        mutableStateOf(ArrayList(personalFields.map { field ->
            val value = values[field].orEmpty()
            if (field == Share.BIRTH && value.isNotEmpty()) LocalDate.parse(value).format(birthdayFormat) else value
        }))
    }
    val today = LocalDate.now()
    val parsed = personalFields.mapIndexed { index, field -> personalValue(field, inputs[index], today) }
    val valid = inputs.indices.all { inputs[it].isBlank() || parsed[it] != null }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.coach_personal)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Muted(stringResource(R.string.coach_personal_hint))
                personalFields.forEachIndexed { index, field ->
                    val keyboard = when (field) {
                        Share.HEIGHT -> KeyboardType.Decimal
                        Share.MAX, Share.REST -> KeyboardType.Number
                        else -> KeyboardType.Text
                    }
                    OutlinedTextField(inputs[index], { text -> inputs = ArrayList(inputs).also { it[index] = text } },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                        isError = inputs[index].isNotBlank() && parsed[index] == null,
                        label = { Text(stringResource(if (field == Share.BIRTH) R.string.coach_birth_format else field.label)) })
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                val editor = context.personalStore().edit()
                personalFields.forEachIndexed { index, field -> editor.putString(field.name, parsed[index]) }
                editor.apply()
                close()
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.action_cancel)) } },
    )
}
