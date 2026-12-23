package malteish.athlete.recording

import malteish.athlete.data.TrainingSpan

/** An explicit switch applies to this workout's sets, including changes of exercise.
 * The recording process owns the choice. A new workout or a process restart never opts in. */
internal data class StrengthPulseChoice(val workoutId: String, val enabled: Boolean)

internal fun StrengthPulseChoice?.forWorkout(id: String): Boolean? =
    this?.takeIf { it.workoutId == id }?.enabled

internal fun wantsStrengthPulse(owner: String, open: List<TrainingSpan>, choice: StrengthPulseChoice?): Boolean =
    open.none { it.entryId == null } && (choice.forWorkout(owner) ?: open.any { it.pulse })
