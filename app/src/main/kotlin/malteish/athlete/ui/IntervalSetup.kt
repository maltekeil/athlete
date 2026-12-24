package malteish.athlete.ui

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import malteish.athlete.R
import malteish.athlete.recording.IntervalProgram
import malteish.athlete.recording.Movement
import malteish.athlete.recording.ProgramNode

data class StepOptions(val distanceMeters: Int? = null, val targetZone: Int? = null, val paceSecondsPerKm: Int? = null) {
    internal fun step(movement: Movement, seconds: Int): ProgramNode.Step? =
        if (seconds == 0 && distanceMeters == null) null
        else ProgramNode.Step(movement, seconds, distanceMeters, targetZone, paceSecondsPerKm)
}

/**
 * Inputs of the walk-run builder (spec 3.1, 2: "Geh-Lauf-Intervalle"): warm-up, repeats of two steps, cool-down.
 * Kept as text so half-typed values survive; [program] says whether they make a valid program.
 */
data class IntervalSetup(
    val warmUpMin: String = "5",
    val repeats: String = "8",
    val first: Movement = Movement.RUN,
    val firstSec: String = "60",
    val second: Movement = Movement.WALK,
    val secondSec: String = "90",
    val coolDownMin: String = "5",
    val options: Map<IntervalPart, StepOptions> = emptyMap(),
) {
    /** The program, or null when a value is missing or out of range. */
    fun program(): IntervalProgram? = runCatching {
        val warm = minutes(warmUpMin) ?: return null
        val cool = minutes(coolDownMin) ?: return null
        val reps = repeats.trim().toIntOrNull()?.takeIf { it in 1..100 } ?: return null
        val s1 = seconds(firstSec) ?: return null
        val s2 = seconds(secondSec) ?: return null
        fun part(key: IntervalPart, seconds: Int) =
            (options[key] ?: StepOptions()).step(key.movement(this), seconds)
        val loop = listOfNotNull(part(IntervalPart.FIRST, s1), part(IntervalPart.SECOND, s2))
        if (loop.isEmpty()) return null
        IntervalProgram(listOfNotNull(
            part(IntervalPart.WARM, warm), ProgramNode.Repeat(reps, loop), part(IntervalPart.COOL, cool),
        ))
    }.getOrNull()

    /** Settings form, one `key=value` per field separated by `;`. */
    fun encode(): String =
        "warm=$warmUpMin;reps=$repeats;m1=${first.code};s1=$firstSec;m2=${second.code};s2=$secondSec;cool=$coolDownMin" +
            options.entries.joinToString("") { (key, o) ->
                ";v2${key.name}=" + listOf(o.distanceMeters, o.targetZone, o.paceSecondsPerKm).joinToString(",") { it?.toString().orEmpty() }
            }

    companion object {
        const val SETTING_KEY = "interval_setup"

        fun decode(text: String?): IntervalSetup {
            if (text == null) return IntervalSetup()
            val m = text.split(';').mapNotNull { part -> part.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
            val d = IntervalSetup()
            return IntervalSetup(
                warmUpMin = m["warm"] ?: d.warmUpMin,
                repeats = m["reps"] ?: d.repeats,
                first = m["m1"]?.let(Movement::ofCode) ?: d.first,
                firstSec = m["s1"] ?: d.firstSec,
                second = m["m2"]?.let(Movement::ofCode) ?: d.second,
                secondSec = m["s2"] ?: d.secondSec,
                coolDownMin = m["cool"] ?: d.coolDownMin,
                options = IntervalPart.entries.mapNotNull { key ->
                    val v = m["v2${key.name}"]?.split(',')?.takeIf { it.size == 3 } ?: return@mapNotNull null
                    key to StepOptions(v[0].toIntOrNull(), v[1].toIntOrNull(), v[2].toIntOrNull())
                }.toMap(),
            )
        }

        private fun minutes(s: String): Int? = s.trim().ifEmpty { "0" }.toIntOrNull()?.takeIf { it in 0..600 }?.times(60)
        private fun seconds(s: String): Int? = s.trim().ifEmpty { "0" }.toIntOrNull()?.takeIf { it in 0..36_000 }
    }
}

/** The quick program uses whole minutes at each end. Plan steps can run for up to 24 h. */
enum class IntervalPart(val label: Int) {
    WARM(R.string.iv_warm), FIRST(R.string.iv_first), SECOND(R.string.iv_second), COOL(R.string.iv_cool);

    val edge get() = this == WARM || this == COOL
    fun seconds(setup: IntervalSetup): Int = when (this) {
        WARM -> (setup.warmUpMin.toIntOrNull() ?: 0) * 60
        FIRST -> setup.firstSec.toIntOrNull() ?: 0
        SECOND -> setup.secondSec.toIntOrNull() ?: 0
        COOL -> (setup.coolDownMin.toIntOrNull() ?: 0) * 60
    }

    fun movement(setup: IntervalSetup): Movement = when (this) {
        WARM, COOL -> Movement.WALK
        FIRST -> setup.first
        SECOND -> setup.second
    }

    fun apply(setup: IntervalSetup, seconds: Int, movement: Movement, options: StepOptions = StepOptions()): IntervalSetup {
        require(seconds in 0..36_000 && (!edge || seconds % 60 == 0))
        return when (this) {
            WARM -> setup.copy(warmUpMin = (seconds / 60).toString())
            FIRST -> setup.copy(firstSec = seconds.toString(), first = movement)
            SECOND -> setup.copy(secondSec = seconds.toString(), second = movement)
            COOL -> setup.copy(coolDownMin = (seconds / 60).toString())
        }.copy(options = if (options == StepOptions()) setup.options - this else setup.options + (this to options))
    }
}

internal fun stepSeconds(minutes: String, seconds: String, whole: Boolean, planned: Boolean): Int? {
    val m = minutes.toIntOrNull()?.takeIf { it in 0..1440 } ?: return null
    val s = if (whole) 0 else seconds.toIntOrNull()?.takeIf { it in 0..59 } ?: return null
    return (60 * m + s).takeIf { if (planned) it in 1..86_400 else it in 0..36_000 }
}

@Composable
fun NumberField(label: String, value: String, modifier: Modifier = Modifier, decimal: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() || (decimal && (it == ',' || it == '.')) }.take(9)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier.then(rememberKeepAboveKeyboard(below = 64.dp)),
    )
}
