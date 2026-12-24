package malteish.athlete.ui

import malteish.athlete.R
import malteish.athlete.data.SessionEventEntity
import malteish.athlete.plan.TableCsv
import malteish.athlete.recording.HeightSource
import malteish.athlete.recording.Lap
import malteish.athlete.recording.RunValue

internal fun rawPressureValues(rows: List<SessionEventEntity>, start: Long) = DetailValues(
    "run-pressure-raw",
    listOf(
        ValueColumn("elapsed", R.string.metric_elapsed, "ms"),
        ValueColumn("pressure", R.string.run_pressure, "hPa"),
        ValueColumn("elapsed_realtime", R.string.run_sensor_clock, "ns"),
    ),
    rows.map { listOf((it.utcMs - start).toString(), it.detail, it.elapsedNs.toString()) },
    filter = "raw phone pressure within active time, including zero and out-of-range readings",
    timeBase = R.string.run_timebase,
    gaps = R.string.run_raw_gaps,
)

/** Same timestamps, gaps, values and unit as the selected curve. */
internal fun runValues(channel: RunChannel, points: List<RunValue>, start: Long, source: HeightSource?) = DetailValues(
    "run-${channel.name.lowercase()}",
    listOf(
        ValueColumn("elapsed", R.string.metric_elapsed, "ms"),
        ValueColumn(channel.name.lowercase(), channel.label, channel.unit),
        ValueColumn("gap_before", R.string.run_gap),
    ),
    points.map { listOf((it.utcMs - start).toString(), TableCsv.number(it.value, 3), it.gapBefore.toString()) },
    filter = when (channel) {
        RunChannel.PACE -> "pace v1, accepted GPS fixes, 10 s window, speed >= 0.3 m/s, break after 5 s"
        RunChannel.HEIGHT -> "height v1, ${source?.name}, median of 3, break after 5 s or vertical jump"
        RunChannel.PRESSURE -> "barometer, active samples in 250..1100 hPa"
        RunChannel.PULSE -> "valid, active heart rate"
    },
    timeBase = R.string.run_timebase,
    gaps = R.string.run_gaps,
)

internal fun lapValues(laps: List<Lap>) = DetailValues(
    "run-laps",
    listOf(
        ValueColumn("lap", R.string.run_lap),
        ValueColumn("active", R.string.metric_active, "ms"),
        ValueColumn("distance", R.string.metric_distance, "m"),
        ValueColumn("pace", R.string.run_pace, "s/km"),
        ValueColumn("avg_hr", R.string.metric_avg_hr, "bpm"),
    ),
    laps.map {
        listOf(
            if (it.tail) null else it.number.toString(), it.activeMs.toString(),
            TableCsv.number(it.distanceM), TableCsv.number(it.pace), it.averageBpm?.toString(),
        )
    },
    filter = "lap v1, manual laps and final remainder, measured distance without gap bridges, valid heart rate only",
    timeBase = R.string.run_lap_timebase,
    gaps = R.string.run_lap_gaps,
)
