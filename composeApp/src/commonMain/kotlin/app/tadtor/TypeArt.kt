package app.tadtor

import androidx.compose.foundation.Canvas
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

private val waveHeights = floatArrayOf(.30f, .55f, .42f, .78f, .62f, .95f, .70f, .48f, .84f, .58f, .36f, .66f, .90f, .52f, .40f, .72f, .60f, .34f, .50f, .28f)

/** Small drawn emblem of a project type: a film frame, a waveform, or stacked layers. */
@Composable
fun TypeArt(type: Int, modifier: Modifier) {
    val c = typeColor(type)
    Canvas(modifier) {
        if (type == TYPE_VIDEO) drawFilm(this, c) else if (type == TYPE_AUDIO) drawWave(this, c) else drawLayers(this, c)
    }
}

private fun drawFilm(d: DrawScope, c: androidx.compose.ui.graphics.Color) = with(d) {
    val h = size.height * .62f
    val w = h * 16f / 9f
    val left = (size.width - w) / 2f
    val top = (size.height - h) / 2f
    drawRoundRect(c.copy(alpha = .16f), Offset(left, top), Size(w, h), CornerRadius(6f))
    drawRoundRect(c, Offset(left, top), Size(w, h), CornerRadius(6f), style = Stroke(2f))
    val holes = 9
    val gap = w / holes
    for (i in 0 until holes) {
        val x = left + gap * i + gap * .3f
        drawRoundRect(c.copy(alpha = .55f), Offset(x, top + 5f), Size(gap * .4f, h * .07f), CornerRadius(1.5f))
        drawRoundRect(c.copy(alpha = .55f), Offset(x, top + h - 5f - h * .07f), Size(gap * .4f, h * .07f), CornerRadius(1.5f))
    }
    val cx = size.width / 2f
    val cy = size.height / 2f
    val r = h * .17f
    val tri = Path().apply {
        moveTo(cx - r * .7f, cy - r)
        lineTo(cx + r, cy)
        lineTo(cx - r * .7f, cy + r)
        close()
    }
    drawPath(tri, c)
}

private fun drawWave(d: DrawScope, c: androidx.compose.ui.graphics.Color) = with(d) {
    val n = waveHeights.size
    val span = size.width * .72f
    val left = (size.width - span) / 2f
    val step = span / n
    val bar = step * .5f
    val mid = size.height / 2f
    for (i in 0 until n) {
        val bh = size.height * .62f * waveHeights[i]
        val x = left + step * i + (step - bar) / 2f
        drawRoundRect(c, Offset(x, mid - bh / 2f), Size(bar, bh), CornerRadius(bar / 2f))
    }
}

private fun drawLayers(d: DrawScope, c: androidx.compose.ui.graphics.Color) = with(d) {
    val s = size.height * .48f
    val cx = size.width / 2f
    val cy = size.height / 2f
    val shift = s * .22f
    for (i in 2 downTo 0) {
        val o = Offset(cx - s / 2f + shift * (i - 1), cy - s / 2f - shift * (i - 1))
        val alpha = if (i == 0) 1f else if (i == 1) .55f else .28f
        drawRoundRect(c.copy(alpha = alpha * .22f), o, Size(s, s), CornerRadius(6f))
        drawRoundRect(c.copy(alpha = alpha), o, Size(s, s), CornerRadius(6f), style = Stroke(2f))
    }
    val front = Offset(cx - s / 2f - shift, cy - s / 2f + shift)
    drawCircle(c, s * .1f, Offset(front.x + s * .3f, front.y + s * .32f))
    val hill = Path().apply {
        moveTo(front.x + s * .12f, front.y + s * .86f)
        lineTo(front.x + s * .45f, front.y + s * .5f)
        lineTo(front.x + s * .62f, front.y + s * .68f)
        lineTo(front.x + s * .74f, front.y + s * .58f)
        lineTo(front.x + s * .9f, front.y + s * .86f)
        close()
    }
    drawPath(hill, c)
}
