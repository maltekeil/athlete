package malteish.athlete.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import malteish.athlete.R
import malteish.athlete.recording.LiveState
import malteish.athlete.recording.Sport
import malteish.athlete.training.HrZones
import malteish.athlete.training.ZoneResult
import malteish.athlete.training.ZoneSet
import malteish.athlete.training.Zones
import malteish.athlete.ui.training.zoneRangeText

internal fun liveStartDate(live: LiveState): LocalDate =
    live.localDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        ?: Instant.ofEpochMilli(live.startUtcMs).atZone(ZoneId.systemDefault()).toLocalDate()

/** Zero-based like Zones.zoneOf. A live target never changes the saved zone set. */
internal const val DEFAULT_TARGET_ZONE = 1

internal data class LiveZoneReading(val current: Int, val offsetBpm: Int)

internal fun AthletePalette.liveZoneColor(offsetBpm: Int?): Color = when {
    offsetBpm == null -> textMuted
    offsetBpm < 0 -> secondary
    offsetBpm > 0 -> warning
    else -> primary
}

internal fun Zones.canTarget(index: Int): Boolean {
    if (index !in 0 until count) return false
    val (first, last) = wholeBpmRange(index)
    return (first ?: 1) <= (last ?: Int.MAX_VALUE)
}

/** Distance to the nearest included whole bpm. An open end cannot be exceeded. */
internal fun liveZoneReading(zones: Zones, target: Int, bpm: Int?): LiveZoneReading? {
    if (bpm == null || bpm <= 0 || !zones.canTarget(target)) return null
    val (first, last) = zones.wholeBpmRange(target)
    val offset = when {
        first != null && bpm < first -> bpm - first
        last != null && bpm > last -> bpm - last
        else -> 0
    }
    return LiveZoneReading(zones.zoneOf(bpm), offset)
}

@Composable
internal fun LiveZone(
    sessionId: String, sport: Sport, date: LocalDate, sets: List<ZoneSet>, bpm: Int?, plannedZone: Int? = null, onSetup: () -> Unit,
) {
    val set = remember(sets, sport, date) { HrZones.validOn(sets, sport, date) }
    val result = remember(set) { set?.let(HrZones::zones) as? ZoneResult.Ok }
    var manualTarget by rememberSaveable(sessionId, set?.id) { mutableIntStateOf(DEFAULT_TARGET_ZONE) }
    val target = plannedZone?.minus(1) ?: manualTarget
    if (result == null || !result.zones.canTarget(target)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (result != null) Text(stringResource(
                if (target !in 0 until result.zones.count) R.string.iv2_zone_missing else R.string.zone_empty_range,
            ), textAlign = TextAlign.Center)
            TextButton(onClick = onSetup, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(painterResource(R.drawable.ic_pulse), null, Modifier.size(22.dp))
                Text(
                    stringResource(R.string.ux_live_setup_zones, stringResource(Format.sportLabel(sport))),
                    Modifier.padding(start = 8.dp), textAlign = TextAlign.Center,
                )
            }
        }
        return
    }

    val zones = result.zones
    val reading = liveZoneReading(zones, target, bpm)
    val colors = MaterialTheme.colorScheme
    val accent = LocalTheme.current.palette.liveZoneColor(reading?.offsetBpm)
    val status = if (reading == null) stringResource(R.string.ux_live_no_hr) else {
        val difference = when {
            reading.offsetBpm < 0 -> stringResource(R.string.ux_live_below, -reading.offsetBpm)
            reading.offsetBpm > 0 -> stringResource(R.string.ux_live_above, reading.offsetBpm)
            else -> stringResource(R.string.ux_live_in_zone)
        }
        stringResource(R.string.ux_live_zone, zones.label(reading.current), difference)
    }

    var choosing by rememberSaveable(sessionId) { mutableStateOf(false) }
    val choose = stringResource(R.string.ux_live_choose_zone)
    Column(
        Modifier.fillMaxWidth().then(
            if (plannedZone == null) Modifier.clickable(role = Role.Button, onClickLabel = choose) { choosing = true } else Modifier
        ).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(status, style = MaterialTheme.typography.titleLarge.tabular(), color = accent, textAlign = TextAlign.Center)
        // The tall segment marks the current zone. The target retains its outline even without a signal.
        Row(
            Modifier.fillMaxWidth().height(14.dp), horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(zones.count) { i ->
                val segment = when (i) {
                    reading?.current -> Modifier.height(14.dp).background(accent, CircleShape)
                    target -> Modifier.height(10.dp).border(2.dp, colors.primary, CircleShape)
                    else -> Modifier.height(4.dp).background(colors.outline, CircleShape)
                }
                Box(Modifier.weight(1f).then(segment))
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.ux_live_target, zones.label(target), zoneRangeText(zones, target)),
                Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium.tabular(), textAlign = TextAlign.Center,
            )
            if (plannedZone == null) Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(18.dp).rotate(90f))
        }
        if (result.onlyOneThreshold && zones.count == 2) Muted(stringResource(R.string.zone_only_one_threshold))
        if (result.estimated) Muted(stringResource(R.string.zone_estimated))
    }
    if (choosing && plannedZone == null) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text(choose) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                    repeat(zones.count) { i ->
                        val enabled = zones.canTarget(i)
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .selectable(i == target, enabled = enabled, role = Role.RadioButton) {
                                    manualTarget = i
                                    choosing = false
                                },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected = i == target, onClick = null, enabled = enabled)
                            Text(stringResource(R.string.ux_live_zone, zones.label(i), zoneRangeText(zones, i)))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choosing = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
