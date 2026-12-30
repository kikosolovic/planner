package app.lifeplan.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The app has four icons: plus, tick, back and close. */
enum class Icon { Plus, Tick, Back, Close }

@Composable
fun IconMark(icon: Icon, color: Color, modifier: Modifier = Modifier, size: Dp = 24.dp, stroke: Dp = 2.5.dp) {
    Canvas(modifier.size(size)) { drawIcon(icon, color, stroke.toPx()) }
}

fun DrawScope.drawIcon(icon: Icon, color: Color, strokePx: Float, center: Offset = this.center, extent: Float = size.minDimension) {
    val s = extent
    val l = center.x - s / 2
    val t = center.y - s / 2
    fun p(x: Float, y: Float) = Offset(l + x * s, t + y * s)
    val cap = StrokeCap.Square
    when (icon) {
        Icon.Plus -> {
            drawLine(color, p(0.5f, 0.15f), p(0.5f, 0.85f), strokePx, cap)
            drawLine(color, p(0.15f, 0.5f), p(0.85f, 0.5f), strokePx, cap)
        }
        Icon.Close -> {
            drawLine(color, p(0.2f, 0.2f), p(0.8f, 0.8f), strokePx, cap)
            drawLine(color, p(0.8f, 0.2f), p(0.2f, 0.8f), strokePx, cap)
        }
        Icon.Back -> {
            val path = Path().apply {
                moveTo(p(0.62f, 0.15f).x, p(0.62f, 0.15f).y)
                lineTo(p(0.3f, 0.5f).x, p(0.3f, 0.5f).y)
                lineTo(p(0.62f, 0.85f).x, p(0.62f, 0.85f).y)
            }
            drawPath(path, color, style = Stroke(strokePx, cap = StrokeCap.Square, join = StrokeJoin.Miter))
        }
        Icon.Tick -> {
            val path = Path().apply {
                moveTo(p(0.2f, 0.52f).x, p(0.2f, 0.52f).y)
                lineTo(p(0.42f, 0.72f).x, p(0.42f, 0.72f).y)
                lineTo(p(0.8f, 0.3f).x, p(0.8f, 0.3f).y)
            }
            drawPath(path, color, style = Stroke(strokePx, cap = StrokeCap.Square, join = StrokeJoin.Miter))
        }
    }
}
