package malteish.athlete.plan

import java.time.Instant
import java.time.ZoneId
import malteish.athlete.data.LINK_QUOTA
import malteish.athlete.data.PlanLinkEntity
import malteish.athlete.data.RoutineRow
import malteish.athlete.data.SessionEntity
import malteish.athlete.data.SessionEventEntity
import malteish.athlete.data.StoredCorrection
import malteish.athlete.data.StrengthCorrectionEntity
import malteish.athlete.data.StrengthEntryEntity
import malteish.athlete.data.StrengthSetEntity
import malteish.athlete.data.StrengthWorkoutEntity
import malteish.athlete.data.TrainingPart
import malteish.athlete.data.TrainingSpan
import malteish.athlete.data.toCorrection
import malteish.athlete.data.toLoggedSet
import malteish.athlete.recording.CorrectionField
import malteish.athlete.recording.CorrectionLayer
import malteish.athlete.recording.completedSpans
import malteish.athlete.recording.toTimed
import malteish.athlete.strength.StrengthCorrections
import malteish.athlete.strength.StrengthField

internal const val STRENGTH_BLOCK = "strength-block.v1/"

internal enum class StructureProblem {
    CHANGED, TIME_EDIT, OVERLAP, OUTSIDE_PARENT, TWO_PLANS, TWO_TEMPLATES, WEIGHT, INVALID, NO_CONTENT, NOTE_LENGTH,
    BAD_CUT, DROP, EXTRAS, LAPS, RAW, TOTAL, PROGRAM, TEST, SOURCE, NO_ACTIVE, STORAGE,
}

/** A recording stays intact unless the chosen cut actually runs through it. */
internal data class StructureRecording(
    val row: SessionEntity,
    val part: TrainingPart?,
    val boundaries: List<SessionEventEntity>,
    val corrections: List<StoredCorrection>,
    val cannotDivide: StructureProblem?,
) {
    val start get() = row.startUtcMs
    val end get() = row.endUtcMs ?: start
    val movement get() = part?.pulseOnly != true
    val active = completedSpans(boundaries.mapNotNull { it.toTimed() }, start, end, row.manual)
    val rating = CorrectionLayer(corrections.mapNotNull { it.toCorrection() }).active(CorrectionField.RPE)
    fun crosses(at: Long) = start < at && at < end
    fun problem(at: Long): StructureProblem? = when {
        !crosses(at) -> null
        cannotDivide != null -> cannotDivide
        // Recorded lap distances are cumulative counters from the original start.
        boundaries.any { it.type == "LAP" && it.utcMs > at && (it.detail?.toDoubleOrNull() ?: 0.0) != 0.0 } -> StructureProblem.LAPS
        active.none { at in it.interval } || active.none { it.interval.startMs < at } -> StructureProblem.NO_ACTIVE
        else -> null
    }
}

