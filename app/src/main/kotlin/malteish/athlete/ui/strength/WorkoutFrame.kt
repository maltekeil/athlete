package malteish.athlete.ui.strength

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import malteish.athlete.R
import malteish.athlete.strength.Exercise
import malteish.athlete.strength.LoadConvention
import malteish.athlete.strength.SetFlags
import malteish.athlete.strength.SetValues
import malteish.athlete.strength.Workout
import malteish.athlete.ui.SectionCard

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

internal data class SetReceipt(val id: String, val entryId: String, val number: Int, val buttonTop: Float?)

/** A short list, or the disappearance of a copied row below the button, can limit scrolling. */
internal fun extraScrollSpace(shift: Int, contentEnd: Int, viewportEnd: Int): Int =
    if (shift <= 0) 0 else (viewportEnd + shift - contentEnd).coerceAtLeast(0)

internal class SetButtonPosition(private val list: LazyListState) {
    var extraBottomPx by mutableIntStateOf(0)
        private set

    suspend fun restore(previous: Float, current: Float) {
        val shift = (current - previous).roundToInt()
        if (shift == 0) return
        val layout = list.layoutInfo
        val last = layout.visibleItemsInfo.lastOrNull()
        if (last != null && last.index == layout.totalItemsCount - 1) {
            val end = last.offset + last.size + layout.afterContentPadding
            val missing = extraScrollSpace(shift, end, layout.viewportEndOffset)
            if (missing > 0) {
                extraBottomPx += missing
                snapshotFlow { list.layoutInfo.afterContentPadding }.first { it > layout.afterContentPadding }
            }
        }
        list.scrollBy(shift.toFloat())
    }
}

@Composable
internal fun InlineSetButton(
    number: Int, receipt: SetReceipt?, enabled: Boolean, position: SetButtonPosition, compact: Boolean = false,
    onConfirm: (Float?) -> Unit,
) {
    // Wait for this set's layout. History, the first timer and the switch from copied rows to
    // fields can all change height together. Only compensate once, leaving manual scrolling free.
    var top by remember(number) { mutableStateOf<Float?>(null) }
    if (receipt?.buttonTop != null && number == receipt.number + 1) {
        LaunchedEffect(receipt.id) {
            val newTop = snapshotFlow { top }.filterNotNull().first()
            position.restore(receipt.buttonTop, newTop)
        }
    }
    ConfirmSetButton(
        number, receipt?.number, enabled, onConfirm = { onConfirm(top) },
        modifier = Modifier.fillMaxWidth().onGloballyPositioned { top = it.positionInRoot().y },
        compact = compact,
    )
}

@Composable
private fun ConfirmSetButton(number: Int, confirmed: Int?, enabled: Boolean, onConfirm: () -> Unit, modifier: Modifier, compact: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick = onConfirm,
        enabled = enabled && confirmed == null,
        modifier = modifier.heightIn(min = 64.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        contentPadding = if (compact) PaddingValues(8.dp) else ButtonDefaults.ContentPadding,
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

/** Show both sets side by side, with the corresponding action immediately below each draft. */
@Composable
internal fun ParallelSetCard(
    title: String, exercise: Exercise, draft: SetDraft, showRir: Boolean, rest: String?,
    number: Int, receipt: SetReceipt?, position: SetButtonPosition, onEdit: (SetDraft) -> Unit,
    onConfirm: (Float?) -> Unit, modifier: Modifier,
) {
    SectionCard(null, modifier.fillMaxHeight(), inset = 10.dp) {
        Text(title, style = MaterialTheme.typography.titleMedium, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            stringResource(R.string.strength_next_set, number) + " · " + (rest ?: "–"),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SetFields(draft, exercise, showRir, compact = true, onChange = onEdit)
        InlineSetButton(number, receipt, draft.valid(exercise.profile), position, compact = true, onConfirm = onConfirm)
    }
}
