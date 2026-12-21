package malteish.athlete.ui.health

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.json.*
import malteish.athlete.R
import malteish.athlete.health.*
import malteish.athlete.ui.*
import malteish.athlete.ui.plan.DateField
import malteish.athlete.ui.plan.PlanTextField

internal fun String.asNumber(): Double? = trim().replace(',', '.').toDoubleOrNull()?.takeIf(Double::isFinite)

@Composable
internal fun EditFile(doc: HealthDocument, vm: FilesViewModel) {
    var day by rememberSaveable { mutableStateOf((doc.dates.maxOrNull() ?: LocalDate.now()).toString()) }
    SectionCard(stringResource(R.string.hc_file_edit)) {
        Muted(stringResource(R.string.hc_edit_file_hint))
        DateField(stringResource(R.string.hc_edit_date), day, { day = it })
        val date = runCatching { LocalDate.parse(day) }.getOrNull()
        if (date != null && date.year in 1900..9999) key(date) {
            when (doc) {
                is HealthDocument.Scale -> ScaleEditor(doc, date, vm)
                is HealthDocument.Diary -> DiaryEditor(doc, date, vm)
                else -> Unit
            }
        }
    }
}

@Composable
private fun ScaleEditor(doc: HealthDocument.Scale, date: LocalDate, vm: FilesViewModel) {
    val data = doc.archive.data
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(locale) { NumberFormat.getNumberInstance(locale).apply {
        isGroupingUsed = false
        maximumFractionDigits = 6
    } }
    val entries = remember(doc, date) { data.events.filter { Instant.ofEpochMilli(it.timestamp).atZone(doc.zone).toLocalDate() == date } }
    fun change(updated: ScaleData) {
        val retained = updated.photos
        vm.update { HealthDocument.Scale(ScaleArchive(updated, doc.archive.photos.filterKeys { it in retained }), doc.zone) }
    }
    if (entries.isEmpty()) Muted(stringResource(R.string.hc_file_empty))
    for (event in entries) key(event.id) {
        Disclosure(stringResource(R.string.hc_edit_event, Format.dateTime(event.timestamp, doc.zone))) {
            for (sample in data.values.filter { it.measurementId == event.id }) key(sample.id) {
                val type = data.types.single { it.id == sample.typeId }
                val label = type.name?.takeIf(String::isNotBlank) ?: type.area?.let { stringResource(it.label) }
                    ?: type.identity.removePrefix("builtin.").replace('_', ' ').replaceFirstChar { it.titlecase(locale) }
                val raw = sample.floatValue
                if (raw != null) {
                    val initial = format.format(raw)
                    var value by rememberSaveable(initial) { mutableStateOf(initial) }
                    val amount = value.asNumber()
                    val title = if (type.unitSymbol.isEmpty()) label else "$label · ${type.unitSymbol}"
                    PlanTextField(title, value, { value = it }, number = true, isError = amount == null)
                    if (sample.inherited) Muted(stringResource(R.string.hc_edit_historical))
                    if (amount != null && value != initial && raw != amount) OutlinedButton(enabled = !vm.busy, onClick = {
                        change(data.correct(sample.id, amount))
                    }) { Text(stringResource(R.string.hc_save_edit)) }
                } else {
                    val text = sample.textValue ?: sample.intValue?.toString() ?: sample.dateValue?.toString() ?: "–"
                    Text("$label · $text")
                }
            }
            var confirm by remember { mutableStateOf(false) }
            TextButton(onClick = { confirm = true }) { Text(stringResource(R.string.hc_event_delete)) }
            if (confirm) ConfirmRemoval(R.string.hc_really_delete, { confirm = false }) {
                confirm = false
                change(data.deleteEvent(event.id))
            }
        }
    }
}

@Composable
internal fun ConfirmRemoval(message: Int, dismiss: () -> Unit, remove: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, text = { Text(stringResource(message)) },
        confirmButton = { TextButton(onClick = remove) { Text(stringResource(R.string.hc_delete)) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.hc_cancel)) } })
}

private fun JsonObject.field(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
private fun JsonObject.title() = field("name").ifBlank { "#${field("id")}" }

@Composable
private fun DiaryEditor(doc: HealthDocument.Diary, date: LocalDate, vm: FilesViewModel) {
    val diary = doc.data
    val items = remember(doc, date) { diary.items(date) }
    fun change(index: Int, item: JsonObject?, target: LocalDate) = vm.update {
        HealthDocument.Diary(diary.changeItem(date, index, item, target), doc.zone)
    }
    if (items.isEmpty()) Muted(stringResource(R.string.hc_file_empty))
    items.forEachIndexed { index, item ->
        key(index) {
            val product = diary.product(item)
            Disclosure("${index + 1}. ${product.title()}", summary = "${item.field("quantity")} × ${item.field("portion")} ${product.field("unit")}") {
                var portion by rememberSaveable { mutableStateOf(item.field("portion")) }
                var quantity by rememberSaveable { mutableStateOf(item.field("quantity")) }
                var move by rememberSaveable { mutableStateOf(date.toString()) }
                var deleting by remember { mutableStateOf(false) }
                PlanTextField(stringResource(R.string.hc_portion), portion, { portion = it }, number = true)
                PlanTextField(stringResource(R.string.hc_food_qty), quantity, { quantity = it }, number = true)
                DateField(stringResource(R.string.hc_move), move, { move = it })
                val newDate = runCatching { LocalDate.parse(move) }.getOrNull()?.takeIf { it.year in 1900..9999 }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !vm.busy && newDate != null && (portion.asNumber() ?: 0.0) > 0 &&
                        quantity.asNumber() != null, onClick = {
                        val updated = JsonObject(item + mapOf("portion" to JsonPrimitive(portion.replace(',', '.')),
                            "quantity" to JsonPrimitive(quantity.replace(',', '.'))))
                        change(index, updated, requireNotNull(newDate))
                    }) { Text(stringResource(R.string.hc_save_edit)) }
                    TextButton(onClick = { deleting = true }) { Text(stringResource(R.string.hc_file_remove)) }
                }
                if (deleting) ConfirmRemoval(R.string.hc_file_remove, { deleting = false }) {
                    deleting = false
                    change(index, null, date)
                }
            }
        }
    }
    Disclosure(stringResource(R.string.hc_file_add)) {
        var search by rememberSaveable { mutableStateOf("") }
        PlanTextField(stringResource(R.string.hc_food_find), search, { search = it })
        val matches = remember(diary, search) {
            (diary.foods.map { "food" to it } + diary.recipes.map { "recipe" to it }).filter { (_, product) ->
                product.field("archived") != "true" && (product.title().contains(search, true) ||
                    product.field("barcode") == search)
            }.take(12)
        }
        for ((type, product) in matches) {
            TextButton(enabled = !vm.busy, onClick = {
                change(items.size, buildJsonObject {
                    put("type", type)
                    put("id", product.getValue("id"))
                    put("portion", product.getValue("portion"))
                    put("quantity", "1")
                    put("category", 0)
                }, date)
            }) { Text("${product.title()} · ${product.field("portion")} ${product.field("unit")} +") }
        }
    }
}
