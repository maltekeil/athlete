package malteish.athlete.ui.strength

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.serialization.json.Json
import malteish.athlete.R
import malteish.athlete.health.Area

internal enum class CoachTime(val label: Int, val hint: Int, val column: String) {
    WEEK(R.string.coach_weeks, R.string.coach_week_hint, "week"),
    DAY(R.string.coach_days, R.string.coach_day_hint, "day"),
    DATE(R.string.coach_date, R.string.coach_date_hint, "date");

    fun display(from: LocalDate, date: LocalDate): String {
        val offset = ChronoUnit.DAYS.between(from, date)
        return when (this) {
            WEEK -> (offset / 7 + 1).toString()
            DAY -> (offset + 1).toString()
            DATE -> date.toString()
        }
    }
}

internal enum class Share(val label: Int) {
    BIRTH(R.string.coach_birth), AGE(R.string.coach_age), HEIGHT(R.string.coach_height), SEX(R.string.coach_sex),
    MAX(R.string.coach_max), REST(R.string.coach_rest), THRESHOLDS(R.string.coach_thresholds),
    NOTES(R.string.coach_notes), EFFORT(R.string.coach_effort), PLAN(R.string.coach_plan), GPS(R.string.coach_gps),
    HR(R.string.coach_hr), ECG(R.string.coach_ecg), DFA(R.string.coach_dfa),
    WEIGHT(R.string.coach_weight), BODY(R.string.coach_body), CUSTOM(R.string.coach_custom),
    MORNING(R.string.coach_morning), FOOD(R.string.coach_food)
}

internal data class CoachProfile(
    val all: Boolean = false,
    val selected: Set<String> = emptySet(),
    val time: CoachTime = CoachTime.WEEK,
    val fields: Set<Share> = emptySet(),
    val weekly: Boolean = false,
) {
    fun includes(key: String) = all || key in selected
    fun allows(area: Area) = !weekly && when (area) {
        Area.NUTRITION -> Share.FOOD
        Area.WEIGHT -> Share.WEIGHT
        Area.CUSTOM -> Share.CUSTOM
        else -> Share.BODY
    } in fields

    // Store stable keys, never translated labels or ordinal positions.
    fun encode() = Json.encodeToString(listOf(
        listOf(all.toString(), time.name, weekly.toString()), selected.sorted(), fields.map { it.name },
    ))

    companion object {
        val full = CoachProfile(true, time = CoachTime.DATE, fields = Share.entries.toSet())

        fun decode(value: String): CoachProfile {
            val (options, keys, fields) = Json.decodeFromString<List<List<String>>>(value)
            return CoachProfile(options[0].toBooleanStrict(), keys.toSet(), CoachTime.valueOf(options[1]),
                fields.map { Share.valueOf(it) }.toSet(), options[2].toBooleanStrict())
        }
    }
}
