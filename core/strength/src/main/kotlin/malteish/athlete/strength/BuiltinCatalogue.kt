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

/** The equipment of [exercise] in [language]. Only built-in exercises are translated, own ones keep what was typed. */
fun equipmentName(exercise: Exercise, language: String): String? =
    exercise.equipment?.let { if (language == "de" && !exercise.custom) EQUIPMENT_DE[it] ?: it else it }

internal val EQUIPMENT_DE = mapOf(
    "barbell" to "Langhantel",
    "pull-up bar" to "Klimmzugstange",
    "dumbbells" to "Kurzhanteln",
    "machine" to "Gerät",
    "cable" to "Kabelzug",
    "band" to "Band",
    "bench" to "Bank",
    "rings" to "Ringe",
    "Smith machine" to "Multipresse (Smith)",
    "dumbbell or kettlebell" to "Kurzhantel oder Kettlebell",
    "dumbbell" to "Kurzhantel",
    "wall" to "Wand",
    "parallel bars" to "Barren",
    "parallettes" to "Parallettes",
    "kettlebell" to "Kettlebell",
    "cable machine" to "Kabelzug",
    "vertical bar" to "senkrechte Stange",
    "step" to "Stufe",
    "sled" to "Schlitten",
    "barbell, bench" to "Langhantel, Bank",
    "weight plate" to "Hantelscheibe",
    "rope" to "Seil",
    "leg press machine" to "Beinpresse",
    "dumbbells, bench" to "Kurzhanteln, Bank",
    "box, dumbbells" to "Kasten, Kurzhanteln",
    "trap bar" to "Trap Bar",
    "back extension bench" to "Rückenstrecker-Bank",
    "suspension trainer" to "Schlingentrainer",
    "step, optional weight" to "Stufe, bei Bedarf Gewicht",
    "dumbbells, incline bench" to "Kurzhanteln, Schrägbank",
    "dumbbell, bench" to "Kurzhantel, Bank",
    "kettlebells" to "Kettlebells",
    "low bar or rings" to "niedrige Stange oder Ringe",
    "captain's chair" to "Beinhebegerät",
    "ab wheel" to "Bauchroller",
    "rings or suspension trainer" to "Ringe oder Schlingentrainer",
    "dumbbells or kettlebells" to "Kurzhanteln oder Kettlebells",
    "box" to "Kasten",
    "medicine ball" to "Medizinball",
    "rowing machine" to "Rudergerät",
    "treadmill" to "Laufband",
    "hoop" to "Reifen",
    "horn grips" to "Griffhörnchen",
)
