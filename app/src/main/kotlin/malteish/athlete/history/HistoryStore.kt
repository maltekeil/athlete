package malteish.athlete.history

import javax.inject.Inject
import kotlinx.serialization.json.*
import malteish.athlete.data.DayEntryEntity
import malteish.athlete.data.SettingEntity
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
    val csv: CsvChanges? = null,
) {
    val workouts = fresh.count { it.row.content == null }
    val journal = fresh.count { it.journal } + csv?.notes.orEmpty().size
    val incomplete = fresh.size - workouts - fresh.count { it.journal }
}

class HistoryStore @Inject constructor(private val db: AppDatabase, private val weeks: StoredWeekUpdater, private val plans: PlanStore) {
    val archive = db.historyDao()

    private val sportKey = "history.csv.sports"

    private suspend fun sportsList() = db.settingDao().get(sportKey)?.let {
        Json.parseToJsonElement(it).jsonArray.map { name -> name.jsonPrimitive.content }.toSet()
    }.orEmpty()

    internal suspend fun csv(text: String): CsvDraft {
        val rows = parseHistoryCsv(text)
        val catalogue = Catalogue(db.strengthDao().exercises().mapNotNull { it.toExercise() })
        val days = rows.filter { it.journal != null }.map { it.day }.distinct()
        return CsvDraft(rows, catalogue, sportsList(), days.associateWith { db.dayDao().day(it)?.note }).suggest()
    }

    internal suspend fun preview(draft: CsvDraft): HistoryBatch {
        val locations = linkedMapOf<String, String>()
        val changes = draft.changes()
        val document = draft.document(locations) ?: return HistoryBatch(
            fresh = emptyList(), unchanged = draft.previous.size - changes.notes.size,
            definitions = emptyList(), newExercises = emptyList(), upgrades = emptySet(), csv = changes,
        )
        return try {
            preview(document).copy(csv = changes)
        } catch (error: HistoryError) {
            val index = error.location.substringAfter("$.sessions[", "").substringBefore(']').toIntOrNull()
            val source = locations[error.location] ?: index?.let { locations.values.elementAtOrNull(it) }
            throw HistoryError(source ?: error.location, error.conflict)
        }
    }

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
        preview.csv?.let { csv ->
            for ((day, note) in csv.notes) {
                val current = db.dayDao().day(day)
                if (current?.note != csv.previous[day]) throw HistoryError(day, conflict = true)
                db.dayDao().putDay(DayEntryEntity(day, current?.pause, note, System.currentTimeMillis()))
            }
            if (csv.names.isNotEmpty()) {
                val names = sportsList() + csv.names
                db.settingDao().put(SettingEntity(sportKey, JsonArray(names.map { JsonPrimitive(it) }).toString()))
            }
        }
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
        return batch.copy(csv = preview.csv, unchanged = batch.unchanged + preview.unchanged)
    }
}
