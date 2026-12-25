package malteish.athlete.plan

import androidx.room3.withWriteTransaction
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.saveTrainingOrder

/** Keep the strength log and the mixed list in sync. Hidden, skipped exercises retain their own slots. */
internal suspend fun AppDatabase.reorderTraining(id: String, rows: List<TrainingRow>) = withWriteTransaction {
    val strength = strengthDao()
    check(strength.workout(id) != null)
    check(rows.distinct().size == rows.size)
    val entries = rows.filterIsInstance<TrainingRow.Sets>().map { it.entry }
    val visible = entries.toSet()
    val slots = strength.entriesOf(id).filter { it.id in visible }
    check(slots.size == entries.size)
    val sessions = unifiedDao().partsOf(id).filterNot { it.pulseOnly }.map { it.sessionId }.toSet()
    check(rows.filterIsInstance<TrainingRow.Moved>().map { it.session }.toSet() == sessions)
    slots.forEachIndexed { index, slot ->
        if (slot.id != entries[index]) strength.setEntryPosition(entries[index], slot.position)
    }
    // For strength alone the ordinary entry positions already contain the complete order.
    settingDao().saveTrainingOrder(id, if (rows.size == entries.size) emptyList() else rows.map { it.key })
}
