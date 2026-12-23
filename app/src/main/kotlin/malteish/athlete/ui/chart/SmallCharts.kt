package malteish.athlete.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import malteish.athlete.ui.tabular

/*
 * Two small charts for overviews. They have no gestures and no axis of their own: the surrounding text names the values
 * and describes the chart for screen readers. TimeSeriesChart is the one to explore values with.
 */

/** [text] is written above the bar; null means there is nothing, drawn as a flat neutral mark. */
class Bar(val label: String, val value: Long, val text: String?, val onClick: (() -> Unit)? = null, val menu: @Composable () -> Unit = {})

/** Bars of equal width from zero. Labels are thinned out, counted from the last bar, if they would collide. A clickable bar can be tapped over its whole column. */
@Composable
fun BarRow(bars: List<Bar>, color: Color, describe: (Int) -> String? = { null }) {
    val colors = MaterialTheme.colorScheme
    val top = bars.maxOf { it.value }.coerceAtLeast(1)
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelMedium.tabular()
    BoxWithConstraints {
        val step = labelStep(
            bars.maxOf { measurer.measure(it.label, style).size.width } + with(LocalDensity.current) { 6.dp.toPx() }, constraints.maxWidth.toFloat() / bars.size,
        )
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
                        Text(
                            if ((bars.lastIndex - index) % step == 0) bar.label else "", Modifier.wrapContentWidth(unbounded = true), style = MaterialTheme.typography.labelMedium.tabular(),
                            color = colors.onSurfaceVariant, maxLines = 1, softWrap = false,
                        )
                    }
                    bar.menu()
                }
            }
        }
    }
}

/** A line with a mark per value, scaled by [sparkHeights]. Needs two points or more, sorted by x. */
@Composable
fun Sparkline(points: List<ChartPoint>, color: Color, modifier: Modifier = Modifier) {
    val heights = sparkHeights(points.map { it.y })
    val from = points.first().x
    val span = (points.last().x - from).coerceAtLeast(1)
    Canvas(modifier.fillMaxWidth().height(44.dp).padding(4.dp)) {
        val dots = points.mapIndexed { i, p -> Offset((p.x - from).toFloat() / span * size.width, (1 - heights[i]) * size.height) }
        val path = Path()
        dots.forEachIndexed { i, o -> if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
        drawPath(path, color, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
        for (dot in dots) drawCircle(color, 3.dp.toPx(), dot)
    }
}
