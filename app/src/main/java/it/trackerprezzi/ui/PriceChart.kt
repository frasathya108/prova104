package it.trackerprezzi.ui

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import it.trackerprezzi.Format
import it.trackerprezzi.data.PricePoint
import kotlin.math.max

/**
 * Grafico "a gradini": il prezzo resta uguale finche' non cambia, e l'ultimo valore arriva fino a oggi.
 */
@Composable
fun PriceChart(points: List<PricePoint>, currency: String, modifier: Modifier = Modifier) {
    if (points.isEmpty()) return
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val measurer = rememberTextMeasurer()
    val sorted = remember(points) { points.sortedBy { it.timestamp } }
    val now = remember(points) { System.currentTimeMillis() }

    Canvas(modifier) {
        val t0 = sorted.first().timestamp
        val t1 = max(now, sorted.last().timestamp + 60_000)
        val prices = sorted.map { it.price }
        var lo = prices.min()
        var hi = prices.max()
        if (hi - lo < 0.01) {
            val pad = max(1.0, lo * 0.05)
            lo -= pad; hi += pad
        } else {
            val pad = (hi - lo) * 0.15
            lo -= pad; hi += pad
        }
        lo = max(0.0, lo)

        val yLabels = listOf(hi, (hi + lo) / 2, lo).map { Format.price(it, currency) }
        val labelWidth = yLabels.maxOf { measurer.measure(it, labelStyle).size.width }.toFloat()
        val bottomLabelHeight = measurer.measure("0", labelStyle).size.height.toFloat()

        val left = 0f
        val right = size.width - labelWidth - 8.dp.toPx()
        val top = 8.dp.toPx()
        val bottom = size.height - bottomLabelHeight - 6.dp.toPx()

        fun x(t: Long) = left + (right - left) * ((t - t0).toFloat() / (t1 - t0).toFloat())
        fun y(p: Double) = bottom - (bottom - top) * ((p - lo) / (hi - lo)).toFloat()

        // griglia ed etichette dei prezzi
        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 8f))
        listOf(hi, (hi + lo) / 2, lo).forEachIndexed { i, v ->
            val yy = y(v)
            drawLine(gridColor, Offset(left, yy), Offset(right, yy), strokeWidth = 1.dp.toPx(), pathEffect = dash)
            val layout = measurer.measure(yLabels[i], labelStyle)
            drawText(layout, topLeft = Offset(right + 8.dp.toPx(), yy - layout.size.height / 2f))
        }

        // linea a gradini
        val line = Path()
        line.moveTo(x(sorted.first().timestamp), y(sorted.first().price))
        for (i in 1 until sorted.size) {
            val px = x(sorted[i].timestamp)
            line.lineTo(px, y(sorted[i - 1].price))
            line.lineTo(px, y(sorted[i].price))
        }
        line.lineTo(x(t1), y(sorted.last().price))

        val fill = Path().apply {
            addPath(line)
            lineTo(x(t1), bottom)
            lineTo(x(sorted.first().timestamp), bottom)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.02f)), startY = top, endY = bottom))
        drawPath(line, lineColor, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

        // un punto per ogni cambio di prezzo
        sorted.forEach { drawCircle(lineColor, radius = 3.5.dp.toPx(), center = Offset(x(it.timestamp), y(it.price))) }

        // date in basso
        val startLabel = measurer.measure(Format.shortDate(t0), labelStyle)
        drawText(startLabel, topLeft = Offset(left, size.height - startLabel.size.height))
        val endLabel = measurer.measure("oggi", labelStyle)
        drawText(endLabel, topLeft = Offset(right - endLabel.size.width, size.height - endLabel.size.height))
    }
}
