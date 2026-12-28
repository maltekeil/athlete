package malteish.athlete.history

import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.toExercise
import malteish.athlete.data.toRows
import malteish.athlete.plan.ACTIVITY_ENDURANCE
import malteish.athlete.plan.ACTIVITY_STRENGTH
import malteish.athlete.plan.StoredWeekUpdater
import malteish.athlete.recording.SessionSummaries
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.StrengthData

internal data class HistoryBatch(val fresh: List<HistoryItem>, val unchanged: Int) {
    val workouts = fresh.count { it.row.content == null }
    val journal = fresh.count { it.journal }
    val incomplete = fresh.size - workouts - journal
}

class HistoryStore @Inject constructor(private val db: AppDatabase, private val weeks: StoredWeekUpdater) {
    val archive = db.historyDao()

    internal suspend fun preview(text: String): HistoryBatch {
        val catalogue = Catalogue(db.strengthDao().exercises().mapNotNull { it.toExercise() })
        val items = withContext(Dispatchers.Default) { readHistory(text, catalogue, System.currentTimeMillis()) }
        return checkIds(items)
    }

    private suspend fun checkIds(items: List<HistoryItem>): HistoryBatch {
        val fresh = items.filter {
            when (archive.fingerprint(it.row.id)) {
                null -> true
                it.row.fingerprint -> false
                else -> throw HistoryError(it.row.id, conflict = true)
            }
        }
        return HistoryBatch(fresh, items.size - fresh.size)
    }

    /** Recheck inside the same transaction as the native rows, calendar and plan balances. */
    internal suspend fun save(preview: HistoryBatch): HistoryBatch = weeks.change {
        val batch = checkIds(preview.fresh)
        val workouts = batch.fresh.mapNotNull { it.strength }
        if (workouts.isNotEmpty()) {
            db.strengthDao().insertAll(StrengthData(workouts = workouts).toRows())
            workouts.forEach { activity(ACTIVITY_STRENGTH, it.id) }
        }
        for (item in batch.fresh) {
            val rows = item.endurance ?: continue
            db.sessionDao().insertManual(rows.session, rows.events, rows.corrections)
            val corrections = db.sessionDao().corrections(rows.session.id)
            db.sessionDao().upsertSummary(
                SessionSummaries.summaryOf(rows.session, rows.events, emptyList(), emptyList(), corrections, System.currentTimeMillis()),
            )
            activity(ACTIVITY_ENDURANCE, rows.session.id)
        }
        archive.insert(batch.fresh.map { it.row })
        batch.copy(unchanged = batch.unchanged + preview.unchanged)
    }
}
