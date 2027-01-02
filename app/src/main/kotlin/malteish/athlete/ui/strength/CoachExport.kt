package malteish.athlete.ui.strength

import android.content.Context
import java.io.File
import java.io.OutputStream
import java.time.LocalDate
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import malteish.athlete.R
import malteish.athlete.data.*
import malteish.athlete.health.leadingReadings
import malteish.athlete.health.model
import malteish.athlete.hrv.Dfa
import malteish.athlete.plan.Activity
import malteish.athlete.plan.ActivityRef
import malteish.athlete.plan.MOVEMENTS
import malteish.athlete.plan.PlanStore
import malteish.athlete.plan.ROWING
import malteish.athlete.plan.SessionKind
import malteish.athlete.plan.TableCsv
import malteish.athlete.plan.TemplateHistory
import malteish.athlete.plan.movement
import malteish.athlete.plan.performed
import malteish.athlete.plan.planComparison
import malteish.athlete.plan.targetVersionFromJson
import malteish.athlete.recording.*
import malteish.athlete.strength.*
import malteish.athlete.training.toZoneSet
import malteish.athlete.ui.movementName
import malteish.athlete.ui.plan.comparisonOf
import malteish.athlete.ui.training.DfaRamp
import malteish.athlete.ui.training.DfaRecording
import malteish.athlete.ui.training.analyseRamp

/** Movements inside an endurance session as the plan format names them. They tell nothing about the user. */
private val MOVEMENT_CODES = Movement.entries.map { it.code }

internal fun coachCell(value: Any?): String {
    if (value is Number) return value.toString()
    val text = TableCsv.guardFormula(value?.toString().orEmpty())
    return if (text.any { it in ",\"\r\n" }) "\"" + text.replace("\"", "\"\"") + "\"" else text
}

/** Freeze the exact reviewed rows in private cache. Large ECG streams never need to fit in memory. */
internal class CoachExport(private val directory: File) {
    val counts = linkedMapOf<String, Long>()
    val labels = linkedSetOf<String>()
    val zipped get() = counts.size > 1

    fun discard() { directory.deleteRecursively() }

