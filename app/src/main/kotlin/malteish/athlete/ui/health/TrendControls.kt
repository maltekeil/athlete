package malteish.athlete.ui.health

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToLong
import malteish.athlete.R
import malteish.athlete.health.*
import malteish.athlete.ui.*
import malteish.athlete.ui.chart.*
import malteish.athlete.ui.plan.DateField
import malteish.athlete.ui.plan.DatePickDialog

internal fun LocalDate.label(locale: Locale): String = format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
internal fun number(n: Double, locale: Locale): String = NumberFormat.getNumberInstance(locale).apply {
    maximumFractionDigits = if (n != 0.0 && kotlin.math.abs(n) < 0.01) 5 else 2
}.format(n)

internal fun amount(value: Double?, unit: String, kcal: Boolean, locale: Locale): String =
    if (value == null) "–" else number(displayValue(value, unit, kcal), locale) + " " + displayUnit(unit, kcal)

@Stable
internal class DateWindow(day: LocalDate, start: LocalDate, end: LocalDate, weekly: Boolean = false) {
    var date by mutableStateOf(day)
        private set
    var period by mutableStateOf(Period(start, end))
        private set
    var calendar by mutableStateOf(weekly)
        private set

    fun choose(day: LocalDate, today: LocalDate) {
        date = day.coerceIn(BEGINNING, today)
        if (date !in period) {
            period = when {
                calendar -> Period.calendarWeek(date)
                date < period.first -> Period(date, minOf(today, date.plusDays(period.length - 1L)))
                else -> Period.ending(date, period.length)
            }
        }
    }

    fun range(range: Period, today: LocalDate, weekly: Boolean = false) {
        calendar = weekly
        period = range
        date = date.coerceIn(range.first, minOf(today, range.last))
    }

    fun shift(sign: Int, today: LocalDate) {
        val n = sign * period.length.toLong()
        val last = minOf(today, period.last.plusDays(n))
        val next = if (calendar) Period.calendarWeek(last) else Period.ending(last, period.length)
        date = date.plusDays(n).coerceIn(next.first, minOf(next.last, today))
        period = next
    }
}

@Composable
internal fun rememberDateWindow(initial: LocalDate, days: Int, today: LocalDate, follow: Boolean): DateWindow {
    val window = rememberSaveable(
        saver = listSaver<DateWindow, Long>(
            save = { listOf(it.date.toEpochDay(), it.period.first.toEpochDay(), it.period.last.toEpochDay(), if (it.calendar) 1L else 0L) },
            restore = { DateWindow(LocalDate.ofEpochDay(it[0]), LocalDate.ofEpochDay(it[1]), LocalDate.ofEpochDay(it[2]), it[3] == 1L) },
        ),
    ) { DateWindow(initial, initial.minusDays(days - 1L), initial) }
    var previousDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    LaunchedEffect(today) {
        if (window.date > today || (follow && window.date.toEpochDay() == previousDay && previousDay != today.toEpochDay())) {
            window.choose(today, today)
        }
        previousDay = today.toEpochDay()
    }
    return window
}

@Composable
private fun DateArrow(next: Boolean, enabled: Boolean, description: Int, go: () -> Unit) {
    IconButton(onClick = go, enabled = enabled) {
        Icon(painterResource(R.drawable.ic_chevron), stringResource(description), Modifier.size(22.dp).rotate(if (next) 0f else 180f))
    }
}

@Composable
internal fun DayPicker(window: DateWindow, today: LocalDate) {
    var dialog by rememberSaveable { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        DateArrow(false, window.date > BEGINNING, R.string.hc_earlier) { window.choose(window.date.minusDays(1), today) }
        TextButton(onClick = { dialog = true }, modifier = Modifier.weight(1f)) {
            Text(window.date.label(locale), style = MaterialTheme.typography.titleMedium)
        }
        DateArrow(true, window.date < today, R.string.hc_later) { window.choose(window.date.plusDays(1), today) }
        if (window.date != today) TextButton(onClick = { window.choose(today, today) }) { Text(stringResource(R.string.hc_today)) }
    }
    if (dialog) DatePickDialog(window.date, { dialog = false }) {
        window.choose(it, today)
        dialog = false
    }
}

