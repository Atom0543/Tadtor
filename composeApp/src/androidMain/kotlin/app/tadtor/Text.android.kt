package app.tadtor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.ceil

private val typefaces = HashMap<String, Typeface?>()

private fun typeface(path: String): Typeface? = synchronized(typefaces) {
    typefaces.getOrPut(path) { runCatching { Typeface.createFromFile(path) }.getOrNull() }
}

/** Lines laid out like the desktop paragraph: wrapped between words at [width] (Android breaks Thai by dictionary). */
private fun layout(spec: TextSpec, text: String, paint: TextPaint, width: Float): StaticLayout {
    val t = text.ifEmpty { " " }
    val align = if (spec.align == ALIGN_LEFT) Layout.Alignment.ALIGN_NORMAL else if (spec.align == ALIGN_RIGHT) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_CENTER
    return StaticLayout.Builder.obtain(t, 0, t.length, paint, maxOf(1, ceil(width).toInt())).setAlignment(align).setIncludePad(false).build()
}

private fun paint(spec: TextSpec, regular: String?, bold: String?): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = (if (spec.bold && bold != null) bold else regular)?.let { typeface(it) } ?: Typeface.DEFAULT
    textSize = spec.size
}

private fun StaticLayout.widest() = (0 until lineCount).maxOfOrNull { getLineWidth(it) } ?: 0f

actual fun textLines(spec: TextSpec, regular: String?, bold: String?, width: Float): List<String> {
    val l = layout(spec, spec.text, paint(spec, regular, bold), width)
    if (spec.text.isEmpty()) return emptyList()
    return (0 until l.lineCount).map { spec.text.substring(l.getLineStart(it), l.getLineEnd(it)).trim() }.filter { it.isNotEmpty() }
}

actual fun renderText(spec: TextSpec, regular: String?, bold: String?, chars: Int): ImageBitmap {
    val fakeBold = spec.bold && bold == null
    val fill = paint(spec, regular, bold).apply {
        color = spec.color.toInt()
        if (fakeBold) { style = Paint.Style.FILL_AND_STROKE; strokeWidth = spec.size * .035f; strokeJoin = Paint.Join.ROUND }
    }
    // measure with the whole text so a typewriter reveal never changes the frame
    val probe = layout(spec, spec.text, fill, if (spec.wrap > 0f) spec.wrap else 100_000f)
    val textW = ceil(probe.widest()) + 2f
    val textH = probe.height.toFloat()
    val hasBg = (spec.bg ushr 24) != 0L
    val padX = (if (hasBg) spec.size * .32f else spec.size * .08f) + spec.stroke
    val padY = (if (hasBg) spec.size * .16f else spec.size * .06f) + spec.stroke
    val slant = if (spec.italic) textH * .2f else 0f
    val w = ceil(textW + padX * 2 + slant).toInt().coerceAtLeast(1)
    val h = ceil(textH + padY * 2).toInt().coerceAtLeast(1)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    if (hasBg) {
        val r = spec.size * .22f
        c.drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = spec.bg.toInt() })
    }
    val shown = if (chars >= 0) spec.text.take(chars) else spec.text
    if (shown.isNotEmpty()) {
        c.save()
        c.translate(padX + slant, padY)
        if (spec.italic) c.skew(-.2f, 0f)
        if (spec.stroke > 0f) {
            val outline = TextPaint(fill).apply {
                color = spec.strokeColor.toInt(); style = Paint.Style.STROKE
                strokeWidth = spec.stroke * 2 + (if (fakeBold) spec.size * .035f else 0f); strokeJoin = Paint.Join.ROUND
            }
            layout(spec, shown, outline, textW).draw(c)
        }
        layout(spec, shown, fill, textW).draw(c)
        c.restore()
    }
    return bmp.asImageBitmap()
}
