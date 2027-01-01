package malteish.athlete.ui.health

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.NumberFormat
import java.time.LocalDate
import malteish.athlete.ui.plan.DatePickDialog
import malteish.athlete.R
import malteish.athlete.health.*
import malteish.athlete.ui.*

@Composable
fun StepsScreen(vm: HealthViewModel = viewModel()) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var refresh by remember { mutableIntStateOf(0) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        denied = !allowed
        if (allowed) refresh++
    }
    val today = rememberToday()
    var end by rememberSaveable { mutableStateOf<String?>(null) }
    val date = end?.let(LocalDate::parse) ?: today
    var picking by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(false) }
    var state by remember { mutableStateOf<StepsState>(StepsState.Loading) }
    LaunchedEffect(lifecycle, refresh, vm, date, today) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            state = StepsState.Loading
            history = vm.reader.granted(HISTORY)
            val last = if (history && date in BEGINNING.plusDays(6)..today) date else today
            state = loadSteps(vm.reader.available(), vm.reader.granted(READ_STEPS), today = last, read = vm.reader::steps)
        }
    }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Muted(stringResource(R.string.hc_steps_intro))
        if (history && state !is StepsState.PermissionNeeded) {
            OutlinedButton(onClick = { picking = true }) {
                Text(stringResource(R.string.hc_week_end, date.label(LocalConfiguration.current.locales[0])))
            }
            if (picking) DatePickDialog(date, onDismiss = { picking = false }) {
                picking = false
                end = it.coerceIn(BEGINNING.plusDays(6), today).toString()
            }
            if (end != null) TextButton(onClick = { end = null }) { Text(stringResource(R.string.hc_today)) }
        }
        when (val result = state) {
            StepsState.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
            StepsState.Unavailable -> Muted(stringResource(R.string.hc_no_service))
            StepsState.PermissionNeeded -> {
                Button(onClick = { request.launch(READ_STEPS) }) { Text(stringResource(R.string.hc_steps_allow)) }
                if (denied) Muted(stringResource(R.string.hc_steps_denied))
            }
            StepsState.Failed -> Text(stringResource(R.string.hc_steps_failed), color = MaterialTheme.colorScheme.error)
            is StepsState.Week -> StepTotals(result)
        }
        if (state is StepsState.Week || state == StepsState.Failed) {
            OutlinedButton(onClick = { refresh++ }) { Text(stringResource(R.string.hc_steps_refresh)) }
        }
        if (state != StepsState.Unavailable) PermissionSettings()
    }
}

@Composable
private fun StepTotals(week: StepsState.Week) {
    val locale = LocalConfiguration.current.locales[0]
    val numbers = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    SectionCard(if (week.today == LocalDate.now()) stringResource(R.string.hc_today) else week.today.label(locale)) {
        val today = week.totals[week.today]
        if (today == null) Muted(stringResource(if (week.today == LocalDate.now()) R.string.hc_steps_empty else R.string.hc_old_empty))
        else Text(numbers.format(today), style = MaterialTheme.typography.displaySmall)
    }
    if (week.totals.isNotEmpty()) {
        SectionCard(stringResource(R.string.hc_steps_previous)) {
            for (day in week.dates.drop(1)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(Format.shortDate(day, week.today, locale), Modifier.weight(1f))
                    Text(week.totals[day]?.let { numbers.format(it) } ?: "—")
                }
            }
        }
    }
}
