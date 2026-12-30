package malteish.athlete.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import java.time.Instant
import java.time.LocalDate
import malteish.athlete.data.ActivityType
import malteish.athlete.plan.ROWING
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import malteish.athlete.R
import malteish.athlete.recording.Sport

/** Display formatting. Values are stored in SI units; only the display is localised (spec 3.3). */
object Format {
    private const val DAYS_NAMED = 6L

    /** The weekday within the last week, otherwise day and month. */
    fun day(date: LocalDate, today: LocalDate, locale: Locale): String {
        if (date < today && date >= today.minusDays(DAYS_NAMED)) return DateTimeFormatter.ofPattern("EEEE", locale).format(date)
        return shortDate(date, today, locale)
    }

    /** Day and month, with the year once it differs. */
    fun shortDate(date: LocalDate, today: LocalDate, locale: Locale): String {
        val german = locale.language == "de"
        val pattern = if (date.year == today.year) (if (german) "d.M." else "d MMM") else if (german) "d.M.yyyy" else "d MMM yyyy"
        return DateTimeFormatter.ofPattern(pattern, locale).format(date)
    }

    /**
     * A share in percent with one decimal, without the % sign. A share above zero but below 0.1 % reads
     * "< 0.1" instead of "0.0", so a few artefacts in a long recording are not shown as none.
     */
    fun share(percent: Double, locale: Locale): String =
        if (percent > 0.0 && percent < 0.1) "< " + String.format(locale, "%.1f", 0.1) else String.format(locale, "%.1f", percent)

    /** H:MM:SS, or M:SS below an hour. */
    fun duration(ms: Long): String {
        val total = (ms.coerceAtLeast(0) / 1000)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) else String.format(Locale.ROOT, "%d:%02d", m, s)
    }

    /** Full hours and the full minutes left over. */
    fun hoursMinutes(ms: Long): Pair<Long, Long> = (ms.coerceAtLeast(0) / 60_000).let { it / 60 to it % 60 }

    fun distanceKm(meters: Double, locale: Locale): String = String.format(locale, "%.2f", meters / 1000.0)

    /** Minutes and seconds per kilometre, e.g. 5:12. */
    fun pace(secondsPerKm: Double?): String {
        if (secondsPerKm == null || secondsPerKm.isNaN() || secondsPerKm > 99 * 60) return "––"
        val s = secondsPerKm.toLong()
        return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
    }

    fun dateTime(utcMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withZone(zone).format(Instant.ofEpochMilli(utcMs))

    fun shortTime(utcMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(zone).format(Instant.ofEpochMilli(utcMs))

    fun time(utcMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.MEDIUM).withZone(zone).format(Instant.ofEpochMilli(utcMs))

    fun bytes(count: Long, locale: Locale): String = when {
        count >= 1_000_000 -> String.format(locale, "%.1f MB", count / 1_000_000.0)
        count >= 1_000 -> String.format(locale, "%.0f kB", count / 1_000.0)
        else -> "$count B"
    }

    @StringRes
    fun sportLabel(sport: Sport): Int = when (sport) {
        Sport.RUNNING -> R.string.sport_running
        Sport.WALKING -> R.string.sport_walking
        Sport.CYCLING -> R.string.sport_cycling
        Sport.INLINE_SKATING -> R.string.history_skating
        Sport.OTHER -> R.string.sport_other
    }
}

@StringRes
fun movementName(key: String): Int =
    if (key == ROWING) R.string.unified_row else Sport.entries.firstOrNull { it.name == key }?.let(Format::sportLabel) ?: R.string.sport_other

/** The activities the user named, by reference, for every screen below. */
val LocalActivityTypes = compositionLocalOf<Map<String, ActivityType>> { emptyMap() }

/** The name of a movement key ([malteish.athlete.plan.movementKey]), whether built in or named by the user. */
@Composable
fun movementTitle(key: String): String = LocalActivityTypes.current[key]?.name ?: stringResource(movementName(key))

@Composable
fun sportTitle(sport: String, activity: String?): String = movementTitle(activity ?: sport)

/** A day as people say it: "Heute", "Gestern", "Montag", then "21.12." and with the year once it differs. */
@Composable
fun dayLabel(date: LocalDate, today: LocalDate = LocalDate.now()): String = when (date) {
    today -> stringResource(R.string.day_today)
    today.minusDays(1) -> stringResource(R.string.day_yesterday)
    else -> Format.day(date, today, LocalConfiguration.current.locales[0])
}

@Composable
fun dayLabel(date: String): String = runCatching { LocalDate.parse(date) }.getOrNull()?.let { dayLabel(it) } ?: date

/** "48 Min." or "1 Std. 18 Min.": how long, without looking like a time of day. */
@Composable
fun minutesText(ms: Long): String {
    val (hours, minutes) = Format.hoursMinutes(ms)
    return if (hours == 0L) stringResource(R.string.minutes_short, minutes) else stringResource(R.string.hours_short, hours, minutes)
}

/** "Wie am Montag": where the exercises of a repeated training come from. */
@Composable
fun likeLabel(date: LocalDate, today: LocalDate = LocalDate.now()): String = when (date) {
    today -> stringResource(R.string.training_like_today)
    today.minusDays(1) -> stringResource(R.string.training_like_yesterday)
    else -> stringResource(R.string.training_like, Format.day(date, today, LocalConfiguration.current.locales[0]))
}
