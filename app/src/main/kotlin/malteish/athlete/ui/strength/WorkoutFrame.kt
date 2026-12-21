package malteish.athlete.ui.strength

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.random.Random
import kotlinx.coroutines.delay
import malteish.athlete.R
import malteish.athlete.strength.Exercise
import malteish.athlete.strength.LoadConvention
import malteish.athlete.strength.SetFlags
import malteish.athlete.strength.SetValues
import malteish.athlete.strength.Workout

internal data class WeightCandidate(
    val id: String,
    val exercise: Exercise,
    val values: SetValues,
    val flags: SetFlags,
    val history: List<Workout>,
)

@Composable
internal fun WorkoutFrame(record: WeightCandidate?, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize(), content = content)
        if (record != null) key(record.id) {
            LaunchedEffect(Unit) {
                delay(3000)
                onDismiss()
            }
            Confetti()
            val colors = MaterialTheme.colorScheme
            Column(
                Modifier.align(Alignment.TopCenter).padding(12.dp)
                    .background(colors.primaryContainer, MaterialTheme.shapes.large)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val label = if (record.exercise.loadConvention == LoadConvention.PER_SIDE) {
                    R.string.ux_weight_record_side
                } else R.string.ux_weight_record
                Text(
                    stringResource(label, decimal(requireNotNull(record.values.loadMilli), locale())),
                    color = colors.onPrimaryContainer, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
                )
                Text(
                    record.exercise.name(catalogueLanguage()), color = colors.onPrimaryContainer,
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private class Flake(val side: Int, val speed: Float, val lift: Float, val spin: Float, val color: Color)

@Composable
private fun Confetti() {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(1700, easing = LinearEasing)) }
    val flakes = remember {
        val colors = listOf(Color(0xFF61EDB7), Color(0xFFFFC857), Color(0xFF8DAAFF), Color(0xFFFF789B))
        List(84) { i ->
            Flake(if (i % 2 == 0) 1 else -1, 0.1f + Random.nextFloat() * 0.85f,
                1.6f + Random.nextFloat() * 1.1f, Random.nextFloat() * 900f, colors.random())
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val t = progress.value
        if (t <= 0f || t >= 1f) return@Canvas
        for (f in flakes) {
            val x = size.width * ((if (f.side == 1) 0f else 1f) + f.side * f.speed * t)
            val y = size.height * (0.65f - f.lift * t + 2.45f * t * t)
            val w = 5.dp.toPx() * abs(cos(f.spin * t * 0.02f))
            val h = 10.dp.toPx()
            rotate(f.spin * t, Offset(x, y)) {
                drawRect(f.color, Offset(x - w / 2, y - h / 2), Size(w, h), alpha = ((1f - t) * 4).coerceIn(0f, 1f))
            }
        }
    }
}

internal data class SetReceipt(val id: String, val entryId: String, val number: Int)

@Composable
internal fun ConfirmSetBar(number: Int, confirmed: Int?, enabled: Boolean, onConfirm: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), compact: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick = onConfirm,
        enabled = enabled && confirmed == null,
        modifier = modifier.heightIn(min = 64.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        colors = if (confirmed == null) ButtonDefaults.buttonColors() else ButtonDefaults.buttonColors(
            disabledContainerColor = colors.primaryContainer, disabledContentColor = colors.onPrimaryContainer,
        ),
    ) {
        Crossfade(targetState = confirmed, animationSpec = tween(140), label = "Set saved") { saved ->
            Text(
                if (saved == null) stringResource(if (compact) R.string.ux_log_set else R.string.ux_next_set, number)
                else stringResource(if (compact) R.string.ux_logged_set else R.string.ux_set_saved, saved),
                style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
            )
        }
    }
}

/** Both rows stay reachable regardless of the scroll position of the exercise cards. */
@Composable
internal fun ParallelSetBar(
    title: String, exercise: Exercise, draft: SetDraft, showRir: Boolean, rest: String?,
    number: Int, confirmed: Int?, onEdit: (SetDraft) -> Unit, onConfirm: () -> Unit,
) {
    var edit by remember(number) { mutableStateOf(false) }
    val valid = draft.valid(exercise.profile)
    HorizontalDivider()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.weight(1f).clickable(
                role = Role.Button, onClickLabel = stringResource(R.string.ux_edit_draft),
            ) { edit = true }.heightIn(min = 56.dp).padding(end = 6.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (valid) setText(draft.values(), exercise.profile) else stringResource(R.string.ux_enter_values),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.ux_pair_rest, rest ?: "–"),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ConfirmSetBar(
            number, confirmed, valid, onConfirm,
            modifier = Modifier.weight(0.95f), compact = true,
        )
    }
    if (edit) EditSetDialog(
        title, draft, exercise, showRir, onDismiss = { edit = false },
        onSave = { onEdit(it); edit = false },
    )
}
