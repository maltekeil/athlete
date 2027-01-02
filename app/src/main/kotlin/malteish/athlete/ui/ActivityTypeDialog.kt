package malteish.athlete.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch
import malteish.athlete.R
import malteish.athlete.data.ActivityType
import malteish.athlete.data.ActivityTypeDao
import malteish.athlete.data.StrengthDao
import malteish.athlete.data.activityNames
import malteish.athlete.data.newActivityType
import malteish.athlete.data.toExercise
import malteish.athlete.strength.Catalogue
import malteish.athlete.ui.strength.ToggleRow

private const val MAX_NAME_LENGTH = 200

@HiltViewModel
class ActivityTypeViewModel @Inject constructor(private val types: ActivityTypeDao, private val strength: StrengthDao) : ViewModel() {
    suspend fun ensureBike(): String =
        types.all().firstOrNull { isEBike(it.name) }?.ref ?: save(null, BIKE_NAME, true)

    /** Stores the activity and returns its reference. */
    suspend fun save(existing: ActivityType?, name: String, training: Boolean): String {
        val type = existing?.copy(name = name.trim(), training = training) ?: newActivityType(
            name, training, Catalogue(strength.exercises().mapNotNull { it.toExercise() }).all.activityNames(), types.all().map { it.ref }.toSet(), System.currentTimeMillis(),
        )
        types.save(type)
        return type.ref
    }
}

/** Name an activity, or change [existing]. [onSaved] gets its reference. */
@Composable
fun ActivityTypeDialog(existing: ActivityType?, onDismiss: () -> Unit, initialName: String = "", onSaved: (String) -> Unit) {
    val vm: ActivityTypeViewModel = viewModel()
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(existing?.name ?: initialName) }
    var training by rememberSaveable { mutableStateOf(existing?.training ?: true) }
    var saving by rememberSaveable { mutableStateOf(false) }
    val taken = LocalActivityTypes.current.values.any { it.ref != existing?.ref && it.name.equals(name.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.activity_new else R.string.activity_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    name, { name = it.take(MAX_NAME_LENGTH) }, label = { Text(stringResource(R.string.activity_name)) }, singleLine = true, isError = taken,
                    supportingText = if (taken) ({ Text(stringResource(R.string.activity_name_taken)) }) else null,
                )
                ToggleRow(stringResource(R.string.activity_training), training) { training = it }
                Muted(stringResource(R.string.activity_training_hint))
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && !taken && !saving, onClick = {
                saving = true
                scope.launch { onSaved(vm.save(existing, name, training)) }
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
