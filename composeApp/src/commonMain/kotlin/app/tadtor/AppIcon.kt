package app.tadtor

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter

/** The Tadtor icon: a white tile holding a gradient play mark sliced through by a cut. */
fun DrawScope.drawTadtorIcon() {
    val s = size.minDimension
    val pad = s * .04f
    drawRoundRect(Color.White, Offset(pad, pad), Size(s - 2 * pad, s - 2 * pad), CornerRadius(s * .22f))
    val play = Path().apply {
        moveTo(s * .36f, s * .26f); lineTo(s * .76f, s * .5f); lineTo(s * .36f, s * .74f); close()
    }
    val brush = Brush.linearGradient(
        listOf(Color(0xFF7B5CFF), Color(0xFFE8457C), Color(0xFFFFA62B)),
        Offset(s * .3f, s * .22f), Offset(s * .78f, s * .78f),
    )
    drawPath(play, brush)
    drawPath(play, brush, style = Stroke(s * .09f, join = StrokeJoin.Round))
    // the cut
    drawLine(Color.White, Offset(s * .22f, s * .64f), Offset(s * .86f, s * .4f), s * .055f, StrokeCap.Round)
}

@Composable
fun TadtorMark(modifier: Modifier) {
    Canvas(modifier) { drawTadtorIcon() }
}

/** The same icon for the window title bar and the taskbar. */
object TadtorIcon : Painter() {
    override val intrinsicSize = Size(256f, 256f)
    override fun DrawScope.onDraw() = drawTadtorIcon()
}