@Composable
internal fun PeriodPicker(window: DateWindow, today: LocalDate) {
    val locale = LocalConfiguration.current.locales[0]
    val period = window.period
    var dialog by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        DateArrow(false, period.first.minusDays(period.length.toLong()) >= BEGINNING, R.string.hc_prev_range) { window.shift(-1, today) }
        OutlinedButton(onClick = { dialog = true }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(8.dp)) {
            Text(period.first.label(locale) + " – " + period.last.label(locale),
                style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        DateArrow(true, period.last < today, R.string.hc_next_range) { window.shift(1, today) }
    }
    if (dialog) {
        var first by rememberSaveable { mutableStateOf(period.first.toString()) }
        var last by rememberSaveable { mutableStateOf(period.last.toString()) }
        val selection = runCatching { Period(LocalDate.parse(first), LocalDate.parse(last)) }.getOrNull()
            ?.takeIf { it.first >= BEGINNING && it.last <= today && it.length <= 366 }
        AlertDialog(
            onDismissRequest = { dialog = false },
            title = { Text(stringResource(R.string.hc_period)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (days in listOf(7, 14, 28, 90, 365)) {
                            ChoiceChip(!window.calendar && period.length == days, {
                                window.range(Period.ending(minOf(today, period.last), days), today)
                                dialog = false
                            }, { Text(pluralStringResource(R.plurals.hc_days, days, days)) })
                        }
                        ChoiceChip(window.calendar, {
                            window.range(Period.calendarWeek(window.date), today, true)
                            dialog = false
                        }, { Text(stringResource(R.string.hc_week)) })
                    }
                    SectionHeading(stringResource(R.string.hc_custom_dates))
                    DateField(stringResource(R.string.hc_from), first, { first = it })
                    DateField(stringResource(R.string.hc_until), last, { last = it })
                    Muted(stringResource(R.string.hc_dates_hint))
                }
            },
            confirmButton = {
                TextButton(enabled = selection != null, onClick = {
                    selection?.let { window.range(it, today) }
                    dialog = false
                }) { Text(stringResource(R.string.hc_apply)) }
            },
            dismissButton = { TextButton(onClick = { dialog = false }) { Text(stringResource(R.string.hc_cancel)) } },
        )
    }
}

// Calendar coordinates, not instants. Every local date has the same width, including 23/25-hour days.
private const val DAY = 86_400_000L
private fun LocalDate.x() = toEpochDay() * DAY
@Composable
internal fun DateWindow.viewport(): ChartViewport = rememberChartViewport(
    period.first.x(), maxOf(period.first.x() + DAY, period.last.x()), DAY * 2,
)

@Composable
internal fun DailyChart(
    points: List<DayPoint>, title: String, unit: String, kcal: Boolean, window: DateWindow, today: LocalDate,
    viewport: ChartViewport, nutrient: Boolean = false, switches: List<LocalDate> = emptyList(),
    showRolling: Boolean = true,
    targets: Targets = Targets(),
) {
    val locale = LocalConfiguration.current.locales[0]
    val dailyLabel = stringResource(if (nutrient) R.string.hc_total else R.string.hc_daily)
    val rollingLabel = stringResource(R.string.hc_rolling)
    val targetLabel = stringResource(R.string.hc_target)
    val series = remember(points, unit, kcal, dailyLabel, rollingLabel, showRolling, switches, targets, targetLabel) {
        val daily = points.mapNotNull { p -> p.daily?.let { ChartPoint(p.date.x(), displayValue(it, unit, kcal)) } }
        val rolling = points.mapNotNull { p -> p.rolling?.let { ChartPoint(p.date.x(), displayValue(it, unit, kcal), p.date in switches) } }
        buildList {
            val goals = points.mapNotNull { p -> targets.on(p.date)?.let { target ->
                ChartPoint(p.date.x(), displayValue(target.value!!, unit, kcal), target.start == p.date.toString())
            } }
            if (goals.isNotEmpty()) add(ChartSeries(targetLabel, goals, DAY, emphasis = SeriesEmphasis.MARKER,
                selectable = false, dashed = true))
            if (showRolling) add(ChartSeries(rollingLabel, rolling, DAY, emphasis = SeriesEmphasis.SECONDARY))
            add(ChartSeries(dailyLabel, daily, DAY, SeriesStyle.POINTS))
        }
    }
    if (series.all { it.points.isEmpty() }) return
    val selectedX = window.date.x()
    LaunchedEffect(viewport, selectedX) { viewport.show(selectedX) }
    val cursor = ChartCursor(selectedX,
        pick = { x -> window.choose(LocalDate.ofEpochDay((x.toDouble() / DAY).roundToLong()).coerceIn(window.period.first, window.period.last), today) },
        step = { delta -> window.choose(window.date.plusDays(delta.toLong()), today) },
    )
    TimeSeriesChart(series, viewport, CalendarAxis(ZoneOffset.UTC, locale), displayUnit(unit, kcal),
        title + " · " + window.date.label(locale), tooltip = { emptyList() }, height = 184.dp,
        markers = switches.map { it.x() }, cursor = cursor)
    if (showRolling) Muted(stringResource(if (nutrient) R.string.hc_nutrient_key else R.string.hc_chart_key))
    if (series.any { it.dashed }) Muted(stringResource(R.string.hc_target_key))
    if (switches.isNotEmpty()) Muted(stringResource(R.string.hc_source_marker))
}
