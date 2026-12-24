package malteish.athlete.recording

import malteish.athlete.data.SessionEventEntity

internal fun List<SessionEventEntity>.distanceMarks() =
    filter { it.type == EventType.STEP.name }.mapNotNull { DistanceMark.decode(it.detail) }

/** A shortened session retains its original journal. Ignore marks after the effective end. */
internal fun IntervalProgram.recorded(events: List<SessionEventEntity>, end: Long?) =
    if (!hasDistance) this
    else DistanceSteps(this, events.filter { end == null || it.utcMs <= end }.distanceMarks()).program
