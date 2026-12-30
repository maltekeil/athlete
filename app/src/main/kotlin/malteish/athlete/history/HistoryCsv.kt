package malteish.athlete.history

import java.math.BigDecimal
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import malteish.athlete.strength.*

internal data class CsvKey(val name: String, val strength: Boolean)
internal sealed interface CsvRecord {
    val line: Int
    val day: String
    val journal: String?
}
internal data class CsvDayNote(
    override val line: Int, override val day: String, override val journal: String,
) : CsvRecord
internal data class CsvRow(
    override val line: Int, override val day: String, val key: CsvKey, val time: String?,
    val seconds: Int?, val metres: BigDecimal?, val sets: List<SetValues>,
    val note: String?, override val journal: String?,
) : CsvRecord

// Track physical lines across quoted comments.
private fun records(source: String) = sequence {
    val text = source.removePrefix("\uFEFF").replace("\r\n", "\n") + "\n"
    var start = 1
    var line = 1
    var quoted = false
    var closed = false
    val cell = StringBuilder()
    var fields = mutableListOf<String>()
    var index = 0
    while (index < text.length) {
        val ch = text[index++]
        if (ch == '\n') line++
        when {
            quoted && ch == '"' && text.getOrNull(index) == '"' -> {
                cell.append('"')
                index++
            }
            quoted && ch == '"' -> {
                quoted = false
                closed = true
            }
            quoted -> cell.append(ch)
            ch == ';' || ch == '\n' -> {
                fields.add(cell.toString().trim())
                cell.clear()
                closed = false
                if (ch == '\n') {
                    if (fields.any { it.isNotEmpty() }) yield(start to fields)
                    fields = mutableListOf()
                    start = line
                }
            }
            closed && ch == ' ' -> Unit
            closed || ch == '\r' -> throw HistoryError("CSV $start · \"")
            ch == '"' && cell.isBlank() -> {
                cell.clear()
                quoted = true
            }
            ch == '"' -> throw HistoryError("CSV $start · \"")
            else -> cell.append(ch)
        }
    }
    if (quoted) throw HistoryError("CSV $start · \"")
}

private val germanDate = DateTimeFormatter.ofPattern("dd.MM.uuuu").withResolverStyle(ResolverStyle.STRICT)
private val clock = DateTimeFormatter.ofPattern("HH:mm:ss")
private val decimal = Regex("-?[0-9]+([.,][0-9]+)?")
private val pair = Regex("(Gewicht_kg|Wdh)_[1-9][0-9]*")

internal fun parseHistoryCsv(source: String): List<CsvRecord> {
    val input = records(source).iterator()
    if (!input.hasNext()) throw HistoryError("CSV · Datum, Übung, Kategorie")
    val (first, header) = input.next()
    val required = listOf("Datum", "Übung", "Kategorie")
    val known = required + listOf("Uhrzeit", "Dauer_min", "Entfernung_km", "Übungskommentar", "Tageskommentar")
    val columns = header.toSet()
    if (columns.size != header.size) throw HistoryError("CSV $first · ${header.groupingBy { it }.eachCount().entries.first { it.value > 1 }.key}")
    header.firstOrNull { it !in known && !pair.matches(it) }?.let { throw HistoryError("CSV $first · [${it.take(60)}]") }
    val count = (header.count { pair.matches(it) } + 1) / 2
    val expected = (if ("Tageskommentar" in columns) listOf("Datum") else required) + (1..count).flatMap { listOf("Gewicht_kg_$it", "Wdh_$it") }
    expected.firstOrNull { it !in columns }?.let { throw HistoryError("CSV $first · $it") }
    return input.asSequence().map { (line, fields) ->
        if (fields.size != header.size) throw HistoryError("CSV $line · ${fields.size} ≠ ${header.size}")
        val values = header.zip(fields).toMap()
        fun value(key: String) = values[key]?.takeIf { it.isNotEmpty() }
        fun fail(key: String): Nothing = throw HistoryError("CSV $line · $key [${values[key].orEmpty().take(60)}]")
        fun number(key: String) = value(key)?.let {
            if (it.length > 64 || !decimal.matches(it)) fail(key)
            it.replace(',', '.').toBigDecimal()
        }
        fun exact(key: String, amount: BigDecimal) = try { amount.intValueExact() } catch (_: ArithmeticException) { fail(key) }
        fun comment(key: String) = value(key)?.also { if (it.codePointCount(0, it.length) > 10000) fail(key) }
        val date = value("Datum") ?: fail("Datum")
        val day = runCatching { LocalDate.parse(date, if ('.' in date) germanDate else DateTimeFormatter.ISO_LOCAL_DATE) }
            .getOrNull()?.takeIf { it.year in 1..9999 } ?: fail("Datum")
        val journal = comment("Tageskommentar")
        if (value("Übung") == null && journal != null) {
            header.firstOrNull { it != "Datum" && it != "Tageskommentar" && value(it) != null }?.let { fail(it) }
            return@map CsvDayNote(line, day.toString(), journal)
        }
        val name = value("Übung") ?: fail("Übung")
        if (name.codePointCount(0, name.length) > 200) fail("Übung")
        val strength = when (value("Kategorie")?.lowercase()) {
            "kraft" -> true
            "ausdauer" -> false
            else -> fail("Kategorie")
        }
        val time = value("Uhrzeit")?.let {
            if (it.length !in listOf(5, 8)) fail("Uhrzeit")
            runCatching { LocalTime.parse(it).format(clock) }.getOrNull() ?: fail("Uhrzeit")
        }
        val seconds = number("Dauer_min")?.let {
            exact("Dauer_min", it * 60.toBigDecimal()).takeIf { n -> n in 1..86400 } ?: fail("Dauer_min")
        }
        val metres = number("Entfernung_km")?.movePointRight(3)?.also {
            if (it.signum() < 0 || it > 1000000.toBigDecimal()) fail("Entfernung_km")
        }
        val sets = mutableListOf<SetValues>()
        for (n in 1..count) {
            val load = value("Gewicht_kg_$n")?.let { parseMilli(it) ?: fail("Gewicht_kg_$n") }
            val reps = value("Wdh_$n")?.let { it.toIntOrNull()?.takeIf { r -> r in 0..1000 } ?: fail("Wdh_$n") }
            if (load == null && reps == null) continue
            if (!strength || sets.size != n - 1) fail(if (load != null) "Gewicht_kg_$n" else "Wdh_$n")
            sets.add(SetValues(load, reps))
        }
        if (strength && (seconds != null || metres != null)) {
            if (sets.size > 1) fail(if (seconds != null) "Dauer_min" else "Entfernung_km")
            val single = sets.singleOrNull() ?: SetValues()
            sets.clear()
            sets.add(single.copy(durationS = seconds, distanceM = metres?.let { exact("Entfernung_km", it) }))
        }
        if (strength && sets.isEmpty()) fail("Wdh_1 / Dauer_min / Entfernung_km")
        CsvRow(line, day.toString(), CsvKey(name, strength), time, seconds, metres, sets,
            comment("Übungskommentar"), journal)
    }.toList().ifEmpty { throw HistoryError("CSV · $first") }
}
