package malteish.athlete.ui.plan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import malteish.athlete.R
import malteish.athlete.ui.Format
import malteish.athlete.ui.tabular

/** The days of [month] in rows from Monday to Sunday; null where another month's days would be. */
internal fun monthRows(month: YearMonth): List<List<LocalDate?>> {
    val before = month.atDay(1).dayOfWeek.value - 1
    val days = List(before) { null } + List(month.lengthOfMonth()) { month.atDay(it + 1) }
    return days.chunked(7).map { row -> row + List(7 - row.size) { null } }
}

/** A month in which any number of days can be tapped on and off. */
@Composable
fun DayPicker(days: Set<LocalDate>, today: LocalDate, modifier: Modifier = Modifier, onChange: (Set<LocalDate>) -> Unit) {
    var shown by rememberSaveable { mutableStateOf(YearMonth.from(days.filter { !it.isBefore(today) }.minOrNull() ?: today).toString()) }
    val month = YearMonth.parse(shown)
    val locale = LocalConfiguration.current.locales[0]
    val colors = MaterialTheme.colorScheme
    val spoken = DateTimeFormatter.ofPattern(if (locale.language == "de") "EEEE, d. MMMM" else "EEEE, d MMMM", locale)
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(month), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = { shown = month.minusMonths(1).toString() }) {
                Icon(painterResource(R.drawable.ic_chevron), stringResource(R.string.month_previous), Modifier.size(24.dp).rotate(180f))
            }
            IconButton(onClick = { shown = month.plusMonths(1).toString() }) {
                Icon(painterResource(R.drawable.ic_chevron), stringResource(R.string.month_next), Modifier.size(24.dp))
            }
        }
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
            DayOfWeek.entries.forEach {
                Text(
                    it.getDisplayName(TextStyle.SHORT_STANDALONE, locale).removeSuffix("."), Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
                )
            }
        }
        monthRows(month).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { day ->
                    Box(Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
                        if (day != null) {
                            val chosen = day in days
                            val name = spoken.format(day)
                            Surface(
                                Modifier.size(44.dp).toggleable(chosen, role = Role.Checkbox) { onChange(if (it) days + day else days - day) }
                                    .semantics { contentDescription = name },
                                shape = CircleShape, color = if (chosen) colors.primary else colors.surface.copy(alpha = 0f),
                                contentColor = if (chosen) colors.onPrimary else if (day.isBefore(today)) colors.onSurfaceVariant else colors.onSurface,
                                border = if (day == today && !chosen) BorderStroke(1.dp, colors.primary) else null,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(day.dayOfMonth.toString(), Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.bodyLarge.tabular())
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** "Mo 4.1.", with the year once it differs. */
@Composable
fun weekdayDate(date: LocalDate, today: LocalDate = LocalDate.now()): String {
    val locale = LocalConfiguration.current.locales[0]
    return date.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, locale).removeSuffix(".") + " " + Format.shortDate(date, today, locale)
}

/** The next days of a template, the first few written out; null without any. */
@Composable
fun nextDays(dates: List<String>, today: LocalDate): String? {
    val next = dates.map(LocalDate::parse).filter { !it.isBefore(today) }.sorted()
    if (next.isEmpty()) return null
    val shown = next.take(3).map { weekdayDate(it, today) }.joinToString(" · ")
    return if (next.size > 3) stringResource(R.string.template_days_more, shown, next.size - 3) else shown
}
