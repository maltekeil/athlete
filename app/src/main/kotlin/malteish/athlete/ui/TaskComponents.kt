package malteish.athlete.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import malteish.athlete.R
import malteish.athlete.sensor.SensorConnection
import malteish.athlete.sensor.SensorStatus

/** A chevron points right for a destination and down/up for an inline section. */
@Composable
internal fun TaskRow(
    title: String,
    summary: String?,
    @DrawableRes icon: Int?,
    expanded: Boolean?,
    titleLines: Int = Int.MAX_VALUE,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val state = expanded?.let { stringResource(if (it) R.string.ux_expanded else R.string.ux_collapsed) }
    val action = expanded?.let { stringResource(if (it) R.string.ux_collapse else R.string.ux_expand) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .semantics { if (state != null) stateDescription = state }
            .clickable(role = Role.Button, onClickLabel = action, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(22.dp), tint = colors.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = titleLines, overflow = TextOverflow.Ellipsis)
            if (summary != null) Text(
                summary, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            painterResource(R.drawable.ic_chevron), null,
            Modifier.size(20.dp).rotate(when (expanded) { null -> 0f; true -> -90f; false -> 90f }),
            tint = colors.onSurfaceVariant,
        )
    }
}

@Composable
fun NavigationRow(
    title: String,
    summary: String? = null,
    @DrawableRes icon: Int? = null,
    emphasized: Boolean = false,
    titleLines: Int = Int.MAX_VALUE,
    onClick: () -> Unit,
) {
    if (emphasized) TileSurface {
        TaskRow(title, summary, icon, null, titleLines, onClick)
    } else {
        Column {
            TaskRow(title, summary, icon, null, titleLines, onClick)
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
        }
    }
}

@Composable
fun Disclosure(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    initiallyExpanded: Boolean = false,
    @DrawableRes icon: Int? = null,
    content: @Composable () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    Column(modifier) {
        TaskRow(title, if (expanded) null else summary, icon, expanded) { expanded = !expanded }
        if (expanded) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                content()
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
    }
}

enum class Signal { READY, WAITING, WARNING, ATTENTION }

val SensorStatus.signal: Signal
    get() = when (connection) {
        SensorConnection.STREAMING -> if (contact == false) Signal.WARNING else Signal.READY
        SensorConnection.NO_PERMISSION, SensorConnection.BLUETOOTH_OFF, SensorConnection.RECONNECTING -> Signal.ATTENTION
        SensorConnection.NOT_SET_UP, SensorConnection.IDLE, SensorConnection.CONNECTING, SensorConnection.CONNECTED -> Signal.WAITING
    }

fun SensorStatus.statusText(): Int = when (connection) {
    SensorConnection.STREAMING -> if (contact == false) R.string.morning_no_contact else R.string.ux_ready
    SensorConnection.NOT_SET_UP -> R.string.sensor_not_set_up
    SensorConnection.NO_PERMISSION -> R.string.ux_permission
    SensorConnection.BLUETOOTH_OFF -> R.string.ux_bluetooth
    SensorConnection.IDLE -> R.string.ux_idle
    SensorConnection.CONNECTING -> R.string.ux_connecting
    SensorConnection.CONNECTED -> R.string.ux_waiting
    SensorConnection.RECONNECTING -> R.string.ux_reconnecting
}

@Composable
fun Signal.color() = when (this) {
    Signal.READY -> MaterialTheme.colorScheme.primary
    Signal.WAITING, Signal.WARNING -> MaterialTheme.colorScheme.tertiary
    Signal.ATTENTION -> MaterialTheme.colorScheme.error
}

@Composable
fun SignalLabel(signal: Signal, title: String, subtitle: String? = null, prominent: Boolean = false, announce: Boolean = true) {
    val mark = when (signal) {
        Signal.READY -> R.drawable.ic_check
        Signal.WAITING -> R.drawable.ic_clock
        Signal.WARNING, Signal.ATTENTION -> R.drawable.ic_attention
    }
    Row(
        Modifier.semantics(mergeDescendants = true) { if (announce) liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painterResource(mark), null,
            Modifier.size(if (prominent) 44.dp else 30.dp).background(signal.color(), CircleShape).padding(if (prominent) 9.dp else 5.dp),
            tint = MaterialTheme.colorScheme.background,
        )
        Column(Modifier.weight(1f, fill = false)) {
            Text(title, style = if (prominent) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium, color = signal.color())
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SensorIndicator(status: SensorStatus, onManage: (() -> Unit)? = null) {
    val subtitle = listOfNotNull(
        status.device?.name, status.batteryPercent?.let { stringResource(R.string.sensor_battery, it) },
    ).joinToString(" · ").ifEmpty { null }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).then(
            if (onManage == null) Modifier else Modifier.clickable(
                role = Role.Button, onClickLabel = stringResource(R.string.action_manage_sensor), onClick = onManage,
            ),
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) { SignalLabel(status.signal, stringResource(status.statusText()), subtitle) }
        if (onManage != null) Icon(painterResource(R.drawable.ic_chevron), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A missing strap is an offer, not a fault: small, neutral, one tap to the strap page. */
@Composable
fun SensorHint(status: SensorStatus, onManage: () -> Unit) {
    val ready = status.signal == Signal.READY
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onManage),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(painterResource(R.drawable.ic_heart), null, Modifier.size(18.dp), tint = if (ready) colors.primary else colors.onSurfaceVariant)
        Text(
            stringResource(when (status.connection) {
                SensorConnection.STREAMING -> status.statusText()
                SensorConnection.CONNECTING, SensorConnection.CONNECTED -> R.string.ux_connecting
                else -> R.string.movement_connect_strap
            }),
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
        )
    }
}

/** Equal-width alternatives keep their positions as the selection changes. */
@Composable
fun ChoicePair(first: String, second: String, firstSelected: Boolean, onSelect: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surfaceContainerHigh, shape = MaterialTheme.shapes.large) {
        Row(
            Modifier.fillMaxWidth().selectableGroup().padding(4.dp).height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(first, second).forEachIndexed { index, text ->
                val selected = (index == 0) == firstSelected
                val fill = if (selected) colors.onSurface else colors.surfaceContainerHigh
                val ink = if (selected) colors.surface else colors.onSurfaceVariant
                Row(
                    Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp).clip(MaterialTheme.shapes.medium)
                        .background(fill).selectable(selected, role = Role.RadioButton) { onSelect(index == 0) }.padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selected) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), tint = ink)
                    Text(text, color = ink, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/** Keep related actions together without adding an extra navigation step. */
@Composable
internal fun MenuSection(title: String, content: @Composable () -> Unit) {
    TileSurface {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Text(
                title, Modifier.padding(horizontal = 16.dp, vertical = 10.dp).semantics { heading() },
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            )
            content()
        }
    }
}

@Composable
internal fun MenuRow(
    title: String,
    @DrawableRes icon: Int,
    summary: String? = null,
    onClick: () -> Unit,
) {
    TaskRow(title, summary, icon, expanded = null, onClick = onClick)
}
