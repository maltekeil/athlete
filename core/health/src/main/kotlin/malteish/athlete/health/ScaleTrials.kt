package malteish.athlete.health

import java.util.UUID

/** Prepare a return copy. Session selections, notes, templates and history stay in Athlete. */
fun ScaleData.withTrials(log: BodyLog): ScaleData {
    val profile = profiles.single()
    val fields = types.toMutableList()
    val measurements = events.toMutableList()
    val samples = values.toMutableList()
    var nextField = types.maxOfOrNull { it.id } ?: 0
    var nextOrder = types.maxOfOrNull { it.displayOrder } ?: 0
    var nextEvent = events.maxOfOrNull { it.id } ?: 0
    var nextValue = values.maxOfOrNull { it.id } ?: 0
    for (session in log.current.filterNot { it.draft }) {
        val event = measurements.find { it.timestamp == session.time }
            ?: ScaleEvent(++nextEvent, profile.id, session.time, "manual").also(measurements::add)
        for ((site, attempts) in session.trials) {
            val field = when (site.area) {
                Area.WEIGHT -> "weight"
                Area.FAT -> "body_fat"
                Area.BONE -> "bone"
                Area.LEAN -> "lbm"
                Area.WATER -> "water"
                Area.BMR -> "bmr"
                else -> null
            }?.let { name -> fields.singleOrNull { it.identity == "builtin.$name" } }
            val selected = session.trials.single { it.site.id == site.id }.result
            if (field != null && selected != null) {
                val value = when (field.unit) {
                    "KG" -> if (site.unit == "kg") selected else null
                    "LB" -> if (site.unit == "kg") selected / 0.45359237 else null
                    "ST" -> if (site.unit == "kg") selected / 0.45359237 / 14 else null
                    "PERCENT" -> if (site.unit == "%") selected else null
                    "KCAL" -> if (site.unit == "kJ/d") selected / 4.184 else null
                    else -> null
                }
                if (value != null) {
                    val old = samples.find { it.measurementId == event.id && it.typeId == field.id }
                    if (old == null) samples.add(ScaleValue(++nextValue, event.id, field.id, value))
                    else require(old.floatValue == value)
                    if (attempts.size == 1) continue
                }
            }
            for ((i, attempt) in attempts.withIndex()) {
                val key = UUID.nameUUIDFromBytes("${site.id}/${site.unit}".toByteArray()).toString().replace("-", "")
                val identity = "user.athlete_${key}_v${i + 1}"
                val unit = when (site.unit) {
                    "mm", "cm" -> "CM"
                    "kg" -> "KG"
                    "%" -> "PERCENT"
                    "lb" -> "LB"
                    "in" -> "INCH"
                    "kcal" -> "KCAL"
                    "bpm" -> "BPM"
                    "Ω" -> "OHM"
                    else -> "NONE"
                }
                val name = site.label + (if (unit == "NONE") " (${site.unit})" else "") + " · ${i + 1}"
                val type = fields.find { it.identity == identity } ?: ScaleType(++nextField, identity, name,
                    -16744320L, "IC_DEFAULT", unit, "FLOAT", ++nextOrder, false, true, false, false, false, null)
                    .also(fields::add)
                require(type.unit == unit && type.inputType == "FLOAT")
                val amount = if (site.unit == "mm") attempt.value / 10 else attempt.value
                val old = samples.find { it.measurementId == event.id && it.typeId == type.id }
                if (old == null) samples.add(ScaleValue(++nextValue, event.id, type.id, amount))
                else require(old.floatValue == amount) // Never silently overwrite a different measurement.
            }
        }
    }
    return copy(types = fields, events = measurements, values = samples).checked()
}