    fun write(output: OutputStream) {
        if (!zipped) {
            File(directory, counts.keys.single()).inputStream().use { it.copyTo(output) }
            return
        }
        ZipOutputStream(output.buffered()).use { zip ->
            for (name in counts.keys) {
                zip.putNextEntry(ZipEntry(name).apply { time = 0L })
                File(directory, name).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    fun strength(report: CoachReport, weekly: Boolean) {
        if (report.setCount == 0) return
        val name = if (weekly) "weekly.csv" else "sets.csv"
        File(directory, name).writeText(report.toCsv())
        counts[name] = report.setCount.toLong()
    }

    class Rows(private val writer: java.io.Writer, private val header: String) {
        var count = 0L
        fun row(vararg values: Any?) {
            if (count++ == 0L) writer.append(header).append("\r\n")
            writer.append(values.joinToString(",") { coachCell(it) }).append("\r\n")
        }
    }

    suspend fun table(name: String, header: String, block: suspend Rows.() -> Unit) {
        File(directory, name).bufferedWriter().use { writer ->
            val rows = Rows(writer, header)
            rows.block()
            if (rows.count > 0) counts[name] = rows.count
        }
    }
}

internal class CoachBuilder(
    private val context: Context, private val db: AppDatabase, private val data: StrengthData,
    private val from: LocalDate, private val to: LocalDate, private val profile: CoachProfile, private val language: String,
) {
    private val fields = profile.fields
    private val column = profile.time.column
    private val dao = db.sessionDao()
    private fun date(day: String) = profile.time.display(from, LocalDate.parse(day))
    private fun inPeriod(day: String) = LocalDate.parse(day) in from..to

    suspend fun build(): CoachExport {
        require(from <= to)
        val cache = File(context.cacheDir, "coach")
        cache.mkdirs()
        // Clean up previews left by a process death.
        val expired = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        cache.listFiles()?.filter { it.lastModified() < expired }?.forEach { it.deleteRecursively() }
        val directory = File(cache, UUID.randomUUID().toString())
        check(directory.mkdir())
        val export = CoachExport(directory)
        try {
            val catalogue = Catalogue(data.exercises)
            val period = CoachPeriod(data.workouts, from, to)
            val report = period.report(catalogue, period.references.filter(profile::includes).toSet(),
                daily = profile.time == CoachTime.DAY, language = language, exact = profile.time == CoachTime.DATE,
                comments = Share.NOTES in fields, weekly = profile.weekly, effort = Share.EFFORT in fields)
            export.strength(report, profile.weekly)
            report.names.forEach { (key, name) ->
                val local = catalogue[key]?.name(language) ?: key
                export.labels += if (local == name) name else "$local → $name"
            }
            if (!profile.weekly) {
                val personal = personalRows(fields, context.personalValues(), db.trainingDao().zoneSets().mapNotNull { it.toZoneSet() }, to)
                export.table("profile.csv", "metric,value,sport,source") {
                    for (entry in personal) {
                        row(entry.metric, entry.value, entry.sport, entry.source)
                        export.labels += listOf(entry.metric, entry.value, entry.sport, entry.source).filter { it.isNotEmpty() }.joinToString(" · ")
                    }
                }
                export.health()
                export.activities()
                if (Share.PLAN in fields) export.plan(catalogue, report)
            }
            return export
        } catch (error: Throwable) {
            export.discard()
            throw error
        }
    }

    private suspend fun CoachExport.health() {
        val notes = Share.NOTES in fields
        if (Share.MORNING in fields) {
            table("morning.csv", "$column,validity,resting_bpm,rmssd_ms,ln_rmssd" + if (notes) ",note" else "") {
                for (m in db.morningDao().observeList().first().asReversed()) {
                    if (!inPeriod(m.localDate) || m.validity == null) continue
                    row(date(m.localDate), m.validity, m.restingHrBpm.takeIf { m.restingHrValid == true },
                        m.rmssdMs, m.lnRmssd, *(if (notes) arrayOf(m.note) else emptyArray()))
                }
            }
        }
        if (malteish.athlete.health.Area.entries.none(profile::allows)) return
        val (rules, readings) = db.healthDao().reportSnapshot(from.toString(), to.toString())
        val visible = leadingReadings(readings.map { it.model() }.filter { profile.allows(it.area) }, rules.map { it.model() })
        table("measurements.csv", "$column,metric,value,unit,partial") {
            for (reading in visible.sortedBy { it.date }) {
                row(profile.time.display(from, reading.date), reading.metric, reading.value, reading.unit, reading.partial)
            }
            if (Share.WEIGHT in fields) for (workout in data.workouts) {
                if (workout.state == WorkoutState.FINISHED && inPeriod(workout.localDate) && workout.bodyWeightG != null) {
                    row(date(workout.localDate), "workout-weight", requireNotNull(workout.bodyWeightG) / 1000.0, "kg", false)
                }
            }
        }
    }

    private suspend fun CoachExport.activities() {
        val notes = Share.NOTES in fields
        val effort = Share.EFFORT in fields
        val header = "$column,session,activity,active_ms,distance_m" + (if (effort) ",rpe" else "") + (if (notes) ",note" else "")
        if (!profile.all && profile.selected.isEmpty()) return
        val custom = db.activityTypeDao().all().associate { it.ref to it.name }
        val names = mutableMapOf<String, String>()
        val workouts = data.workouts.associateBy { it.id }
        table("activities.csv", header) {
            var number = 0
            for (session in dao.sessionsInStates(listOf("FINISHED")).asReversed()) {
                if (!inPeriod(session.localDate)) continue
                val part = db.unifiedDao().part(session.id)
                val owner = part?.let { workouts[it.workoutId] }
                if (part != null && owner?.state != WorkoutState.FINISHED) continue
                val key = session.activity ?: if (part?.rowing == true) ROWING else session.sport
                val pulseOnly = part?.pulseOnly == true
                // A continuous strength recording may include unselected sets and rests.
                if (pulseOnly) {
                    if (!profile.all || fields.none { it == Share.HR || it == Share.ECG }) continue
                } else if (!profile.includes(key)) continue
                val title = when {
                    pulseOnly -> "Strength"
                    key in MOVEMENTS -> context.getString(movementName(key))
                    else -> names.getOrPut(key) {
                        val alias = context.getString(R.string.coach_activity_alias, names.size + 1)
                        labels += "${custom[key] ?: key} → $alias"
                        alias
                    }
                }
                if (key in MOVEMENTS || pulseOnly) labels += title
                val summary = dao.summary(session.id)
                val layer = CorrectionLayer(dao.corrections(session.id).mapNotNull { it.toCorrection() })
                val index = ++number
                val active = session.untimedDurationMs?.takeIf { it > 0 } ?: summary?.activeMs?.takeIf { session.durationKnown }
                row(date(session.localDate), index, title, active,
                    layer.movementDistanceM(summary?.takeIf { it.algorithmVersion > 0 }?.distanceM, active),
                    *(if (effort) arrayOf(layer.rpe()) else emptyArray()), *(if (notes) arrayOf(layer.note()) else emptyArray()))
                signals(session, index)
            }
        }
    }

    /** What each training was started with against what was done. Trainings without a stored plan say so. */
    private suspend fun CoachExport.plan(catalogue: Catalogue, report: CoachReport) {
        val sessions = db.planDao().enduranceSnapshot()
        val activities = Activity.build(sessions.endurance, sessions.corrections, data, sessions.log)
            .filter { it.performed && it.training && it.localDate in from..to }.sortedBy { it.startUtcMs }
        val history = TemplateHistory(db.unifiedDao().routineHistory().first())
        val links = PlanStore.inForce(db.planDao().links(), activities.map { ActivityRef(it.kind, it.id) }.toSet())
            .filterValues { it.targetType != LINK_QUOTA }
        val plans = mutableMapOf<String, String>()
        val own = mutableMapOf<String, String>()
        fun plan(key: String, name: String) = plans.getOrPut(key) {
            context.getString(R.string.coach_plan_alias, plans.size + 1).also { labels += "$name → $it" }
        }
        // The same names as in the set table; one that only the plan mentions gets a number after those.
        fun subject(key: String): String = report.names[key] ?: own.getOrPut(key) {
            when {
                key == "total" || key in MOVEMENT_CODES -> key
                key in MOVEMENTS -> context.getString(movementName(key))
                key in BuiltinCatalogue.refs -> requireNotNull(catalogue[key]).name(language)
                else -> context.getString(R.string.coach_plan_other, own.size + 1).also { labels += "${catalogue[key]?.name(language) ?: key} → $it" }
            }
        }
        table("plan.csv", "$column,training,plan,version,subject,quantity,planned,actual,unit") {
            for (activity in activities) {
                val day = date(activity.localDate.toString())
                val number = report.sessions[activity.id]
                val target = history.target(activity)
                val linked = links[ActivityRef(activity.kind, activity.id)]?.let { runCatching { targetVersionFromJson(it.target) }.getOrNull() }
                val comparison = when {
                    target != null -> planComparison(target.routine, listOf(activity), catalogue)
                    linked != null -> comparisonOf(linked.session, activity, catalogue)
                    else -> null
                }
                if (comparison == null) {
                    val done = activity.workout?.effectiveEntries().orEmpty().filter { e -> e.sets.any { it.counts } }.map { it.exerciseRef } +
                        activity.recordings.mapNotNull { it.movement }
                    if (done.any(profile::includes)) row(day, number, "none", null, null, null, null, null, null)
                    continue
                }
                // A dated endurance session has totals over all its movements, so it is shown in full or not at all.
                val lines = if (target == null && linked!!.session.kind != SessionKind.STRENGTH) {
                    comparison.lines.takeIf { activity.recordings.all { profile.includes(it.movement.orEmpty()) } }.orEmpty()
                } else comparison.lines.filter { profile.includes(it.subject) }
                if (lines.isEmpty()) continue
                val name = if (target != null) plan(target.template ?: target.routine.name, target.routine.name)
                    else plan(linked!!.planId, linked.session.title)
                val version = if (target != null) target.version?.number else linked!!.planRevision
                for (line in lines) row(day, number, name, version, subject(line.subject), line.quantity,
                    TableCsv.number(line.planned), TableCsv.number(line.actual), line.unit)
            }
        }
    }

    private suspend fun CoachExport.signals(session: SessionEntity, index: Int) {
        val start = session.startUtcMs
        val end = session.endUtcMs ?: return
        val id = session.id
        if (Share.HR in fields && dao.hrSampleCount(id) > 0) table("hr-$index.csv", "session,offset_ms,bpm,contact") {
            for (sample in dao.hrThrough(id, end)) if (sample.utcMs >= start) {
                row(index, sample.utcMs - start, sample.bpm, sample.contact)
            }
        }
        if (Share.GPS in fields && dao.locationFixCount(id) > 0) table("gps-$index.csv", "session,offset_ms,latitude,longitude,altitude_m") {
            for (fix in dao.fixesThrough(id, end)) if (fix.utcMs >= start) {
                row(index, fix.utcMs - start, fix.latitude, fix.longitude, fix.altitudeM)
            }
        }
        if (Share.ECG in fields) {
            val file = RawSignalFile.list(context.filesDir, id).firstOrNull { it.channel == RawChannel.ECG }
            if (file != null) ecg(context.filesDir, file, index, start, end)
        }
        if (Share.DFA in fields) {
            val events = dao.events(id)
            if (!DfaRamp.guided(events)) return
            val recording = DfaRecording(session, SessionSummaries.timeline(session, events, start).active, true)
            if (recording.defaultTo - recording.defaultFrom < Dfa.WINDOW_MS) return
            val result = analyseRamp(dao, recording, recording.defaultFrom, recording.defaultTo)
            table("dfa-$index.csv", "session,offset_ms,alpha1,quality,mean_bpm,lt1_bpm,lt2_bpm") {
                for (window in result.windows) row(index, window.midMs - start, window.alpha, window.quality,
                    window.meanBpm, result.first.bpm, result.second.bpm)
            }
        }
    }
}

internal suspend fun CoachExport.ecg(filesDir: File, file: RawSignalFile, index: Int, start: Long, end: Long) {
    table("ecg-$index.csv", "session,sensor_offset_ns,ecg_uV") {
        val job = currentCoroutineContext()
        var origin: Long? = null
        file.open(filesDir).buffered().use { input ->
            val valid = RawStreamCodec.visit(input, file.bytes, onHeader = {
                require(it["channel"] == "ecg" && it["codec"] == RawStreamCodec.CODEC)
            }) { frame ->
                job.ensureActive()
                if (frame.receivedUtcMs in start..end) for ((i, stamp) in frame.sensorTimestampsNs.withIndex()) {
                    if (origin == null) origin = stamp
                    row(index, stamp - requireNotNull(origin), frame.values.single()[i])
                }
            }
            check(valid == file.bytes)
        }
    }
}
