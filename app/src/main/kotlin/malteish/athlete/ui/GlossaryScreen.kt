package malteish.athlete.ui

import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import java.util.Locale
import malteish.athlete.R

/** Also index the other translation, without changing the app or system language. */
@Composable
private fun otherLanguage(): Resources {
    val context = LocalContext.current
    val locales = LocalConfiguration.current.locales
    return remember(context, locales) {
        val german = locales.getFirstMatch(arrayOf("de", "en"))?.language == "de"
        val config = Configuration().apply { setLocale(if (german) Locale.ENGLISH else Locale.GERMAN) }
        context.createConfigurationContext(config).resources
    }
}

private fun GlossaryTopic.icon(): Int = when (this) {
    GlossaryTopic.TIME -> R.drawable.ic_clock
    GlossaryTopic.ROUTE -> R.drawable.ic_endurance
    GlossaryTopic.DEVICES -> R.drawable.ic_bluetooth_machine
    GlossaryTopic.STRENGTH -> R.drawable.ic_dumbbell
    GlossaryTopic.HEART -> R.drawable.ic_heart
    GlossaryTopic.HRV -> R.drawable.ic_sunrise
    GlossaryTopic.LOAD -> R.drawable.ic_trend
    GlossaryTopic.TESTS -> R.drawable.ic_stopwatch
    GlossaryTopic.PLAN -> R.drawable.ic_plan
    GlossaryTopic.BODY -> R.drawable.ic_profile
    GlossaryTopic.FOOD -> R.drawable.ic_meal
}

@Composable
fun GlossaryScreen() {
    val resources = LocalResources.current
    val second = otherLanguage()
    val index = remember(resources, second) { GlossaryIndex(resources::getString, second::getString) }
    var query by rememberSaveable { mutableStateOf("") }
    var topic by rememberSaveable { mutableStateOf<GlossaryTopic?>(null) }
    var open by rememberSaveable { mutableStateOf<GlossaryMetric?>(null) }
    val matches = remember(index, query, topic) { index.search(query, topic) }
    val list = rememberLazyListState()
    val focus = LocalFocusManager.current
    Column(Modifier.fillMaxWidth().padding(ScreenPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it; list.requestScrollToItem(0) },
            label = { Text(stringResource(R.string.glossary_search)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            trailingIcon = if (query.isBlank()) null else {
                { TextButton(onClick = { query = ""; list.requestScrollToItem(0) }) { Text(stringResource(R.string.glossary_clear)) } }
            },
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (option in listOf<GlossaryTopic?>(null) + GlossaryTopic.entries) {
                ChoiceChip(
                    selected = topic == option,
                    onClick = {
                        topic = if (topic == option) null else option
                        list.requestScrollToItem(0)
                        focus.clearFocus()
                    },
                    label = { Text(stringResource(option?.title ?: R.string.glossary_all)) },
                )
            }
        }
        LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (matches.isEmpty()) item {
                Muted(stringResource(R.string.glossary_empty))
                TextButton(onClick = { query = ""; topic = null; focus.clearFocus() }) {
                    Text(stringResource(R.string.glossary_all))
                }
            }
            items(matches, key = { it.name }) { metric ->
                val title = stringResource(metric.title)
                val translated = second.getString(metric.title)
                NavigationRow(
                    title = title,
                    icon = metric.topic.icon(),
                    emphasized = true,
                    summary = when {
                        query.isNotBlank() && translated != title -> translated
                        topic == null -> stringResource(metric.topic.title)
                        else -> null
                    },
                ) {
                    focus.clearFocus()
                    open = metric
                }
            }
        }
    }
    open?.let { MetricDialog(it) { open = null } }
}

/** For charts, forms and states where there is no value yet. */
@Composable
fun MetricHelp(metric: GlossaryMetric, modifier: Modifier = Modifier) {
    var open by rememberSaveable(metric) { mutableStateOf(false) }
    TextButton(onClick = { open = true }, modifier = modifier) {
        Text(stringResource(R.string.glossary_help, stringResource(metric.title)))
    }
    if (open) MetricDialog(metric) { open = false }
}

/** Give a formatted, read-only result the same one-tap help as a MetricRow. */
@Composable
internal fun Modifier.metricHelp(metric: GlossaryMetric): Modifier {
    var open by rememberSaveable(metric) { mutableStateOf(false) }
    if (open) MetricDialog(metric) { open = false }
    val action = stringResource(R.string.glossary_help, stringResource(metric.title))
    return heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = action) { open = true }
}

@Composable
internal fun MetricDialog(metric: GlossaryMetric, contextNote: String? = null, dismiss: () -> Unit) {
    val local = LocalResources.current
    val other = otherLanguage()
    var translated by rememberSaveable(metric) { mutableStateOf(false) }
    val language = if (translated) other else local
    AlertDialog(
        onDismissRequest = dismiss,
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(language.getString(metric.title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                Text(language.getString(metric.method))
                Text(language.getString(R.string.glossary_limits), style = MaterialTheme.typography.titleSmall)
                Text(language.getString(metric.limits))
                metric.uncertainty?.let { Muted(language.getString(it)) }
                // Retain recording-specific details (e.g. historic filter version and actual bridged distance).
                if (!translated && !contextNote.isNullOrBlank()) {
                    Disclosure(stringResource(R.string.glossary_details)) { Text(contextNote) }
                }
                val edition = language.getString(R.string.glossary_edition, GLOSSARY_VERSION)
                Muted(metric.methodVersion?.let { language.getString(R.string.glossary_method, it) + " · " + edition } ?: edition)
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.glossary_close)) } },
        dismissButton = {
            TextButton(onClick = { translated = !translated }) {
                Text((if (translated) local else other).getString(R.string.glossary_language))
            }
        },
    )
}
