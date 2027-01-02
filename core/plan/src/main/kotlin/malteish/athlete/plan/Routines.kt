package malteish.athlete.plan

import java.time.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Which values a training started from a routine offers for the first set of an exercise. */
@Serializable
enum class Prefill {
    /** What the routine asks for: a plan someone wrote for the coming weeks. */
    @SerialName("plan") PLAN,

    /** What was done the last time: a routine saved from a training often holds outdated loads. */
    @SerialName("last") LAST,
}

/** Ordered exercise prescriptions. A plan may schedule a reusable routine on several local dates.
 * Its appointments carry no assertion about quota credit or completion. */
@Serializable
data class Routine(
    val name: String,
    val exercises: List<RoutineExercise>,
    val dates: List<String> = emptyList(),
    /** Null for the user's own routines, which behave like [Prefill.LAST]. */
    val prefill: Prefill? = null,
) {
    fun validate() {
        require(name.isNotBlank() && name.length <= 200)
        require(exercises.size in 1..MAX_EXERCISES)
        require(dates.size <= MAX_DATES && dates.distinct().size == dates.size)
        dates.forEach { require(LocalDate.parse(it).toString() == it) }
        exercises.forEach { it.validate() }
    }

    fun encode(): String = RoutineExchange.json.encodeToString(serializer(), this)

    companion object {
        const val MAX_EXERCISES = 200
        const val MAX_DATES = 730

        fun decode(text: String): Routine = RoutineExchange.json.decodeFromString(serializer(), text).also { it.validate() }
    }
}

@Serializable
data class RoutineExercise(
    val exercise: String? = null,
    val sport: String? = null,
    val outdoor: Boolean = false,
    val program: String? = null,
    val pulse: Boolean = sport != null,
    val role: String = "main",
    val sets: Int? = null,
    val loadMilli: Long? = null,
    val reps: Int? = null,
    val durationS: Int? = null,
    val distanceM: Int? = null,
    val group: Int? = null,
    val note: String? = null,
) {
    fun validate() {
        require(role in listOf("warmup", "main", "cooldown"))
        require((note?.length ?: 0) <= 10000)
        if (exercise != null) {
            require(exercise.isNotBlank() && sport == null && !outdoor && program == null)
            require(sets != null && sets in 1..1000 && (group == null || group > 0))
            require(loadMilli == null || loadMilli in -2_000_000_000L..2_000_000_000L)
            require(reps == null || reps in 0..1000)
            require(durationS == null || durationS in 0..86400)
            require(distanceM == null || distanceM in 0..1_000_000)
        } else {
            // A reference stands for an activity the user named, "athlete:" one that is also a built-in exercise (sauna). Without it the app shows other cardio.
            require(sport in listOf("RUNNING", "WALKING", "CYCLING", "INLINE_SKATING", "OTHER", "ROWING") ||
                sport != null && Regex("(local|athlete):[a-z0-9][a-z0-9._-]{0,63}").matches(sport))
            require(!outdoor || sport != "ROWING")
            require(program == null || program.length in 1..32000)
            require(sets == null && group == null && loadMilli == null && reps == null && durationS == null && distanceM == null)
        }
    }
}

@Serializable
data class RoutineExchange(val format: String, val version: Int, val routines: List<Routine>) {
    fun encode(): String = json.encodeToString(serializer(), this)
    companion object {
        internal val json = Json { encodeDefaults = true; explicitNulls = false; prettyPrint = true }
        const val MAX_BYTES = 2_000_000
        private const val FORMAT = "athlete-training-routines"
        /** Own routines say so in the file, because one that says nothing is read as a plan. */
        fun of(routines: List<Routine>) = RoutineExchange(FORMAT, 2, routines.map { it.copy(prefill = it.prefill ?: Prefill.LAST) }).also {
            require(routines.size in 1..500)
            routines.forEach(Routine::validate)
        }
        fun parse(text: String): RoutineExchange {
            require(text.toByteArray().size <= MAX_BYTES)
            val read = json.decodeFromString(serializer(), text)
            require(read.format == FORMAT && read.version == 2)
            return of(read.routines.map { it.copy(prefill = it.prefill ?: Prefill.PLAN) })
        }
    }
}
