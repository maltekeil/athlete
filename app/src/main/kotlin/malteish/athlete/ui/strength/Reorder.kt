package malteish.athlete.ui.strength

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import malteish.athlete.plan.TrainingRow

/** [ids] with [id] moved to the place of [target]. */
internal fun moved(ids: List<String>, id: String, target: String): List<String> {
    val index = ids.indexOf(target)
    if (id !in ids || index < 0) return ids
    return ids.toMutableList().apply { remove(id); add(index, id) }
}

/** These named rows with [id] moved to [index]; unchanged if the row is gone meanwhile. */
internal fun <T> List<Pair<String, T>>.withMoved(id: String, index: Int): List<Pair<String, T>> {
    val from = indexOfFirst { it.first == id }
    if (from < 0) return this
    return toMutableList().apply { val row = removeAt(from); add(index.coerceIn(0, size), row) }
}

internal class TrainingCard(
    val row: TrainingRow, val modifier: Modifier, val handle: Modifier, val up: (() -> Unit)?, val down: (() -> Unit)?,
) {
    @Composable fun Handle(name: String) = DragHandle(name, handle, up, down)
}

/** Both the live list and corrections use the same neighbours for dragging, the menu and accessibility. */
@Composable
internal fun trainingCards(list: LazyListState, owner: String, rows: List<TrainingRow>, vm: UnifiedViewModel): List<TrainingCard> {
    val byKey = remember(rows) { rows.associateBy { it.key } }
    val stored = remember(rows) { byKey.keys.toList() }
    val latestRows = rememberUpdatedState(byKey)
    val reorder = remember(list, owner) {
        Reorder(list) { _, keys, reset ->
            val current = latestRows.value
            if (keys.toSet() == current.keys) vm.reorder(owner, keys.map(current::getValue), reset) else reset()
        }
    }
    val order = reorder.order?.takeIf { it.toSet() == byKey.keys } ?: stored
    val latest = rememberUpdatedState(order)
    LaunchedEffect(stored, reorder.dragged) {
        if (reorder.dragged == null && order == stored) reorder.order = null
    }
    val edge = with(LocalDensity.current) { 88.dp.toPx() }
    LaunchedEffect(reorder.dragged) { reorder.scrollAtEdges(edge) }
    return remember(reorder, order, reorder.dragged) {
        order.mapIndexed { index, key ->
            fun shift(by: Int): (() -> Unit)? = order.getOrNull(index + by)?.let { target ->
                { reorder.move(order, key, target) }
            }
            TrainingCard(byKey.getValue(key), reorder.card(key), reorder.handle(key) { latest.value }, shift(-1), shift(1))
        }
    }
}

/** Show a new order at once and store it when the finger lifts. Keep headers and controls outside the order. */
internal class Reorder(private val list: LazyListState, private val onDrop: (id: String, order: List<String>, reset: () -> Unit) -> Unit) {
    /** Order while dragging, and until the stored order has arrived. */
    var order by mutableStateOf<List<String>?>(null)
    var dragged by mutableStateOf<String?>(null)
        private set
    private var top by mutableFloatStateOf(0f)
    private var before = emptyList<String>()

    private fun item(id: String): LazyListItemInfo? = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }

    private fun start(id: String, ids: List<String>) {
        top = (item(id) ?: return).offset.toFloat()
        before = ids
        order = ids
        dragged = id
    }

    private fun by(delta: Float) {
        top += delta
        swap()
    }

    private fun swap() {
        val id = dragged ?: return
        val ids = order ?: return
        val own = item(id) ?: return
        val index = ids.indexOf(id)
        val previous = ids.getOrNull(index - 1)?.let(::item)
        val next = ids.getOrNull(index + 1)?.let(::item)
        val target = when {
            next != null && top + own.size > next.offset + next.size / 2f && top > own.offset -> next
            previous != null && top < previous.offset + previous.size / 2f && top < own.offset -> previous
            else -> return
        }
        // The list keeps its first visible row by key. Without this it would scroll along when that row moves.
        if (list.firstVisibleItemIndex in listOf(own.index, target.index)) {
            list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        }
        order = moved(ids, id, target.key as String)
    }

    private fun end() {
        val id = dragged ?: return
        dragged = null
        val now = order ?: return
        if (now == before) order = null else save(id, now)
    }

    fun move(ids: List<String>, id: String, target: String) = save(id, moved(ids, id, target))

    private fun save(id: String, ids: List<String>) {
        order = ids
        onDrop(id, ids) { if (dragged == null && order == ids) order = null }
    }

    /** Scrolls while the card is held at an edge, so an exercise can be moved across a long training. */
    suspend fun scrollAtEdges(edge: Float) {
        while (dragged != null) {
            withFrameNanos { }
            val size = dragged?.let(::item)?.size ?: continue
            val layout = list.layoutInfo
            val over = top + minOf(size.toFloat(), edge) - layout.viewportEndOffset + edge
            val under = layout.viewportStartOffset + edge / 2 - top
            val step = when {
                over > 0 -> minOf(over / 6, edge / 6)
                under > 0 -> -minOf(under / 6, edge / 6)
                else -> continue
            }
            if (list.scrollBy(step) != 0f) swap()
        }
    }

    fun card(id: String): Modifier = if (dragged != id) Modifier else Modifier.zIndex(1f).graphicsLayer {
        translationY = item(id)?.let { top - it.offset } ?: 0f
        shadowElevation = 12f
    }

    fun handle(id: String, ids: () -> List<String>): Modifier = Modifier.pointerInput(id) {
        detectDragGestures(
            onDragStart = { start(id, ids()) }, onDragEnd = ::end, onDragCancel = ::end,
        ) { change, amount ->
            change.consume()
            by(amount.y)
        }
    }
}
