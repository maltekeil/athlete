package malteish.athlete.ui.plan

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import malteish.athlete.plan.DataTable
import malteish.athlete.plan.TableColumn
import malteish.athlete.plan.TableCsv
import org.junit.Test

class TableRowsTest {
    private val source = DataTable(
        "readings", listOf(TableColumn("sample"), TableColumn("status")),
        List(75) { listOf(it.toString(), if (it % 2 == 0) "finished" else null) },
        "local", "workouts", "empty",
    )
    private fun translated(row: Int, column: Int, value: String?) =
        if (column == 1 && row % 2 == 0) "Fertig" else value.orEmpty()

    @Test fun acrossPagesKeepsTheOriginalIndicesAndOrder() {
        val hits = source.matchingRows(" fERtig ", ::translated)
        assertEquals(38, hits.size)
        val rows = source.exportRows(hits, setOf(hits.last(), 3, 0, hits[TABLE_PAGE_SIZE]))
        assertEquals(listOf("0", (TABLE_PAGE_SIZE * 2).toString(), "74"), rows.rows.map { it[0] })
        assertFalse("Fertig" in TableCsv.write(rows))
    }

    @Test fun emptySelectionExportsTheFilteredRowsOnly() {
        val hits = source.matchingRows("fertig", ::translated)
        assertEquals(38, source.exportRows(hits, emptySet()).rows.size)
        assertEquals(source, source.exportRows(source.matchingRows(" ", ::translated), emptySet()))
        assertEquals(emptyList(), source.matchingRows("absent", ::translated))
    }

    @Test fun hiddenReadingsNeverMatch() {
        assertEquals(emptyList(), source.matchingRows("finished", ::translated))
        assertEquals(emptyList(), source.matchingRows("23") { _, _, _ -> "–" })
    }
}
