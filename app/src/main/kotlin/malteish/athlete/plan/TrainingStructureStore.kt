package malteish.athlete.plan

import androidx.room3.withWriteTransaction
import java.time.LocalDate
import java.time.ZoneId
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.LINK_QUOTA
import malteish.athlete.data.PlanLinkEntity
import malteish.athlete.data.SessionEntity
import malteish.athlete.data.SessionEventEntity
import malteish.athlete.data.SettingEntity
import malteish.athlete.data.StrengthCorrectionEntity
import malteish.athlete.data.StrengthRows
import malteish.athlete.data.StrengthWorkoutEntity
import malteish.athlete.data.TrainingPart
import malteish.athlete.data.TrainingSpan
import malteish.athlete.data.decodeTrainingOrder
import malteish.athlete.data.saveTrainingOrder
import malteish.athlete.data.timeEditKey
import malteish.athlete.data.toData
import malteish.athlete.data.trainingExtrasKey
import malteish.athlete.data.trainingOrderKey
import malteish.athlete.recording.H10_SOURCE
import malteish.athlete.recording.SessionState
import malteish.athlete.recording.SessionSummaries
import malteish.athlete.recording.Uuid7
import malteish.athlete.strength.StrengthField
import malteish.athlete.strength.WorkoutState

/** All writes, including child summaries and the settlement of old and new plan references, share one transaction. */
internal class TrainingStructureStore(
    private val db: AppDatabase,
    private val weeks: StoredWeekUpdater,
    private val rawBytes: (String) -> Long,
) {
    private val timeline = db.unifiedDao()
    private val sessions = db.sessionDao()
    private val strength = db.strengthDao()
    private fun id() = Uuid7.generate(weeks.now())

    // PlanDao.all uses Room’s @Transaction writer connection. The preview issues SELECTs only.
    suspend fun open(ref: ActivityRef, merge: Boolean): StructureChoices? = db.withWriteTransaction {
        read(ref, merge)
    }

    private suspend fun read(ref: ActivityRef, merge: Boolean): StructureChoices? {
        val refs = timeline.finishedRefs().map { ActivityRef(it.kind, it.id) }
        val index = refs.indexOf(ref)
        if (index < 0) return null
        val links = db.planDao().links().groupBy { ActivityRef(it.activityKind, it.activityId) }
        val plans = loadPlanData(db, weeks.now())
        suspend fun load(key: ActivityRef) = source(key, links[key].orEmpty(), plans)
        val neighbours = if (merge) listOfNotNull(refs.getOrNull(index - 1), refs.getOrNull(index + 1)) else emptyList()
        return StructureChoices(load(ref), neighbours.map { load(it) })
    }

    private suspend fun source(ref: ActivityRef, links: List<PlanLinkEntity>, plans: PlanData): StructureSource {
        val id = ref.id
        val gym = ref.kind == ACTIVITY_STRENGTH
        val parts = if (gym) timeline.partsOf(id).sortedBy { it.sessionId }.map {
            recording(requireNotNull(sessions.session(it.sessionId)), it)
        } else listOf(recording(requireNotNull(sessions.session(id)), null))
        val header = if (gym) requireNotNull(strength.workout(id)) else with(parts.single().row) {
            StrengthWorkoutEntity(id, WorkoutState.FINISHED.id, startUtcMs, endUtcMs, timeZone, localDate, null, null, null, manual)
        }
        val edited = if (gym) timeline.hasTimeEdit(id) else db.settingDao().get(timeEditKey(id, false)) != null
        val entries = if (gym) strength.entriesOf(id) else emptyList()
        val byEntry = if (gym) timeline.setsOf(id).groupBy { it.entryId } else emptyMap()
        val sets = entries.flatMap { byEntry[it.id].orEmpty() }
        val spans = if (gym) timeline.history(id) else emptyList()
        val start = header.startUtcMs
        val end = header.endUtcMs ?: start
        val moves = parts.filter { it.movement }.sortedBy { it.start }
        val auto = if (links.isEmpty()) plans.quotaCount(ref.kind, id) else null
        // An automatic match would disappear as soon as a free movement becomes a child. Pin exactly that quota.
        val pinned = auto?.let {
            plans.quotas.pin(it.planId, it.quotaKey, LocalDate.parse(header.localDate), CountedBy.AUTOMATIC)?.copy(pinnedAtUtcMs = 0)
        }
        val problem = when {
            !header.startKnown || header.endUtcMs == null -> StructureProblem.INVALID
            edited -> StructureProblem.TIME_EDIT
            end <= start || header.state != WorkoutState.FINISHED.id -> StructureProblem.INVALID
            runCatching { ZoneId.of(header.timeZone) }.isFailure -> StructureProblem.INVALID
            parts.any { it.row.state != SessionState.FINISHED.name || it.end < it.start } -> StructureProblem.INVALID
            parts.any { it.start < start || it.end > end } -> StructureProblem.OUTSIDE_PARENT
            moves.zipWithNext().any { (a, b) -> a.end > b.start } -> StructureProblem.OVERLAP
            spans.any { it.endMs == null || it.startMs < start || it.endMs > end || it.endMs < it.startMs } -> StructureProblem.INVALID
            byEntry.keys.any { key -> entries.none { it.id == key } } -> StructureProblem.INVALID
            links.count { it.revokedUtcMs == null } > 1 || (auto != null && pinned == null) -> StructureProblem.TWO_PLANS
            plans.unreadableWeeks.isNotEmpty() -> StructureProblem.INVALID
            sets.isEmpty() && moves.isEmpty() -> StructureProblem.NO_CONTENT
            else -> null
        }
        val corrections = if (gym) timeline.correctionsOf(id) else emptyList()
        val exerciseRefs = entries.map { it.exerciseRef } + corrections.filter { it.field == StrengthField.EXERCISE.id }.mapNotNull { it.value }
        return StructureSource(
            ref, header, parts, entries, sets, corrections, spans,
            if (gym) timeline.snapshot(id) else null, links, pinned, db.settingDao().get(trainingExtrasKey(id, gym)),
            if (gym) decodeTrainingOrder(db.settingDao().get(trainingOrderKey(id))) else emptyList(),
            exerciseRefs.distinct().associateWith { plans.catalog.exercise(it)?.name ?: it }, problem,
        )
    }

    /** Resolve placeholders and any cards added since the last drag before changing their owners or IDs. */
    private fun StructureSource.cardKeys(): List<String> {
        val workout = StrengthRows(workouts = listOf(header), entries = entries, sets = sets).toData().workouts.single()
        return trainingRows(workout.entries, moves.map { Move(it.row.id, it.start, it.part?.step) }, order = rowOrder).map { it.key }
    }

    private suspend fun recording(row: SessionEntity, part: TrainingPart?): StructureRecording {
        val id = row.id
        val events = timeline.boundaries(id)
        val corrections = sessions.corrections(id)
        val problem = when {
            row.program != null || events.any { it.type == "STEP" || it.type == "PROGRAM_DONE" } -> StructureProblem.PROGRAM
            events.any { it.detail == H10_SOURCE || it.type == "RECOVERY_START" } -> StructureProblem.SOURCE
            timeline.testSource(id) -> StructureProblem.TEST
            sessions.rawStreams(id).isNotEmpty() || rawBytes(id) > 0L -> StructureProblem.RAW
            corrections.any { it.row.field !in listOf("NOTE", "RPE") } || timeline.hasMachineData(id) -> StructureProblem.TOTAL
            (sessions.summary(id)?.distanceM ?: 0.0) > 0 && sessions.locationFixCount(id) == 0L -> StructureProblem.TOTAL
            events.zipWithNext().any { (a, b) -> a.utcMs > b.utcMs } -> StructureProblem.INVALID
            row.lastSeq == Long.MAX_VALUE -> StructureProblem.INVALID
            else -> null
        }
        return StructureRecording(row, part, events, corrections, problem)
    }

    /** Re-read everything that decided the preview under the writer lock. Two taps cannot apply the same edit twice. */
    suspend fun split(preview: Division): Boolean = weeks.change {
        val ref = preview.source.ref
        val source = read(ref, merge = false)?.source ?: return@change false
        val split = source.divide(preview.at, preview.after, preview.planSecond)
        if (split != preview || split.problem != null) return@change false
        val next = ActivityRef(ref.kind, id())
        if (source.strength) splitWorkout(split, next.id)
        else splitRecording(source.recordings.single(), split.at, next.id)
        val link = source.link ?: source.automatic?.let { pin(it, ref) }
        // A revoked row retains the prescription as context without completing the same target twice.
        val context = link ?: source.links.lastOrNull()
        if (split.planSecond) timeline.moveLinks(ref.kind, ref.id, next.kind, next.id)
        if (context != null) {
            val now = weeks.now()
            val unlinked = if (split.planSecond) ref else next
            strength.insertPlanLink(context.copy(id = id(), activityId = unlinked.id, createdUtcMs = now, revokedUtcMs = now))
        }
        activity(ref.kind, ref.id)
        activity(next.kind, next.id)
        true
    }

    private suspend fun pin(target: QuotaTarget, ref: ActivityRef): PlanLinkEntity {
        val now = weeks.now()
        val row = PlanLinkEntity(
            id(), ref.id, ref.kind, target.planId, target.quotaKey, target.quotaInternalId,
            target.copy(pinnedAtUtcMs = now).toJson(), now, null, LINK_QUOTA,
        )
        strength.insertPlanLink(row)
        return row
    }

    private suspend fun splitWorkout(split: Division, next: String) {
        val source = split.source
        val at = split.at
        val first = source.header
        timeline.updateHeader(first.copy(endUtcMs = at))
        strength.insertWorkout(first.copy(id = next, startUtcMs = at, localDate = source.localDate(at), note = null))
        source.routine?.let { timeline.save(listOf(it.copy(id = id(), workoutId = next))) }

        val leftEntries = source.sets.filterNot { it.id in split.rightSets }.map { it.entryId }.toMutableSet()
        val right = source.sets.filter { it.id in split.rightSets }
        val rightEntries = right.map { it.entryId }.toMutableSet()
        for (span in source.spans) {
            val entry = span.entryId ?: continue
            if (span.endMs!! <= at) leftEntries += entry else rightEntries += entry
        }
        // Split an exercise only when it has content on both sides. Each original set and its corrections move once.
        val shared = rightEntries.intersect(leftEntries).associateWith { id() }
        val moved = rightEntries - leftEntries
        val entries = source.entries.filter { it.id in rightEntries }
        timeline.moveEntries(entries.filter { it.id in moved }.map { it.copy(workoutId = next) })
        strength.insertEntries(entries.filter { it.id in shared }.map { it.copy(workoutId = next, id = shared.getValue(it.id)) })
        timeline.moveSets(right.map { it.copy(workoutId = next, entryId = shared[it.entryId] ?: it.entryId) })
        timeline.moveCorrections(source.corrections.filter { it.targetId in split.rightSets || it.targetId in moved }
            .map { it.copy(workoutId = next) })
        strength.insertCorrections(source.corrections.filter { it.targetId in shared }.map {
            it.copy(id = id(), workoutId = next, targetId = shared.getValue(it.targetId))
        })
        val changed = mutableListOf<TrainingSpan>()
        for (span in source.spans) {
            if (span.endMs!! <= at) continue
            val tail = span.copy(workoutId = next, entryId = shared[span.entryId] ?: span.entryId)
            if (span.startMs >= at) changed += tail
            else {
                check(span.entryId == null)
                changed += span.copy(endMs = at)
                changed += tail.copy(id = id(), startMs = at)
            }
        }
        timeline.saveSpans(changed)
        val movedCards = moved.mapTo(mutableSetOf()) { TrainingRow.Sets(it).key }
        val copies = shared.entries.associateTo(mutableMapOf()) { TrainingRow.Sets(it.key).key to TrainingRow.Sets(it.value).key }
        for (recording in source.recordings) {
            val part = requireNotNull(recording.part)
            val key = TrainingRow.Moved(part.sessionId).key
            if (recording.start >= at) {
                timeline.movePart(part.copy(workoutId = next))
                movedCards += key
            } else if (recording.crosses(at)) {
                val newSession = id()
                splitRecording(recording, at, newSession)
                timeline.insertPart(part.copy(workoutId = next, sessionId = newSession))
                copies[key] = TrainingRow.Moved(newSession).key
            }
        }
        if (source.rowOrder.isNotEmpty()) {
            val keys = source.cardKeys()
            db.settingDao().saveTrainingOrder(first.id, keys.filterNot { it in movedCards })
            db.settingDao().saveTrainingOrder(next, keys.mapNotNull { copies[it] ?: it.takeIf(movedCards::contains) })
        }
    }

    /** Partition original rows by their measurement time. Only the two synthetic boundaries are new events. */
    private suspend fun splitRecording(recording: StructureRecording, at: Long, next: String) {
        val row = recording.row
        val id = row.id
        val date = java.time.Instant.ofEpochMilli(at).atZone(ZoneId.of(row.timeZone)).toLocalDate()
        val seq = maxOf(row.lastSeq, recording.boundaries.maxOfOrNull { it.seq } ?: 0L)
        val left = row.copy(endUtcMs = at, lastPersistedUtcMs = at, lastSeq = Math.addExact(seq, 1L))
        val right = row.copy(id = next, startUtcMs = at, localDate = date.toString(), lastSeq = seq)
        timeline.shortenRecording(left)
        sessions.insertSession(right)
        val boundary = recording.boundaries.firstOrNull { it.utcMs == at && it.type in listOf("RESUME", "CONTINUE") }?.seq
            ?: recording.boundaries.lastOrNull { it.utcMs == at && it.type == "LAP" }?.seq?.plus(1) ?: 0L
        timeline.splitEvents(id, next, at, boundary)
        timeline.splitPulse(id, next, at, 0)
        timeline.splitFixes(id, next, at, boundary)
        timeline.insertBoundaries(listOf(
            SessionEventEntity(id, left.lastSeq, "STOP", at, -1, "split.v1"),
            SessionEventEntity(next, 0, "START", at, -1, "split.v1"),
        ))
        val summaries = listOf(left, right).map { part ->
            SessionSummaries.summaryOf(
                part, sessions.events(part.id), sessions.hrSamples(part.id), sessions.locationFixes(part.id),
                sessions.corrections(part.id), weeks.now(),
            )
        }
        check(summaries.sumOf { it.activeMs } == recording.active.sumOf { it.interval.lengthMs })
        for (summary in summaries) sessions.upsertSummary(summary)
    }

    suspend fun merge(preview: Combination): Boolean = weeks.change {
        val fresh = read(preview.selected.ref, merge = true) ?: return@change false
        val other = fresh.neighbours.singleOrNull { it.ref == preview.neighbour.ref } ?: return@change false
        val merge = Combination(fresh.source, other)
        if (merge != preview || merge.problem != null) return@change false
        val keep = listOf(fresh.source, other).firstOrNull { it.strength }
        val owner = keep?.ref?.id ?: id()
        val ref = ActivityRef(ACTIVITY_STRENGTH, owner)
        val both = merge.both
        val header = merge.first.header.copy(
            id = owner, endUtcMs = merge.last.end, note = merge.note,
            manual = both.any { it.header.manual },
            templateId = both.firstNotNullOfOrNull { it.header.templateId },
            bodyWeightG = both.firstNotNullOfOrNull { it.header.bodyWeightG },
        )
        if (keep == null) strength.insertWorkout(header) else timeline.updateHeader(header)
        var position = 0
        var group = 0
        for (source in both) {
            activity(source.ref.kind, source.ref.id)
            val groups = mutableMapOf<Int, Int>()
            timeline.moveEntries(source.entries.map { entry ->
                entry.copy(workoutId = owner, position = position++, supersetGroup = entry.supersetGroup?.let {
                    groups.getOrPut(it) { ++group }
                })
            })
            if (source.ref != ref) {
                timeline.moveLinks(source.ref.kind, source.ref.id, ref.kind, owner)
                timeline.moveSets(source.sets.map { it.copy(workoutId = owner) })
                timeline.moveCorrections(source.corrections.map {
                    it.copy(workoutId = owner, targetId = if (it.targetId == source.ref.id) owner else it.targetId)
                })
            }
            source.automatic?.let { pin(it, ref) }
            val extras = source.extras
            if (extras != null && source.ref != ref) {
                db.settingDao().put(SettingEntity(trainingExtrasKey(owner, true), extras))
                db.settingDao().remove(trainingExtrasKey(source.ref.id, source.strength))
            }
            for (recording in source.recordings) {
                val part = recording.part
                if (part != null) timeline.movePart(part.copy(workoutId = owner))
                else timeline.insertPart(TrainingPart(recording.row.id, owner, false, recording.row.sensorId != null, "main"))
            }
            if (source.legacyTime) {
                // In the old format only the total strength time is known. Carry it as one block.
                val block = TrainingSpan(STRENGTH_BLOCK + id(), owner, source.sets.first().entryId, source.start, source.end)
                timeline.saveSpans(listOf(block))
            } else if (source.ref != ref) timeline.saveSpans(source.spans.map { it.copy(workoutId = owner) })
        }
        if (merge.gap > 0) timeline.saveSpans(listOf(TrainingSpan(id(), owner, null, merge.first.end, merge.last.start)))
        // Ratings refer to the original durations. Retain the history, require a new rating for the combined duration.
        if (both.any { it.strength && it.rating != null }) {
            strength.insertCorrections(listOf(StrengthCorrectionEntity(id(), owner, owner, StrengthField.RPE.id, null, weeks.now(), null)))
        }
        val routine = keep?.routine ?: both.firstNotNullOfOrNull { it.routine }
        if (routine != null && routine.workoutId != owner) timeline.save(listOf(routine.copy(workoutId = owner)))
        if (both.any { it.rowOrder.isNotEmpty() }) db.settingDao().saveTrainingOrder(owner, both.flatMap { it.cardKeys() })
        for (source in both.filter { it.strength && it.ref != ref }) {
            timeline.removeSnapshot(source.ref.id)
            db.settingDao().remove(trainingOrderKey(source.ref.id))
            strength.deleteWorkoutRow(source.ref.id)
        }
        activity(ref.kind, owner)
        true
    }
}
