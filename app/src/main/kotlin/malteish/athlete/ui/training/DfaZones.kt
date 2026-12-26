package malteish.athlete.ui.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import malteish.athlete.R
import malteish.athlete.data.SessionEntity
import malteish.athlete.recording.Sport
import malteish.athlete.training.HrZones
import malteish.athlete.training.ThresholdZones
import malteish.athlete.training.ZoneAnchor
import malteish.athlete.training.ZoneParams
import malteish.athlete.training.ZoneResult
import malteish.athlete.training.ZoneSet
import malteish.athlete.training.Zones
import malteish.athlete.ui.Format
import malteish.athlete.ui.Muted
import malteish.athlete.ui.plan.dateText

/**
 * The set stored for adopted estimates: manual boundaries, so each can be changed later. Resting and maximum heart rate
 * of [current] carry over because TRIMP reads them from the zone set.
 */
internal fun dfaZoneSet(current: ZoneSet?, zones: ThresholdZones, sport: Sport, today: LocalDate, source: String, protocol: String?) = ZoneSet(
    id = "", sport = sport, validFrom = today, anchor = ZoneAnchor.MANUAL,
    threshold1Bpm = zones.threshold1Bpm, threshold2Bpm = zones.threshold2Bpm,
    restBpm = current?.restBpm, maxBpm = current?.maxBpm, maxSource = current?.maxSource, ageYears = current?.ageYears,
    source = source, protocol = protocol, boundsBpm = zones.boundsBpm.orEmpty(),
)

/** Offers the heart rates estimated from a ramp as five zones for its sport, saved only after a look at old and new. */
@Composable
internal fun DfaZoneOffer(lt1: Int?, lt2: Int?, session: SessionEntity, vm: TrainingViewModel = viewModel()) {
    if (lt1 == null && lt2 == null) return
    val sets = vm.zoneSets.collectAsStateWithLifecycle().value ?: return
    val sport = Sport.valueOf(session.sport)
    val sportName = stringResource(Format.sportLabel(sport))
    val today = vm.today()
    val current = HrZones.validOn(sets, sport, today)
    val offer = HrZones.aroundThresholds(current, lt1, lt2)
    val protocol = when {
        lt2 == null -> stringResource(R.string.dfa_zones_only_1)
        lt1 == null -> stringResource(R.string.dfa_zones_only_2)
        else -> null
    }
    val source = stringResource(R.string.dfa_zones_source, dateText(LocalDate.parse(session.localDate)))
    val draft = dfaZoneSet(current, offer, sport, today, source, protocol)
    val new = (HrZones.zones(draft) as? ZoneResult.Ok)?.zones
    val active = new != null && current?.boundsBpm == draft.boundsBpm
    var asking by rememberSaveable { mutableStateOf(false) }
    when {
        offer.threshold1Bpm == null || offer.threshold2Bpm == null -> Muted(stringResource(R.string.dfa_zones_missing))
        new == null -> Muted(stringResource(R.string.dfa_zones_close, ZoneParams.MIN_THRESHOLD_GAP_BPM))
        active -> Text(stringResource(R.string.dfa_zones_active, sportName))
        else -> Button(onClick = { asking = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.dfa_zones_apply)) }
    }
    if (!asking || new == null || active) return
    val old = (current?.let(HrZones::zones) as? ZoneResult.Ok)?.zones
    AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(stringResource(R.string.dfa_zones_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.dfa_zones_scope, sportName))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    ZoneColumn(stringResource(R.string.dfa_zones_old), old, Modifier.weight(1f))
                    ZoneColumn(stringResource(R.string.dfa_zones_new), new, Modifier.weight(1f))
                }
                if (lt1 == null) Text(stringResource(R.string.dfa_zones_keep_1, offer.threshold1Bpm!!))
                if (lt2 == null) Text(stringResource(R.string.dfa_zones_keep_2, offer.threshold2Bpm!!))
                if (old != null && old.count != new.count) Text(stringResource(R.string.dfa_zones_numbers))
                Muted(stringResource(R.string.dfa_zones_rule))
            }
        },
        confirmButton = {
            TextButton(onClick = { asking = false; vm.addZoneSet(draft) {} }) { Text(stringResource(R.string.hc_apply)) }
        },
        dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun ZoneColumn(title: String, zones: Zones?, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        if (zones == null) Text("–")
        else repeat(zones.count) { i -> Text(zones.label(i) + " · " + zoneRangeText(zones, i)) }
    }
}
