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
import malteish.athlete.plan.PlanStore
import malteish.athlete.strength.Exercise
import malteish.athlete.recording.SessionSummaries
import malteish.athlete.strength.Catalogue
import malteish.athlete.strength.StrengthData

internal data class HistoryBatch(
    val fresh: List<HistoryItem>,
    val unchanged: Int,
    val definitions: List<Exercise>,
    val newExercises: List<Exercise>,
    val upgrades: Set<String>,
) {
    val workouts = fresh.count { it.row.content == null }
    val journal = fresh.count { it.journal }
    val incomplete = fresh.size - workouts - journal
}

class HistoryStore @Inject constructor(private val db: AppDatabase, private val weeks: StoredWeekUpdater, private val plans: PlanStore) {
    val archive = db.historyDao()

    internal suspend fun preview(text: String): HistoryBatch {
        val catalogue = Catalogue(db.strengthDao().exercises().mapNotNull { it.toExercise() })
        val document = withContext(Dispatchers.Default) { readHistory(text, catalogue, System.currentTimeMillis()) }
        return checkBatch(document.items, document.definitions, catalogue)
    }

    private suspend fun checkBatch(items: List<HistoryItem>, definitions: List<Exercise>, existing: Catalogue): HistoryBatch {
        val additions = definitions.filter { definition ->
            val stored = existing[definition.ref] ?: return@filter true
            if (stored.names != definition.names || stored.profile != definition.profile || stored.loadConvention != definition.loadConvention) {
                throw HistoryError(definition.ref, conflict = true)
            }
            false
        }
        val upgrades = mutableSetOf<String>()
        val fresh = items.filter {
            when (archive.fingerprint(it.row.id)) {
                null -> true
                // Older releases kept some workouts with missing clock times only in the calendar.
                it.row.fingerprint -> (it.strength != null || it.endurance != null) && archive.isCalendarEntry(it.row.id) && upgrades.add(it.row.id)
                else -> throw HistoryError(it.row.id, conflict = true)
            }
        }
        return HistoryBatch(fresh, items.size - fresh.size, definitions, additions, upgrades)
    }

    /** Recheck inside the same transaction as the native rows, calendar and plan balances. */
    internal suspend fun save(preview: HistoryBatch): HistoryBatch = plans.afterClosingWeeks {
        weeks.change { saveLocked(preview) }
    }

    private suspend fun StoredWeekUpdater.Touched.saveLocked(preview: HistoryBatch): HistoryBatch {
        val catalogue = Catalogue(db.strengthDao().exercises().mapNotNull { it.toExercise() })
        val batch = checkBatch(preview.fresh, preview.definitions, catalogue)
        batch.upgrades.forEach { archive.deleteCalendarEntry(it) }
        val workouts = batch.fresh.mapNotNull { it.strength }
        if (workouts.isNotEmpty() || batch.newExercises.isNotEmpty()) {
            db.strengthDao().insertAll(StrengthData(exercises = batch.newExercises, workouts = workouts).toRows())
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
        return batch.copy(unchanged = batch.unchanged + preview.unchanged)
    }
}
