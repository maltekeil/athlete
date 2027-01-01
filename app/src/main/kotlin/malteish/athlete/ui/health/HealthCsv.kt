package malteish.athlete.ui.health

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.*
import malteish.athlete.R
import malteish.athlete.health.*
import malteish.athlete.plan.DataTable
import malteish.athlete.plan.TableColumn
import malteish.athlete.plan.TableCsv
import malteish.athlete.ui.Muted

internal fun attemptsTable(book: BodyLog) = DataTable(
    "measurement-attempts",
    listOf("session_id", "time", "zone", "site_id", "site", "side", "method", "unit", "attempt_id", "order",
        "raw", "included", "selected", "rule", "result", "captured", "device", "note").map { TableColumn(it) },
    buildList {
        for (session in book.current.filterNot { it.draft }) {
            val date = Instant.ofEpochMilli(session.time).atZone(ZoneId.of(session.zoneId))
            for (field in session.trials) {
                val site = field.site
                for ((i, sample) in field.attempts.withIndex()) {
                    add(listOf(session.id, date.toOffsetDateTime().toString(), session.zoneId, site.id,
                        site.name, site.side, site.method, site.unit, sample.id, (i + 1).toString(),
                        sample.value.toString(), sample.included.toString(), (field.selected == sample.id).toString(),
                        if (field.selected == null) "median" else "one", field.result?.toString(),
                        sample.time?.let { Instant.ofEpochMilli(it).toString() }, sample.device, sample.note))
                }
            }
        }
    },
    "local date and time with offset at measurement, capture time in UTC",
    "current saved sessions including excluded attempts, drafts and deleted sessions omitted",
    "no rows for skipped sites",
)

internal fun trendTable(
    points: List<DayPoint>, area: Area, metric: String, unit: String, kcal: Boolean, sources: List<Source>,
    snapshot: HealthSnapshot = HealthSnapshot(),
): DataTable {
    val display = displayUnit(unit, kcal)
    fun formatted(n: Double?) = n?.let { TableCsv.number(displayValue(it, unit, kcal), 6) }
    return DataTable("health-daily", listOf(TableColumn("day"), TableColumn("area"), TableColumn("metric"),
        TableColumn("daily", display), TableColumn("rolling_7d", display), TableColumn("coverage", "days"),
        TableColumn("delta_7d", if (unit == "%") "percentage points" else display), TableColumn("partial"),
        TableColumn("rolling_partial"), TableColumn("origin"), TableColumn("zone"), TableColumn("updated_utc"),
        TableColumn("algorithm")),
        points.map { point ->
            val rule = sources.at(area, point.date)
            listOf(point.date.toString(), area.name, metric, formatted(point.daily), formatted(point.rolling),
                point.coverage.toString(), formatted(point.difference), point.daily?.let { point.partial.toString() },
                point.rolling?.let { point.rollingPartial.toString() },
                rule?.origin?.let { if (Origins.healthConnect(it)) Origins.HEALTH_CONNECT else it }, point.samples.firstOrNull()?.zone?.id ?: rule?.zone?.id,
                (point.samples.maxOfOrNull { it.readAt } ?: snapshot.lastRead(area, point.date))?.toString(), "1")
        },
        "local day in the named time zone", "selected metric and source history, body daily means or nutrient totals",
        "no interpolation, at least three observed days per rolling seven-day mean")
}

@Composable
internal fun HealthCsv(button: Int, warning: Int, name: String, content: () -> DataTable) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    var status by remember { mutableIntStateOf(0) }
    var pending by remember { mutableStateOf<DataTable?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val data = pending
        pending = null
        if (uri != null && data != null) {
            writing = true
            scope.launch {
                try {
                    val ok = withContext(Dispatchers.IO) {
                        writeVerified(context.cacheDir, context.contentResolver, uri) { it.writeText(TableCsv.write(data)) }
                    }
                    status = if (ok) R.string.hc_export_done else R.string.hc_export_unverified
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    status = R.string.hc_export_failed
                } finally { writing = false }
            }
        }
    }
    OutlinedButton(onClick = { confirm = true }, enabled = !writing) { Text(stringResource(button)) }
    if (status != 0) Muted(stringResource(status))
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(button)) }, text = { Text(stringResource(warning)) },
        confirmButton = { TextButton(onClick = {
            confirm = false
            pending = content()
            export.launch(name)
        }) { Text(stringResource(R.string.hc_csv_save)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.hc_cancel)) } },
    )
}
