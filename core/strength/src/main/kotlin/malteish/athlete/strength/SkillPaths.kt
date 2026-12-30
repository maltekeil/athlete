package malteish.athlete.strength

/**
 * A skill with its steps, usually learned in this order. The order is orientation, not a rule: steps may be skipped
 * or trained side by side. Preparation such as the straight bar dip is a step without being a skill itself.
 */
data class SkillPath(val id: String, val names: Map<String, String>, val steps: List<String>) {
    fun name(language: String): String = names[language] ?: names.getValue("en")
}

/** The skills without steps of their own. */
const val SINGLE_SKILLS = "single"

private fun path(id: String, en: String, de: String, vararg steps: String) =
    SkillPath(id, mapOf("en" to en, "de" to de), steps.map { "$BUILTIN_NAMESPACE:$it" })

val SKILL_PATHS: List<SkillPath> = listOf(
    path("handstand", "Handstand", "Handstand", "frog-stand", "chest-to-wall-handstand", "wall-handstand", "freestanding-handstand", "frog-stand-to-handstand", "l-sit-to-handstand", "press-to-handstand", "one-arm-handstand"),
    path("handstand-push-up", "Handstand push-up", "Handstand-Liegestütz", "pike-push-up", "handstand-push-up", "freestanding-handstand-push-up"),
    path("muscle-up", "Muscle-up", "Muscle-up", "high-pull-up", "straight-bar-dip", "band-assisted-muscle-up", "muscle-up", "horn-grip-muscle-up", "ring-muscle-up"),
    path("planche", "Planche", "Planche", "pseudo-planche-push-up", "tuck-planche", "advanced-tuck-planche", "straddle-planche", "full-planche"),
    path("front-lever", "Front lever", "Front Lever", "tuck-front-lever", "advanced-tuck-front-lever", "one-leg-front-lever", "straddle-front-lever", "full-front-lever"),
    path("back-lever", "Back lever", "Back Lever", "skin-the-cat", "tuck-back-lever", "straddle-back-lever", "full-back-lever"),
    path("l-sit", "L-sit", "L-Sitz", "support-hold", "tuck-l-sit", "one-leg-l-sit", "l-sit", "v-sit"),
    path("human-flag", "Human flag", "Menschliche Flagge", "tuck-human-flag", "straddle-human-flag", "human-flag"),
    path("dragon-flag", "Dragon flag", "Dragon Flag", "lying-hip-raise", "tuck-dragon-flag", "one-leg-dragon-flag", "dragon-flag"),
    path("one-arm-pull-up", "One-arm pull-up", "Einarmiger Klimmzug", "archer-pull-up", "typewriter-pull-up", "one-arm-pull-up"),
    path("one-arm-push-up", "One-arm push-up", "Einarmiger Liegestütz", "archer-push-up", "one-arm-push-up"),
    path("single-leg-squat", "Single-leg squat", "Einbeinige Kniebeuge", "shrimp-squat", "pistol-squat", "dragon-squat"),
    path(SINGLE_SKILLS, "Single skills", "Einzelne Fertigkeiten", "elbow-lever", "bridge-hold", "ice-cream-maker", "russian-dip", "ring-support-hold", "ice-bath"),
)

/**
 * The paths with the user's own exercises: one that is a variant of a step follows that step, any other own skill is
 * listed with the single ones. Archived exercises are left out.
 */
fun skillPaths(catalogue: Catalogue): List<SkillPath> {
    val builtin = SKILL_PATHS.flatMap { it.steps }.toSet()
    val own = catalogue.all.filter { it.custom && !it.archived }
    fun variants(step: String) = own.filter { it.variantOf == step }.map { it.ref }
    val attached = builtin.flatMap(::variants).toSet()
    val loose = own.filter { it.category == ExerciseCategory.SKILL && it.ref !in attached }.map { it.ref }
    return SKILL_PATHS.map { path ->
        path.copy(steps = path.steps.flatMap { listOf(it) + variants(it) } + if (path.id == SINGLE_SKILLS) loose else emptyList())
    }
}
