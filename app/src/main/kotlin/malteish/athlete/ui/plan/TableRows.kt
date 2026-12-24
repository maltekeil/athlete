package malteish.athlete.ui.plan

import malteish.athlete.plan.DataTable

internal const val TABLE_PAGE_SIZE = 12

/** Only match what is visible. Searching hidden HRV cells must not disclose them through the hit count. */
internal fun DataTable.matchingRows(query: String, cell: (Int, Int, String?) -> String): List<Int> {
    val term = query.trim()
    if (term.isEmpty()) return rows.indices.toList()
    return rows.indices.filter { i ->
        rows[i].indices.any { c ->
            val value = rows[i][c]
            cell(i, c, value).contains(term, ignoreCase = true)
        }
    }
}

/** Filtering and selection are cumulative. Preserve source order and avoid writing the private query to CSV. */
internal fun DataTable.exportRows(matching: List<Int>, selected: Set<Int>): DataTable {
    val indices = if (selected.isEmpty()) matching else matching.filter { it in selected }
    if (indices.size == rows.size) return this
    return copy(rows = indices.map(rows::get), filter = "$filter, selected ${indices.size} of ${rows.size} rows")
}
