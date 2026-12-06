package app.tadtor

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeJoin
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Surface
import org.jetbrains.skia.Typeface
import org.jetbrains.skia.paragraph.Alignment
import org.jetbrains.skia.paragraph.FontCollection
import org.jetbrains.skia.paragraph.Paragraph
import org.jetbrains.skia.paragraph.ParagraphBuilder
import org.jetbrains.skia.paragraph.ParagraphStyle
import org.jetbrains.skia.paragraph.TextStyle
import org.jetbrains.skia.paragraph.TypefaceFontProvider
import kotlin.math.ceil

private val typefaces = HashMap<String, Typeface?>()

private fun typeface(path: String): Typeface? = synchronized(typefaces) {
    typefaces.getOrPut(path) { runCatching { FontMgr.default.makeFromFile(path, 0) }.getOrNull() }
}

private fun paragraph(spec: TextSpec, text: String, face: Typeface?, paint: Paint, width: Float): Paragraph {
    val provider = TypefaceFontProvider()
    if (face != null) provider.registerTypeface(face, "tadtor-face")
    val fonts = FontCollection().setDefaultFontManager(FontMgr.default)
    fonts.setAssetFontManager(provider)
    val style = TextStyle().setFontFamilies(arrayOf("tadtor-face", "Leelawadee UI", "Segoe UI", "Segoe UI Emoji")).setFontSize(spec.size).setForeground(paint)
    val ps = ParagraphStyle().apply {
        textStyle = style
        alignment = if (spec.align == ALIGN_LEFT) Alignment.LEFT else if (spec.align == ALIGN_RIGHT) Alignment.RIGHT else Alignment.CENTER
    }
    return ParagraphBuilder(ps, fonts).pushStyle(style).addText(text.ifEmpty { " " }).build().layout(width)
}

actual fun textLines(spec: TextSpec, regular: String?, bold: String?, width: Float): List<String> {
    val face = (if (spec.bold && bold != null) bold else regular)?.let { typeface(it) }
    val p = paragraph(spec, spec.text, face, Paint(), width)
    // line metrics count UTF-16 units, the same as Kotlin strings
    return p.lineMetrics.map { spec.text.substring(it.startIndex.toInt().coerceIn(0, spec.text.length), it.endIndex.toInt().coerceIn(0, spec.text.length)).trim() }.filter { it.isNotEmpty() }
}

actual fun renderText(spec: TextSpec, regular: String?, bold: String?, chars: Int): ImageBitmap {
    val face = (if (spec.bold && bold != null) bold else regular)?.let { typeface(it) }
    val fakeBold = spec.bold && bold == null
    val fill = Paint().apply {
        color = spec.color.toInt()
        isAntiAlias = true
        if (fakeBold) { mode = PaintMode.STROKE_AND_FILL; strokeWidth = spec.size * .035f; strokeJoin = PaintStrokeJoin.ROUND }
    }
    // measure with the whole text so a typewriter reveal never changes the frame
    val probe = paragraph(spec, spec.text, face, fill, if (spec.wrap > 0f) spec.wrap else 100_000f)
    val textW = ceil(if (spec.wrap > 0f) probe.longestLine else probe.maxIntrinsicWidth) + 2f
    val full = paragraph(spec, spec.text, face, fill, textW)
    val textH = ceil(full.height)
    val hasBg = (spec.bg ushr 24) != 0L
    val padX = (if (hasBg) spec.size * .32f else spec.size * .08f) + spec.stroke
    val padY = (if (hasBg) spec.size * .16f else spec.size * .06f) + spec.stroke
    val slant = if (spec.italic) textH * .2f else 0f
    val w = ceil(textW + padX * 2 + slant).toInt().coerceAtLeast(1)
    val h = ceil(textH + padY * 2).toInt().coerceAtLeast(1)
    val surface = Surface.makeRasterN32Premul(w, h)
    val c = surface.canvas
    if (hasBg) c.drawRRect(RRect.makeXYWH(0f, 0f, w.toFloat(), h.toFloat(), spec.size * .22f), Paint().apply { color = spec.bg.toInt(); isAntiAlias = true })
    val shown = if (chars >= 0) spec.text.take(chars) else spec.text
    if (shown.isNotEmpty()) {
        c.save()
        c.translate(padX + slant, padY)
        if (spec.italic) c.skew(-.2f, 0f)
        if (spec.stroke > 0f) {
            val outline = Paint().apply {
                color = spec.strokeColor.toInt(); isAntiAlias = true; mode = PaintMode.STROKE
                strokeWidth = spec.stroke * 2 + (if (fakeBold) spec.size * .035f else 0f); strokeJoin = PaintStrokeJoin.ROUND
            }
            paragraph(spec, shown, face, outline, textW).paint(c, 0f, 0f)
        }
        paragraph(spec, shown, face, fill, textW).paint(c, 0f, 0f)
        c.restore()
    }
    return surface.makeImageSnapshot().toComposeImageBitmap()
}
