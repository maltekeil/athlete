package malteish.athlete.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import malteish.athlete.R
import malteish.athlete.plan.DataTable
import malteish.athlete.plan.LEVEL_UNIT
import malteish.athlete.plan.TableColumn
import malteish.athlete.ui.plan.PlanViewModel
import malteish.athlete.ui.plan.TableCard

/** Keep translated labels alongside the stable CSV fields. The same row values drive the screen and export. */
internal class ValueColumn(val name: String, @param:StringRes val label: Int, val unit: String? = null)

internal class DetailValues(
    val view: String,
    val columns: List<ValueColumn>,
    val rows: List<List<String?>>,
    val filter: String,
    @param:StringRes val timeBase: Int = R.string.values_training_date,
    @param:StringRes val gaps: Int = R.string.values_missing,
) {
    fun table(text: (Int) -> String) = DataTable(
        view, columns.map { TableColumn(it.name, it.unit) }, rows, text(timeBase), filter, text(gaps),
    )
}

@Composable
internal fun ValuesTable(
    values: DetailValues,
    title: String,
    plan: PlanViewModel = viewModel(),
    cell: Resources.(column: String, value: String) -> String = { _, value -> value },
) {
    val res = LocalResources.current
    val time = stringResource(values.timeBase)
    val gaps = stringResource(values.gaps)
    val table = remember(values, time, gaps) { values.table(res::getString) }
    val headers = values.columns.map { col ->
        val unit = when (col.unit) {
            "count" -> null
            "years" -> stringResource(R.string.values_years)
            LEVEL_UNIT -> stringResource(R.string.strength_unit_level)
            else -> col.unit
        }
        TableColumn(stringResource(col.label), unit).header
    }
    TableCard(title, table, "${table.view}.csv", plan, headers = headers) { _, c, value ->
        if (value == null) "–" else res.cell(values.columns[c].name, value)
    }
}

@Composable
internal fun <T> ValueChoices(selected: T, vararg choices: Pair<T, Int>, select: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((key, label) in choices) {
            ChoiceChip(key == selected, onClick = { select(key) }, label = { Text(stringResource(label)) })
        }
    }
}

internal fun Resources.yesNo(value: String) = getString(if (value == "true") R.string.compare_yes else R.string.compare_no)
