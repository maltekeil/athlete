package malteish.athlete.health

import java.time.LocalDate
import malteish.athlete.data.HealthSourceEntity
import malteish.athlete.data.HealthValueEntity
import malteish.athlete.plan.EvalDay
import malteish.athlete.plan.EvalSeries
import malteish.athlete.plan.EvaluationOptions
import malteish.waistline.Nutrients

/** Calculate with the selected period only, even when the caller supplied a larger cache. */
internal suspend fun report(
    options: EvaluationOptions,
    today: LocalDate,
    rules: List<HealthSourceEntity>,
    readings: List<HealthValueEntity>,
    setting: suspend (String) -> String?,
): List<EvalSeries> {
    if (!options.body && !options.nutrition) return emptyList()
    val eligible = readings.map { it.model() }.filter { row ->
        row.date <= today && options.contains(row.date) && when (row.area) {
            Area.NUTRITION -> options.nutrition && Nutrients.unit(row.metric) == row.unit
            Area.CUSTOM -> false // labels and units may be free text
            else -> options.body && row.metric == row.area.metric && row.unit == row.area.unit
        }
    }
    val groups = leadingReadings(eligible, rules.map { it.model() }).groupBy { it.area to it.metric }
    return groups.map { (key, rows) ->
        val (area, metric) = key
        val unit = rows.first().unit
        val targets = if (options.healthTargets) Targets.decode(setting(Targets.key(area, metric, unit))) else Targets()
        val end = minOf(rows.maxOf { it.date }.plusDays(6), options.to, today)
        var first = rows.minOf { it.date }
        val days = buildList {
            while (first <= end) {
                val period = Period(first, minOf(first.plusDays(365), end))
                val needed = period.withHistory()
                for (p in trend(rows.filter { it.date in needed }, period, today)) {
                    if (p.coverage > 0) add(EvalDay(p.date, p.daily, p.rolling, p.coverage, p.partial,
                        targets.on(p.date)?.value, p.rollingPartial))
                }
                first = period.last.plusDays(1)
            }
        }
        EvalSeries(area == Area.NUTRITION, metric, unit, days)
    }.sortedBy { it.metric }
}
