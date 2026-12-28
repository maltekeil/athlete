package malteish.athlete.health

import malteish.waistline.FieldQuality

/** Never use an ambiguous aggregate zero to increase coverage or lower a moving mean. */
fun nutritionQuality(
    rows: List<Reading>,
    lookup: (Set<String>) -> Map<String, FieldQuality.Flags>,
): List<Reading> {
    if (rows.isEmpty()) return emptyList()
    require(rows.all { it.area == Area.NUTRITION && it.origin == rows.first().origin && it.zone == rows.first().zone })
    val days = rows.groupBy { it.date }
    val keys = if (Origins.qualityAuthority(rows.first().origin) != null) days.mapValues { (date, daily) ->
        FieldQuality.reference(date, daily.first().zone, daily.associate { it.metric to it.value })
    } else emptyMap()
    val replies = if (keys.isEmpty()) emptyMap() else lookup(keys.values.toSet())
    return days.flatMap { (date, daily) ->
        val flags = replies[keys[date]]?.takeIf { quality ->
            daily.all { it.value == 0.0 || it.metric in quality.reported }
        }
        daily.mapNotNull { row ->
            if (row.value == 0.0 && row.metric !in flags?.reported.orEmpty()) null
            else row.copy(partial = row.partial || row.metric in flags?.partial.orEmpty())
        }
    }
}
