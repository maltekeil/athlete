package malteish.athlete.ui.strength

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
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
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
import malteish.athlete.strength.LiftRecord
import malteish.athlete.strength.LoadConvention
import malteish.athlete.strength.SetFlags
import malteish.athlete.strength.SetValues
import malteish.athlete.strength.Workout
import malteish.athlete.strength.isAddedLoad

internal data class WeightCandidate(
    val id: String,
    val exercise: Exercise,
    val values: SetValues,
    val flags: SetFlags,
    val history: List<Workout>,
)

internal data class RecordNotice(val id: String, val exercise: Exercise, val best: LiftRecord)

@Composable
internal fun WorkoutFrame(
    record: RecordNotice?, onDismiss: () -> Unit, saved: SavedMark?, onSavedShown: () -> Unit, content: @Composable ColumnScope.() -> Unit,
) {
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        Column(Modifier.fillMaxSize(), content = content)
        if (saved != null) key(saved.id) { RisingCheck(saved, origin, Modifier.align(AbsoluteAlignment.TopLeft), onSavedShown) }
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
                val side = record.exercise.loadConvention == LoadConvention.PER_SIDE
                val load = (if (isAddedLoad(record.exercise.profile)) "+" else "") + decimal(record.best.loadMilli, locale())
                val name = record.exercise.name(catalogueLanguage())
                val (title, details) = when (val best = record.best) {
                    is LiftRecord.MaxWeight ->
                        stringResource(if (side) R.string.ux_weight_record_side else R.string.ux_weight_record, load) to name
                    is LiftRecord.SetCount -> {
                        val title = pluralStringResource(R.plurals.ux_set_record, best.count, best.count)
                        val threshold = stringResource(if (side) R.string.ux_record_side else R.string.ux_record_load, load, best.reps)
                        title to "$name · $threshold"
                    }
                }
                Text(
                    title,
                    color = colors.onPrimaryContainer, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
                )
                Text(
                    details, color = colors.onPrimaryContainer,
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

/** Until its layout has settled, a stored set keeps the next button under the finger that tapped at [buttonTop]. */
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
    number: Int, receipt: SetReceipt?, enabled: Boolean, position: SetButtonPosition,
    onConfirm: (top: Float?, center: Offset?) -> Unit,
) {
    // Wait for this set's layout. History, the first timer and the switch from copied rows to
    // fields can all change height together. Only compensate once, leaving manual scrolling free.
    var top by remember(number) { mutableStateOf<Float?>(null) }
    var center by remember { mutableStateOf<Offset?>(null) }
    if (receipt?.buttonTop != null && number == receipt.number + 1) {
        LaunchedEffect(receipt.id) {
            val newTop = snapshotFlow { top }.filterNotNull().first()
            position.restore(receipt.buttonTop, newTop)
        }
    }
    Button(
        onClick = { onConfirm(top, center) }, enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).semantics { liveRegion = LiveRegionMode.Polite }
            .onGloballyPositioned { top = it.positionInRoot().y; center = it.centerInRoot() },
    ) {
        Text(stringResource(R.string.ux_next_set, number), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

internal fun LayoutCoordinates.centerInRoot(): Offset = positionInRoot() + Offset(size.width / 2f, size.height / 2f)

/** The acknowledgement of a stored set, rising from [center], the tapped button's place on the screen. */
internal data class SavedMark(val id: String, val number: Int, val center: Offset)

private const val MARK_MS = 900

/** Drawn above the list, so no card clips it, and without touch handling, so the button below stays usable. */
@Composable
private fun RisingCheck(mark: SavedMark, frame: Offset, modifier: Modifier, onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    // With system animations off, the check stands still above the button for the same time.
    val moving = remember { ValueAnimator.areAnimatorsEnabled() }
    LaunchedEffect(Unit) { if (moving) progress.animateTo(1f, tween(MARK_MS, easing = LinearEasing)) }
    LaunchedEffect(Unit) {
        delay(MARK_MS.toLong())
        onDone()
    }
    val colors = MaterialTheme.colorScheme
    val label = stringResource(R.string.ux_set_saved, mark.number)
    Box(
        modifier.size(48.dp)
            .graphicsLayer {
                val t = progress.value
                translationX = mark.center.x - frame.x - size.width / 2
                val rise = 96.dp.toPx() * if (moving) LinearOutSlowInEasing.transform(t) else 1f
                // A card at the top edge leaves no room above it.
                translationY = (mark.center.y - frame.y - size.height / 2 - rise).coerceAtLeast(0f)
                alpha = ((1f - t) * 3).coerceIn(0f, 1f)
            }
            // The disc in the background colour keeps the green check visible in front of green buttons.
            .background(colors.surface, CircleShape).border(2.dp, colors.primary, CircleShape)
            .semantics { contentDescription = label; liveRegion = LiveRegionMode.Polite },
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(30.dp), tint = colors.primary) }
}
