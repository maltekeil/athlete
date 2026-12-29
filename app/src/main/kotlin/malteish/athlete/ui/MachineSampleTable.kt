package malteish.athlete.ui

import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import malteish.athlete.R
import malteish.athlete.data.SessionEventEntity
import malteish.athlete.plan.DataTable
import malteish.athlete.plan.TableColumn
import malteish.athlete.plan.TableCsv
import malteish.athlete.recording.MachineSource
import malteish.athlete.recording.SessionDetails
import malteish.athlete.recording.machineSample
import malteish.athlete.ui.plan.TableCard

/** Keep journal order, including readings sharing a timestamp. Distance is the active-session counter. */
internal fun machineSampleTable(events: List<SessionEventEntity>, startMs: Long, endMs: Long) = DataTable(
    view = "machine-samples",
    columns = listOf(
        TableColumn("elapsed", "ms"), TableColumn("speed", "km/h"), TableColumn("grade", "%"),
        TableColumn("distance", "m"), TableColumn("source"), TableColumn("time_utc"),
    ),
    rows = events.mapNotNull { event ->
        if (event.utcMs !in startMs..endMs) return@mapNotNull null
        val sample = event.machineSample() ?: return@mapNotNull null
        listOf(
            (event.utcMs - startMs).toString(), TableCsv.number(sample.speedMps?.times(3.6), 4),
            TableCsv.number(sample.gradePercent), TableCsv.number(sample.distanceM, 3),
            sample.source.name, Instant.ofEpochMilli(event.utcMs).toString(),
        )
    },
    timeBase = "UTC receipt time and elapsed milliseconds from recording start, including pauses",
    filter = "Recorded machine samples through the effective training end, in recording order",
    gaps = "No interpolated samples. Distance accumulates only across active measurements.",
)

@Composable
internal fun MachineSampleTable(details: SessionDetails) {
    if (details.machineSamples.any { it.source == MachineSource.TREADMILL && it.speedMps != null }) {
        TreadmillComparison(details)
    }
    Disclosure(stringResource(R.string.machine_table_open)) {
        // A time correction must immediately remove both the old rows and their export action.
        key(details) {
            val result by produceState<DataTable?>(null) {
                value = withContext(Dispatchers.Default) {
                    machineSampleTable(details.events, details.session.startUtcMs, details.endUtcMs)
                }
            }
            val table = result
            if (table == null) {
                LinearProgressIndicator()
            } else {
                val sources = mapOf(
                    MachineSource.TREADMILL.name to stringResource(R.string.machine_table_treadmill),
                    MachineSource.BIKE.name to stringResource(R.string.machine_table_bike),
                    MachineSource.RUN_SENSOR.name to stringResource(R.string.machine_table_sensor),
                )
                TableCard(
                    stringResource(R.string.machine_samples), table, "machine-samples.csv", viewModel(),
                    headers = listOf(
                        stringResource(R.string.machine_table_elapsed), "km/h", stringResource(R.string.machine_table_grade),
                        stringResource(R.string.machine_table_distance), stringResource(R.string.machine_table_source), "UTC",
                    ),
                    description = stringResource(R.string.machine_table_hint),
                ) { _, column, value ->
                    when (column) {
                        0 -> value?.toLongOrNull()?.let { Format.duration(it) + "." + (it % 1000).toString().padStart(3, '0') }
                        4 -> sources[value]
                        else -> value
                    } ?: "–"
                }
            }
        }
    }
}
