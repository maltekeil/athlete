package malteish.athlete.recording

import java.math.BigDecimal
import java.time.Instant
import kotlin.math.roundToInt
import malteish.athlete.hrv.HrvParams
import malteish.athlete.hrv.RawStatus
import malteish.athlete.hrv.RmssdWindow
import malteish.athlete.hrv.RrCorrectionParams
import malteish.athlete.plan.DataTable
import malteish.athlete.plan.TableColumn
import malteish.athlete.plan.TableCsv

internal enum class SignalSeries { HR, RR, HRV, GPS }

internal enum class SignalQuality { ACCEPTED, INACTIVE, NO_CONTACT, INVALID, REJECTED, INVALID_WINDOW }
internal enum class SignalBreak { PAUSE, INTERRUPTED, SENSOR_LOST, GPS_LOST, SPACING }

internal sealed class SignalRow(val timeMs: Long, val status: String) {
    class Pulse(val point: HrPoint, val quality: SignalQuality) : SignalRow(point.utcMs, quality.name)
    class Beat(timeMs: Long, val ms: Double, val correction: RawStatus, val segment: Int?) : SignalRow(timeMs, correction.name)
    class Window(val window: RmssdWindow) : SignalRow(
        window.midMs,
        if (window.rmssdMs == null) SignalQuality.INVALID_WINDOW.name else SignalQuality.ACCEPTED.name,
    )
    class Position(val fix: Fix, val speed: Double?, val quality: SignalQuality) : SignalRow(fix.utcMs, quality.name) {
        val pace get() = paceSecondsPerKm(speed)
    }
    class Gap(timeMs: Long, val reason: SignalBreak, val untilMs: Long? = null) : SignalRow(timeMs, reason.name)

    val gap: Boolean get() = this is Gap || (this is Window && window.rmssdMs == null)
}

