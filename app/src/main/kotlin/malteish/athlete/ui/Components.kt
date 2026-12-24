package malteish.athlete.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import malteish.athlete.R

/** Keep the fill and outline together so the contrast tests cover the roles the tiles actually use. */
internal class TileStyle(colors: ColorScheme, accent: Color? = null) {
    val fill = accent ?: colors.surfaceContainer
    val border = BorderStroke(1.dp, colors.outlineVariant)
}

@Composable
internal fun TileSurface(
    modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.large, accent: Color? = null,
    content: @Composable () -> Unit,
) {
    val style = TileStyle(MaterialTheme.colorScheme, accent)
    Surface(modifier = modifier, shape = shape, color = style.fill, border = style.border, content = content)
}

@Composable
fun SectionCard(title: String?, modifier: Modifier = Modifier, inset: Dp = 16.dp, content: @Composable () -> Unit) {
    TileSurface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(inset), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title != null) Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

/** Labels a group of related actions or values. */
@Composable
fun SectionHeading(title: String) {
    Text(
        title, Modifier.padding(top = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.6.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * A choice among a few options; use instead of FilterChip. A selected chip is filled with the primary colour, carries
 * contrasting text and a checkmark, so the selection is visible without telling two greys apart (contrast in AthletePalette).
 */
@Composable
fun ChoiceChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        modifier = modifier,
        enabled = enabled,
        leadingIcon = if (selected) {
            { Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
        } else {
            null
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = colors.primary,
            selectedLabelColor = colors.onPrimary,
            selectedLeadingIconColor = colors.onPrimary,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = colors.outlineVariant,
            selectedBorderColor = colors.primary,
        ),
    )
}

/** Placeholder for something a later stage brings; says what and when, shows no invented data. */
@Composable
fun NotYet(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/**
 * A labelled value. Tapping it shows how it was obtained (spec 1.6: every number leads to source and formula).
 */
@Composable
fun MetricRow(
    label: String, value: String, origin: String? = null, explanation: String? = null,
    metric: GlossaryMetric? = null,
) {
    val resources = LocalResources.current
    val sheet = remember(label, metric, LocalConfiguration.current.locales) {
        metric ?: metricForCaption(label, resources::getString)
    }
    val hasHelp = sheet != null || !explanation.isNullOrBlank()
    var open by rememberSaveable(label, sheet) { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .then(
                if (!hasHelp) Modifier else Modifier.heightIn(min = 48.dp).clickable(
                    role = Role.Button,
                    onClickLabel = if (sheet != null) stringResource(R.string.glossary_help, stringResource(sheet.title))
                        else stringResource(if (open) R.string.ux_collapse else R.string.ux_expand),
                ) { open = !open },
            )
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                label + if (hasHelp) " ⓘ" else "",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 8.dp),
            )
            if (value.isNotEmpty()) Text(value, style = MaterialTheme.typography.bodyLarge.tabular(), fontWeight = FontWeight.Medium)
        }
        if (origin != null) Muted(origin)
        if (open && sheet != null) {
            MetricDialog(sheet, explanation) { open = false }
        } else if (open && !explanation.isNullOrBlank()) {
            Text(explanation, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

fun Context.granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

fun Context.openLocationSettings() {
    startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
