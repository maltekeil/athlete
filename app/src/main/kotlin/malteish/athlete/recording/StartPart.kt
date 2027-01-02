package malteish.athlete.recording

import android.util.Log
import androidx.room3.withWriteTransaction
import kotlinx.coroutines.CancellationException
import malteish.athlete.data.AppDatabase
import malteish.athlete.data.PlanLinkEntity
import malteish.athlete.data.RoutineRow
import malteish.athlete.data.SessionEntity
import malteish.athlete.data.StrengthEntryEntity
import malteish.athlete.data.StrengthWorkoutEntity
import malteish.athlete.data.TrainingPart
import malteish.athlete.plan.Routine
import malteish.athlete.strength.templateMarker

internal enum class PartStart { STARTED, BUSY, SESSION_TAKEN }

/**
 * Writes the recording [session] as the part [part] of a training, in one transaction. If [isNew], the training is
 * created with it, with the exercises of the template [routineId], and [link] to a planned session or a quota belongs
 * to that training as a whole: whatever is added later, it counts once, when the training is finished. A dated session
 * another training holds already writes nothing.
 */
internal suspend fun AppDatabase.startPart(
    session: SessionEntity, part: TrainingPart, isNew: Boolean, link: PlanLinkEntity? = null, routineId: String? = null,
    allowed: suspend () -> Boolean = { true },
): PartStart {
    require(link == null || isNew) { "only a new training takes a plan target" }
    val owner = part.workoutId
    val now = session.startUtcMs
    return withWriteTransaction {
        val current = strengthDao().activeWorkout()
        if (current?.id != owner.takeUnless { isNew } || unifiedDao().pending(owner) || !allowed()) return@withWriteTransaction PartStart.BUSY
        if (link != null && strengthDao().taken(link)) return@withWriteTransaction PartStart.SESSION_TAKEN
        if (isNew) {
            strengthDao().insertWorkout(StrengthWorkoutEntity(owner, "active", now, null, session.timeZone, session.localDate, null, null, null))
            // Should the link row fail, the recording still starts, without a link.
            if (link != null) try {
                strengthDao().insertPlanLink(link)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("StartPart", "plan link", e)
            }
            routineId?.let { key ->
                val routine = Routine.decode(requireNotNull(unifiedDao().routine(key)).content).copy(dates = emptyList())
                unifiedDao().save(listOf(RoutineRow(Uuid7.generate(now), owner, routine.encode(), versionId = key)))
                strengthDao().insertEntries(
                    routine.exercises.filter { it.exercise != null }.mapIndexed { index, item ->
                        StrengthEntryEntity(Uuid7.generate(now), owner, index, item.exercise!!, item.group, null, templateMarker(index))
                    },
                )
            }
        } else if (!part.pulseOnly) unifiedDao().close(owner, now)
        sessionDao().insertSession(session)
        unifiedDao().insertPart(part)
        PartStart.STARTED
    }
}
