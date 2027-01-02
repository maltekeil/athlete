package malteish.athlete.plan

import malteish.athlete.data.RoutineRow
import malteish.athlete.data.UnifiedDao

/** A template stored before versions were kept may have been trained without a trace, so it counts as trained. */
private suspend fun UnifiedDao.keep(version: RoutineRow): Boolean = version.fromMs == null || trained(version.id)

/**
 * Stores [routine], as the version following [replaces] or as a template of its own. The version it follows goes to the
 * archive unchanged. Only without [always] may a change be written into it directly: while nobody has trained it, or if
 * just the days differ, which are appointments and not part of what the plan asks for. Runs inside a write transaction.
 */
internal suspend fun UnifiedDao.saveTemplate(routine: Routine, replaces: String?, always: Boolean, newId: String, nowUtcMs: Long) {
    val old = replaces?.let { routine(it) }?.takeIf { it.untilMs == null }
    if (old != null && !always && (Routine.decode(old.content).copy(dates = routine.dates) == routine || !keep(old))) {
        rewriteRoutine(old.id, routine.encode())
        return
    }
    save(listOf(RoutineRow(newId, null, routine.encode(), fromMs = nowUtcMs)))
    if (old != null) archive(old.id, nowUtcMs, newId)
}

/** Takes a template out of use. It is only erased if nobody has trained it. Runs inside a write transaction. */
internal suspend fun UnifiedDao.removeTemplate(id: String, nowUtcMs: Long) {
    val version = routine(id)?.takeIf { it.untilMs == null } ?: return
    if (keep(version)) archive(id, nowUtcMs, null)
    else {
        deleteRoutine(id)
        forgetNext(id)
    }
}