/** Reuse the detail screen's accepted fixes, corrected beats and rolling windows. Never pair raw and NN by index. */
internal class SignalTable private constructor(
    val series: SignalSeries,
    val filtered: Boolean,
    val gapsOnly: Boolean,
    val rows: List<SignalRow>,
    private val endMs: Long,
) {
    companion object {
        fun build(
            d: SessionDetails,
            series: SignalSeries,
            filtered: Boolean,
            gapsOnly: Boolean,
            rawFixes: List<Fix> = emptyList(),
        ): SignalTable {
            val rows = mutableListOf<SignalRow>()
            fun add(row: SignalRow) {
                if (row.timeMs <= d.endUtcMs && (!gapsOnly || row.gap)) rows += row
            }
            fun spacing(previous: Long?, time: Long, limit: Double) {
                if (previous == null || time > d.endUtcMs || time - previous <= limit) return
                if (d.active.any { previous in it && time in it }) add(SignalRow.Gap(previous, SignalBreak.SPACING, time))
            }
            for (event in d.events) {
                val reason = when (event.type) {
                    EventType.PAUSE.name -> SignalBreak.PAUSE
                    EventType.INTERRUPTED.name -> SignalBreak.INTERRUPTED
                    EventType.SENSOR_LOST.name -> if (series != SignalSeries.GPS) SignalBreak.SENSOR_LOST else null
                    EventType.GPS_LOST.name -> if (series == SignalSeries.GPS) SignalBreak.GPS_LOST else null
                    else -> null
                }
                if (reason != null) add(SignalRow.Gap(event.utcMs, reason))
            }
            var previous: Long? = null
            when (series) {
                SignalSeries.HR -> for (point in d.hr.sortedBy { it.utcMs }) {
                    val status = when {
                        !d.active.covers(point.utcMs) -> SignalQuality.INACTIVE
                        point.contact == false -> SignalQuality.NO_CONTACT
                        !point.valid -> SignalQuality.INVALID
                        else -> SignalQuality.ACCEPTED
                    }
                    if (status == SignalQuality.ACCEPTED) {
                        spacing(previous, point.utcMs, 5_000.0)
                        previous = point.utcMs
                    }
                    if (!filtered || status == SignalQuality.ACCEPTED) add(SignalRow.Pulse(point, status))
                }
                SignalSeries.RR, SignalSeries.HRV -> d.hrv?.let { hrv ->
                    val correction = hrv.correction
                    for (beat in correction.raw) {
                        if (beat.status != RawStatus.INACTIVE && beat.status != RawStatus.NO_CONTACT) {
                            // First beat of a packet minus its own interval is the start of its recorded coverage.
                            spacing(previous, beat.timeMs, beat.rrMs + correction.params.gapToleranceMs)
                            previous = beat.timeMs
                        } else previous = null
                        if (series == SignalSeries.RR && !filtered) {
                            add(SignalRow.Beat(beat.timeMs, beat.rrMs, beat.status, beat.segment.takeIf { it >= 0 }))
                        }
                    }
                    if (series == SignalSeries.HRV) {
                        for (window in hrv.windows) {
                            if (window.endMs <= d.endUtcMs + 1) add(SignalRow.Window(window))
                        }
                    } else if (filtered) {
                        for (segment in correction.segments) for (beat in segment.beats) {
                            add(SignalRow.Beat(beat.timeMs, beat.nnMs, beat.source, segment.index))
                        }
                    }
                }
                SignalSeries.GPS -> {
                    val accepted = mutableSetOf<Long>()
                    for (segment in d.track?.segments.orEmpty()) {
                        val builder = TrackBuilder(d.sport)
                        for (fix in segment) {
                            if (fix.utcMs > d.endUtcMs) continue
                            spacing(previous, fix.utcMs, RUN_GAP_MS.toDouble())
                            if (filtered) {
                                // Same window and reset as the run profile. Do not infer a pace across a gap.
                                previous?.let { if (fix.utcMs - it > RUN_GAP_MS) builder.breakSegment() }
                                builder.add(fix, active = true)
                                val speed = builder.currentSpeedMps(fix.utcMs)?.takeIf { it <= d.sport.maxPlausibleSpeedMps }
                                add(SignalRow.Position(fix, speed, SignalQuality.ACCEPTED))
                            } else fix.seq?.let { accepted += it }
                            previous = fix.utcMs
                        }
                    }
                    if (!filtered) for (fix in rawFixes) {
                        val status = when {
                            fix.seq?.let { it in accepted } == true -> SignalQuality.ACCEPTED
                            !d.active.covers(fix.utcMs) -> SignalQuality.INACTIVE
                            else -> SignalQuality.REJECTED
                        }
                        add(SignalRow.Position(fix, fix.speedMps?.toDouble(), status))
                    }
                }
            }
            rows.sortBy { it.timeMs }
            return SignalTable(series, filtered || series == SignalSeries.HRV, gapsOnly, rows, d.endUtcMs)
        }
    }

    /** The metadata and column conventions of athlete-table-csv/1, followed by one line at a time. */
    fun write(out: Appendable, selected: Set<Int>) {
        require(rows.isNotEmpty() && selected.all { it in rows.indices })
        val columns = listOf("time_utc", "status", "gap_until_utc") + when (series) {
            SignalSeries.HR -> listOf("heart_rate [bpm]", "contact")
            SignalSeries.RR -> listOf(if (filtered) "nn [ms]" else "rr [ms]", "rr [1/1024 s]", "segment")
            SignalSeries.HRV -> listOf("rmssd [ms]", "start_utc", "end_utc", "beats [count]", "corrected [count]")
            SignalSeries.GPS -> listOf(
                "latitude [deg]", "longitude [deg]", "accuracy [m]", "speed [m/s]", "pace [s/km]",
                "altitude_msl [m]", "altitude_wgs84 [m]",
            )
        }
        val method = when (series) {
            SignalSeries.HR -> "accepted when bpm > 0 in active time without reported loss of contact"
            SignalSeries.RR -> "RR v${RrCorrectionParams.VERSION}"
            SignalSeries.HRV -> "RR v${RrCorrectionParams.VERSION}, RMSSD v${HrvParams.VERSION}, 60 s every 10 s"
            SignalSeries.GPS -> "track v${TrackFilterParams.CURRENT_VERSION}, " + if (filtered) "10 s speed" else "receiver speed"
        }
        val mode = if (filtered) "filtered" else "raw"
        val scope = if (gapsOnly) "gaps only" else "all statuses"
        val selection = if (selected.isEmpty()) "all rows" else "${selected.size} selected rows"
        val header = DataTable(
            "signals-${series.name.lowercase()}", columns.map { TableColumn(it) }, emptyList(),
            "UTC, ISO 8601, session through ${Instant.ofEpochMilli(endMs)}",
            "$mode, $method, $scope, $selection",
            "recorded events, SPACING between active observations, invalid windows, no interpolation",
        )
        out.append(TableCsv.write(header))
        for ((i, row) in rows.withIndex()) {
            if (selected.isNotEmpty() && i !in selected) continue
            val cells = when (row) {
                is SignalRow.Gap -> List(columns.size - 3) { null }
                is SignalRow.Pulse -> listOf(row.point.bpm, row.point.contact)
                is SignalRow.Beat -> listOf(row.ms, if (filtered) null else (row.ms * 1024 / 1000).roundToInt(), row.segment)
                is SignalRow.Window -> with(row.window) {
                    listOf(rmssdMs, Instant.ofEpochMilli(startMs), Instant.ofEpochMilli(endMs), beatCount, correctedCount)
                }
                is SignalRow.Position -> with(row.fix) {
                    listOf(latitude, longitude, horizontalAccuracyM, row.speed, row.pace, altitudeMslM, ellipsoidAltitudeM)
                }
            }
            // Only numbers, ISO instants, booleans and fixed enum names. No user-controlled text fields.
            out.append(Instant.ofEpochMilli(row.timeMs).toString()).append(',').append(row.status).append(',')
            (row as? SignalRow.Gap)?.untilMs?.let { out.append(Instant.ofEpochMilli(it).toString()) }
            for (cell in cells) {
                out.append(',')
                when (cell) {
                    null -> Unit
                    is Double, is Float -> out.append(BigDecimal(cell.toString()).stripTrailingZeros().toPlainString())
                    else -> out.append(cell.toString())
                }
            }
            out.append('\n')
        }
    }
}