/** Full structural input to a preview. Samples and raw payloads are never loaded for the picker. */
internal data class StructureSource(
    val ref: ActivityRef,
    val header: StrengthWorkoutEntity,
    val recordings: List<StructureRecording>,
    val entries: List<StrengthEntryEntity>,
    val sets: List<StrengthSetEntity>,
    val corrections: List<StrengthCorrectionEntity>,
    val spans: List<TrainingSpan>,
    val routine: RoutineRow?,
    val links: List<PlanLinkEntity>,
    val automatic: QuotaTarget?,
    val extras: String?,
    val rowOrder: List<String>,
    val exerciseNames: Map<String, String>,
    val problem: StructureProblem?,
) {
    val start get() = header.startUtcMs
    val end get() = header.endUtcMs ?: start
    val strength get() = ref.kind == ACTIVITY_STRENGTH
    val moves = recordings.filter { it.movement }
    val legacyTime = strength && spans.isEmpty() && moves.isEmpty()
    val manualOrder = legacyTime && sets.isNotEmpty() && sets.all { it.addedLater || header.manual }
    val link = links.singleOrNull { it.revokedUtcMs == null }
    val assigned get() = link != null || automatic != null
    val planName get() = link?.let {
        runCatching {
            if (it.targetType == LINK_QUOTA) quotaTargetFromJson(it.target).quota.title
            else targetVersionFromJson(it.target).session.title
        }.getOrDefault(it.sessionKey)
    } ?: automatic?.quota?.title
    private val layer = StrengthCorrections(corrections.mapNotNull { it.toCorrection() })
    val rating = if (strength) layer.active(ref.id, StrengthField.RPE)?.value else recordings.single().rating?.value
    private val effective = sets.associate { it.id to layer.effective(it.toLoggedSet(), it.position) }
    val counted = sets.filter { effective.getValue(it.id).counts }
    fun name(entryId: String): String {
        val ref = layer.active(entryId, StrengthField.EXERCISE)?.value ?: entries.first { it.id == entryId }.exerciseRef
        return exerciseNames[ref] ?: ref
    }
    val suggestions: List<Long> = buildSet {
        addAll(spans.filter { it.id.startsWith(STRENGTH_BLOCK) }.mapNotNull { it.endMs })
        addAll(moves.map { it.end })
        addAll(moves.map { it.start })
        addAll(counted.filterNot { it.addedLater || header.manual }.map { it.confirmedUtcMs })
        for (movement in moves) addAll(movement.boundaries.filter { it.type in listOf("LAP", "RESUME", "CONTINUE") }.map { it.utcMs })
    }.filter { it > start && it < end }.sorted()

    /** Named spans belong to their set, so a cut may touch but never bisect one. */
    fun divide(at: Long, after: Int? = null, planSecond: Boolean = false): Division {
        fun blocked(reason: StructureProblem) = Division(this, at, after, emptySet(), reason)
        problem?.let { return blocked(it) }
        if (at <= start || at >= end) return blocked(StructureProblem.BAD_CUT)
        if (manualOrder && (after == null || after !in 1 until sets.size)) return blocked(StructureProblem.BAD_CUT)
        if (!manualOrder && at !in suggestions && moves.none { it.crosses(at) }) return blocked(StructureProblem.BAD_CUT)
        if (spans.any { it.entryId != null && it.startMs < at && it.endMs!! > at }) return blocked(StructureProblem.BAD_CUT)
        recordings.firstNotNullOfOrNull { it.problem(at) }?.let { return blocked(it) }
        val right = if (manualOrder) {
            sets.drop(requireNotNull(after))
        } else {
            // A later addition has no exercise timestamp. Keep it with its exercise when that is unambiguous.
            val leftEntries = sets.filter { !it.addedLater && it.confirmedUtcMs <= at }.map { it.entryId }.toSet()
            val rightEntries = sets.filter { !it.addedLater && it.confirmedUtcMs > at }.map { it.entryId }.toMutableSet()
            rightEntries += spans.filter { it.startMs >= at }.mapNotNull { it.entryId }
            sets.filter {
                if (it.addedLater) it.entryId in rightEntries && it.entryId !in leftEntries
                else it.confirmedUtcMs > at
            }
        }
        val rightIds = right.mapTo(hashSetOf()) { it.id }
        // Avoid accidentally re-enabling the old full-duration fallback for untimed sets in a mixed training.
        if (!legacyTime) {
            val leftTimed = moves.any { it.start < at } || spans.any { it.startMs < at || it.endMs!! <= at }
            val rightTimed = moves.any { it.end > at } || spans.any { it.endMs!! > at }
            if (!leftTimed || !rightTimed) return blocked(StructureProblem.NO_CONTENT)
        }
        if (counted.none { it.id !in rightIds } && moves.none { it.start < at }) return blocked(StructureProblem.NO_CONTENT)
        if (counted.none { it.id in rightIds } && moves.none { it.end > at }) return blocked(StructureProblem.NO_CONTENT)
        // Keep the whole drop sequence with its parent, also after a flag correction.
        for (group in sets.groupBy { it.entryId }.values) {
            for ((a, b) in group.zipWithNext()) {
                val separated = (a.id in rightIds) != (b.id in rightIds)
                if (separated && (b.dropSet || effective.getValue(b.id).flags.drop)) return blocked(StructureProblem.DROP)
            }
        }
        return Division(this, at, after, rightIds, null, planSecond && assigned)
    }

    fun localDate(at: Long): String = Instant.ofEpochMilli(at).atZone(ZoneId.of(header.timeZone)).toLocalDate().toString()
}

internal data class Division(
    val source: StructureSource,
    val at: Long,
    val after: Int?,
    val rightSets: Set<String>,
    val problem: StructureProblem?,
    val planSecond: Boolean = false,
) {
    val splitsRecording get() = source.recordings.any { it.crosses(at) }
}

internal data class Combination(val selected: StructureSource, val neighbour: StructureSource) {
    val first = if (selected.start <= neighbour.start) selected else neighbour
    val last = if (first === selected) neighbour else selected
    val both = listOf(first, last)
    val gap = last.start - first.end
    val note = both.mapNotNull { it.header.note }.joinToString("\n\n").ifEmpty { null }
    val problem: StructureProblem? = when {
        selected.problem != null -> selected.problem
        neighbour.problem != null -> neighbour.problem
        gap < 0 -> StructureProblem.OVERLAP
        both.all { it.assigned } -> StructureProblem.TWO_PLANS
        both.all { it.extras != null } -> StructureProblem.EXTRAS
        both.mapNotNull { it.routine?.content }.distinct().size > 1 ||
            both.mapNotNull { it.routine?.versionId }.distinct().size > 1 ||
            both.mapNotNull { it.header.templateId }.distinct().size > 1 ||
            both.any { it.routine != null } && both.any { it.header.templateId != null } -> StructureProblem.TWO_TEMPLATES
        both.mapNotNull { it.header.bodyWeightG }.distinct().size > 1 -> StructureProblem.WEIGHT
        note != null && note.length > CorrectionField.MAX_NOTE_LENGTH -> StructureProblem.NOTE_LENGTH
        else -> null
    }
}

internal data class StructureChoices(val source: StructureSource, val neighbours: List<StructureSource>)
