package malteish.athlete.strength

import malteish.athlete.plan.MeasurementProfile

/**
 * The exercises shipped with the app. Names and instructions were written for this project and are under its MIT
 * licence; no text is taken from another catalogue. References (`athlete:<id>`) are stable: never rename one,
 * archive it instead, because logged sets, templates and plans refer to it.
 *
 * The instructions describe the movement in a few sentences. They are not coaching and say nothing about how much
 * or how often (spec 1.5).
 */
object BuiltinCatalogue {
    const val SOURCE = "Athlete"
    const val AUTHOR = "Athlete contributors"
    const val LICENCE = "MIT"
    const val LINK = "https://github.com/maltekeil/athlete/blob/main/LICENSE"

    val exercises: List<Exercise> = legExercises + pushExercises + pullExercises + otherExercises + skillExercises

    val refs: Set<String> = exercises.map { it.ref }.toSet()
}

/** One built-in exercise. [variantOf] is the id of the exercise its family is named after, never of another variant. */
internal fun builtin(
    id: String,
    en: String,
    de: String,
    profile: MeasurementProfile,
    convention: LoadConvention,
    primary: List<Muscle>,
    secondary: List<Muscle>,
    equipment: String?,
    howEn: String,
    howDe: String,
    variantOf: String? = null,
    category: ExerciseCategory = ExerciseCategory.STRENGTH,
) = Exercise(
    ref = "$BUILTIN_NAMESPACE:$id",
    names = mapOf("en" to en, "de" to de),
    profile = profile,
    category = category,
    loadConvention = convention,
    primaryMuscles = primary,
    secondaryMuscles = secondary,
    equipment = equipment,
    variantOf = variantOf?.let { "$BUILTIN_NAMESPACE:$it" },
    instructions = mapOf(
        "en" to SourcedText(howEn, BuiltinCatalogue.SOURCE, BuiltinCatalogue.AUTHOR, BuiltinCatalogue.LICENCE, BuiltinCatalogue.LINK),
        "de" to SourcedText(howDe, BuiltinCatalogue.SOURCE, BuiltinCatalogue.AUTHOR, BuiltinCatalogue.LICENCE, BuiltinCatalogue.LINK),
    ),
)
