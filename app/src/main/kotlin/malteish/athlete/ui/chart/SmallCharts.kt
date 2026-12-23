package malteish.athlete.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import malteish.athlete.ui.tabular

/*
 * Two small charts for overviews. They have no gestures and no axis of their own: the surrounding text names the values
 * and describes the chart for screen readers. TimeSeriesChart is the one to explore values with.
 */

/** [text] is written above the bar; null means there is nothing, drawn as a flat neutral mark. */
class Bar(val label: String, val value: Long, val text: String?, val onClick: (() -> Unit)? = null, val menu: @Composable () -> Unit = {})

/** Bars of equal width from zero. A clickable bar can be tapped over its whole column. */
@Composable
fun BarRow(bars: List<Bar>, color: Color, describe: (Int) -> String? = { null }) {
    val colors = MaterialTheme.colorScheme
    val top = bars.maxOf { it.value }.coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().heightIn(min = 104.dp).height(IntrinsicSize.Max)) {
        bars.forEachIndexed { index, bar ->
            Box(Modifier.weight(1f).fillMaxHeight().then(bar.onClick?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier)) {
                Column(
                    Modifier.fillMaxWidth().fillMaxHeight().clearAndSetSemantics { describe(index)?.let { contentDescription = it } },
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom), horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    bar.text?.let { Text(it, style = MaterialTheme.typography.labelMedium.tabular(), maxLines = 1, softWrap = false) }
                    Box(
                        Modifier.fillMaxWidth(0.56f).height(if (bar.text == null) 3.dp else (64.dp * (bar.value.toFloat() / top)).coerceAtLeast(6.dp))
                            .background(if (bar.text == null) colors.outlineVariant else color, RoundedCornerShape(3.dp)),
                    )
                    // A date may be wider than its bar; the caller leaves every other label empty then.
                    Text(
                        bar.label, Modifier.wrapContentWidth(unbounded = true), style = MaterialTheme.typography.labelMedium.tabular(),
                        color = colors.onSurfaceVariant, maxLines = 1, softWrap = false,
                    )
                }
                bar.menu()
            }
        }
    }
}

/** A line with a mark per value, scaled to its own lowest and highest one. Needs two points or more, sorted by x. */
@Composable
fun Sparkline(points: List<ChartPoint>, color: Color, modifier: Modifier = Modifier) {
    val low = points.minOf { it.y }
    val high = points.maxOf { it.y }
    val from = points.first().x
    val span = (points.last().x - from).coerceAtLeast(1)
    Canvas(modifier.fillMaxWidth().height(44.dp).padding(4.dp)) {
        fun at(p: ChartPoint) = Offset(
            (p.x - from).toFloat() / span * size.width,
            if (high == low) size.height / 2 else ((high - p.y) / (high - low) * size.height).toFloat(),
        )
        val path = Path()
        points.map(::at).forEachIndexed { i, o -> if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
        drawPath(path, color, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
        for (p in points) drawCircle(color, 3.dp.toPx(), at(p))
    }
}
