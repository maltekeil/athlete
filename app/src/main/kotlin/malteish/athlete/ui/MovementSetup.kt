package malteish.athlete.ui

/** What was chosen for a movement the last time it was started. */
data class MovementSetup(val outdoor: Boolean = true, val intervals: Boolean = false, val pulse: Boolean = true) {
    fun encode(): String = "outdoor=$outdoor;intervals=$intervals;pulse=$pulse"

    companion object {
        const val SETTING_KEY = "movement_setup_"

        fun decode(text: String): MovementSetup {
            val values = text.split(';').associate { it.substringBefore('=') to it.substringAfter('=').toBooleanStrictOrNull() }
            val d = MovementSetup()
            return MovementSetup(values["outdoor"] ?: d.outdoor, values["intervals"] ?: d.intervals, values["pulse"] ?: d.pulse)
        }
    }
}
