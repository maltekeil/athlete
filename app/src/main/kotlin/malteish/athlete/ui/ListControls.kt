package malteish.athlete.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.input.ImeAction
import java.text.Collator
import java.util.Locale
import malteish.athlete.R

internal enum class ListOrder(val label: Int) {
    NEWEST(R.string.list_order_newest),
    OLDEST(R.string.list_order_oldest),
    AZ(R.string.list_order_az),
    ZA(R.string.list_order_za),
    FREQUENT(R.string.list_order_frequent),
    RARE(R.string.list_order_rare),
    CATEGORY(R.string.list_order_category),
    MUSCLE(R.string.list_order_muscle),
    RECENT(R.string.list_order_recent),
    STARTED(R.string.list_order_started),
    SIZE(R.string.list_order_size),
}

internal fun <T> nameOrder(language: String, order: ListOrder, name: (T) -> String): Comparator<T> {
    val collator = Collator.getInstance(Locale.forLanguageTag(language))
    val byName = Comparator<T> { a, b -> collator.compare(name(a), name(b)) }
    return if (order == ListOrder.ZA) byName.reversed() else byName
}

@Composable
internal fun SortMenu(order: ListOrder, options: List<ListOrder>, onOrder: (ListOrder) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    Box {
        TextButton(onClick = { focus.clearFocus(); expanded = true }) {
            Text(stringResource(R.string.list_order_by, stringResource(order.label)) + " ▾")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.label)) },
                    modifier = Modifier.semantics { selected = option == order },
                    trailingIcon = if (option == order) ({ Text("✓") }) else null,
                    onClick = { expanded = false; onOrder(option) },
                )
            }
        }
    }
}

@Composable
internal fun ListControls(
    query: String, onQuery: (String) -> Unit, order: ListOrder, options: List<ListOrder>, onOrder: (ListOrder) -> Unit,
) {
    val focus = LocalFocusManager.current
    val clear = stringResource(R.string.history_clear)
    Column {
        OutlinedTextField(
            query, onQuery, Modifier.fillMaxWidth().then(rememberKeepAboveKeyboard()),
            label = { Text(stringResource(R.string.action_search)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            trailingIcon = if (query.isEmpty()) null else ({
                IconButton(onClick = { onQuery("") }) {
                    Text("×", Modifier.clearAndSetSemantics { contentDescription = clear }, style = MaterialTheme.typography.headlineSmall)
                }
            }),
        )
        SortMenu(order, options, onOrder)
    }
}
