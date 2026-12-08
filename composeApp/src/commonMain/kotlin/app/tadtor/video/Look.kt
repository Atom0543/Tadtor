package app.tadtor.video

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.tadtor.tr
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

const val FILTER_NONE = 0
const val FILTER_VIVID = 1
const val FILTER_WARM = 2
const val FILTER_COOL = 3
const val FILTER_BW = 4
const val FILTER_SEPIA = 5
const val FILTER_VINTAGE = 6
const val FILTER_FILM = 7
const val FILTER_PASTEL = 8
const val FILTER_DRAMA = 9
const val FILTER_MOODY = 10
const val FILTER_GOLDEN = 11
const val FILTER_NOIR = 12
const val FILTER_COUNT = 13

/**
 * Light and colour of one picture: a ready-made [filter] at [strength], then the adjustments, each -1..1 with 0
 * leaving it as it is ([fade] and [vignette] 0..1). [hue] turns the colours round by up to half a turn.
 */
@Serializable
data class Look(
    val filter: Int = FILTER_NONE,
    val strength: Float = 1f,
    val brightness: Float = 0f,
    val exposure: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val hue: Float = 0f,
    val fade: Float = 0f,
    val vignette: Float = 0f,
    // chroma key: the colour taken out (ARGB, 0 none), how far round it counts as that colour, and how soft the edge is
    val keyColor: Long = 0L,
    val keyRange: Float = KEY_RANGE,
    val keySoft: Float = KEY_SOFT,
    // while a rainbow plays: the colour (0..360 round the wheel) it is washed in, multiplied over it; -1 none
    @Transient val wash: Float = -1f,
) {
    val plain get() = this == PLAIN_LOOK
}

const val KEY_RANGE = .3f
const val KEY_SOFT = .12f

/** The usual backdrops: a green screen and a blue screen. */
const val KEY_GREEN = 0xFF00B140
const val KEY_BLUE = 0xFF0047BB

/**
 * Takes [look]'s key colour out of [px] (ARGB, straight alpha) in place. Colours are compared by hue and
 * saturation only (the U and V of YUV), so shadows on a green screen still count as green; within [Look.keyRange]
 * a pixel goes clear, over the next [Look.keySoft] it fades in, and what is left near the key loses its green
 * (or blue) cast. Brightness plays no part, so greys, black and white never go.
 */
fun keyPixels(px: IntArray, look: Look) {
    val k = look.keyColor.toInt()
    val kr = (k shr 16) and 0xFF
    val kg = (k shr 8) and 0xFF
    val kb = k and 0xFF
    val ku = -.169f * kr - .331f * kg + .5f * kb
    val kv = .5f * kr - .419f * kg - .081f * kb
    // the channel the backdrop is made of, held down to the others where it shows through (spill)
    val dom = if (kg >= kr && kg >= kb) 1 else if (kb >= kr) 2 else 0
    val lo = look.keyRange * 180f
    val hi = lo + look.keySoft * 180f
    for (i in px.indices) {
        val c = px[i]
        val a = (c ushr 24) and 0xFF
        if (a == 0) continue
        var r = (c shr 16) and 0xFF
        var g = (c shr 8) and 0xFF
        var b = c and 0xFF
        val u = -.169f * r - .331f * g + .5f * b
        val v = .5f * r - .419f * g - .081f * b
        val du = u - ku
        val dv = v - kv
        val d = kotlin.math.sqrt(du * du + dv * dv)
        val f = if (d <= lo) 0f else if (d >= hi) 1f else (d - lo) / (hi - lo)
        if (f <= 0f) { px[i] = 0; continue }
        if (d < hi + 40f) {
            if (dom == 1) g = minOf(g, maxOf(r, b)) else if (dom == 2) b = minOf(b, maxOf(r, g)) else r = minOf(r, maxOf(g, b))
        }
        px[i] = ((a * f).toInt() shl 24) or (r shl 16) or (g shl 8) or b
    }
}

/** [img] with [look]'s key colour taken out, worked out once per picture and kept for a little while. */
internal expect fun chromaKeyed(img: ImageBitmap, look: Look): ImageBitmap

val PLAIN_LOOK = Look()

@Composable
fun filterNames() = listOf(
    tr("ไม่มี", "None"), tr("สดใส", "Vivid"), tr("อบอุ่น", "Warm"), tr("เย็นตา", "Cool"), tr("ขาวดำ", "Black & white"),
    tr("ซีเปีย", "Sepia"), tr("วินเทจ", "Vintage"), tr("ฟิล์ม", "Film"), tr("พาสเทล", "Pastel"), tr("ดราม่า", "Dramatic"),
    tr("หม่น", "Moody"), tr("แสงทอง", "Golden"), tr("นัวร์", "Noir"),
)

/** A colour change as a 5x5 matrix on 0..1 colours (rows r, g, b, a, 1; the last column adds). */
private class M(val v: FloatArray) {
    operator fun times(o: M): M {
        val r = FloatArray(25)
        for (i in 0 until 5) for (j in 0 until 5) { var s = 0f; for (k in 0 until 5) s += v[i * 5 + k] * o.v[k * 5 + j]; r[i * 5 + j] = s }
        return M(r)
    }

    /** Partway from no change to this one. */
    fun toward(f: Float): M = M(FloatArray(25) { ID.v[it] + (v[it] - ID.v[it]) * f })

    fun colorFilter(): ColorFilter {
        // Compose takes 4x5 with the added part in 0..255
        val m = FloatArray(20) { val i = it / 5; val j = it % 5; if (j == 4) v[i * 5 + 4] * 255f else v[i * 5 + j] }
        return ColorFilter.colorMatrix(ColorMatrix(m))
    }

    companion object {
        val ID = M(FloatArray(25) { if (it % 6 == 0) 1f else 0f })
        fun rgb(r: Float, g: Float, b: Float, add: Float = 0f) = M(floatArrayOf(r, 0f, 0f, 0f, add, 0f, g, 0f, 0f, add, 0f, 0f, b, 0f, add, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f))
        fun of3(a: FloatArray) = M(floatArrayOf(a[0], a[1], a[2], 0f, 0f, a[3], a[4], a[5], 0f, 0f, a[6], a[7], a[8], 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f))
    }
}

private const val LR = .2126f
private const val LG = .7152f
private const val LB = .0722f

/** Each change, as the slider of the same name at [x] sets it. */
private fun brightness(x: Float) = M.rgb(1f, 1f, 1f, .25f * x)
private fun exposure(x: Float) = 2f.pow(x).let { M.rgb(it, it, it) }
private fun contrast(x: Float) = (1f + x).let { M.rgb(it, it, it, (1f - it) * .5f) }
private fun saturation(x: Float): M {
    val s = 1f + x
    val r = (1 - s) * LR
    val g = (1 - s) * LG
    val b = (1 - s) * LB
    return M.of3(floatArrayOf(r + s, g, b, r, g + s, b, r, g, b + s))
}
private fun temperature(x: Float) = M.rgb(1f + .15f * x, 1f + .02f * x, 1f - .15f * x)
private fun tint(x: Float) = M.rgb(1f + .04f * x, 1f - .12f * x, 1f + .04f * x)
private fun fade(x: Float) = M.rgb(1f - .35f * x, 1f - .35f * x, 1f - .35f * x, .2f * x)
private fun hue(x: Float): M {
    val a = x * PI.toFloat()
    val c = cos(a)
    val s = sin(a)
    return M.of3(floatArrayOf(
        .213f + c * .787f - s * .213f, .715f - c * .715f - s * .715f, .072f - c * .072f + s * .928f,
        .213f - c * .213f + s * .143f, .715f + c * .285f + s * .140f, .072f - c * .072f - s * .283f,
        .213f - c * .213f - s * .787f, .715f - c * .715f + s * .715f, .072f + c * .928f + s * .072f,
    ))
}
private val sepia = M.of3(floatArrayOf(.393f, .769f, .189f, .349f, .686f, .168f, .272f, .534f, .131f))

/** Ready-made filter [f] at full strength: its changes, the first one applied first. */
private fun filterMatrix(f: Int): M =
    if (f == FILTER_VIVID) contrast(.12f) * saturation(.4f)
    else if (f == FILTER_WARM) saturation(.08f) * temperature(.6f)
    else if (f == FILTER_COOL) brightness(.02f) * temperature(-.6f)
    else if (f == FILTER_BW) contrast(.1f) * saturation(-1f)
    else if (f == FILTER_SEPIA) contrast(.05f) * sepia
    else if (f == FILTER_VINTAGE) fade(.5f) * temperature(.35f) * saturation(-.25f)
    else if (f == FILTER_FILM) fade(.25f) * temperature(.12f) * saturation(-.12f) * contrast(.2f)
    else if (f == FILTER_PASTEL) brightness(.06f) * fade(.4f) * saturation(-.3f)
    else if (f == FILTER_DRAMA) exposure(-.12f) * saturation(-.2f) * contrast(.4f)
    else if (f == FILTER_MOODY) contrast(.15f) * exposure(-.18f) * saturation(-.3f) * temperature(-.3f)
    else if (f == FILTER_GOLDEN) brightness(.05f) * saturation(.12f) * tint(-.15f) * temperature(.5f)
    else if (f == FILTER_NOIR) exposure(-.12f) * contrast(.5f) * saturation(-1f)
    else M.ID

/** The colour part of [this] look (the filter first, then the adjustments), or null when it changes no colour. */
fun Look.colorFilter(): ColorFilter? {
    if (copy(vignette = 0f, keyColor = 0L, keyRange = KEY_RANGE, keySoft = KEY_SOFT).plain) return null
    var m = filterMatrix(filter).toward(strength)
    if (exposure != 0f) m = exposure(exposure) * m
    if (brightness != 0f) m = brightness(brightness) * m
    if (contrast != 0f) m = contrast(contrast) * m
    if (saturation != 0f) m = saturation(saturation) * m
    if (temperature != 0f) m = temperature(temperature) * m
    if (tint != 0f) m = tint(tint) * m
    if (hue != 0f) m = hue(hue) * m
    if (fade != 0f) m = fade(fade) * m
    if (wash >= 0f) Color.hsv(wash % 360f, .65f, 1f).let { c ->
        m = M(floatArrayOf(c.red, 0f, 0f, 0f, 0f, 0f, c.green, 0f, 0f, 0f, 0f, 0f, c.blue, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f)) * m
    }
    return m.colorFilter()
}

/** Darkening towards the edges of [rect], [amount] 0..1, as a brush. */
private fun vignetteBrush(rect: Rect, amount: Float) = Brush.radialGradient(
    0f to Color.Transparent, .5f to Color.Transparent, 1f to Color.Black.copy(alpha = .85f * amount),
    center = rect.center, radius = hypot(rect.width / 2, rect.height / 2).coerceAtLeast(1f),
)

/** Picture [img] drawn into [dst] (at [alpha]) with look [look]: its colours changed and its edges darkened where it has any. */
fun DrawScope.drawLooked(source: ImageBitmap, dstOffset: IntOffset, dstSize: IntSize, alpha: Float, look: Look) {
    val img = if (look.keyColor != 0L) chromaKeyed(source, look) else source
    val cf = look.colorFilter()
    if (look.vignette <= 0f) {
        drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), dstOffset, dstSize, alpha = alpha, colorFilter = cf)
        return
    }
    val rect = Rect(Offset(dstOffset.x.toFloat(), dstOffset.y.toFloat()), Size(dstSize.width.toFloat(), dstSize.height.toFloat()))
    // in a layer of its own, so the darkening lands only on the picture and the whole fades together
    drawContext.canvas.saveLayer(rect, Paint().apply { this.alpha = alpha })
    drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), dstOffset, dstSize, colorFilter = cf)
    drawRect(vignetteBrush(rect, look.vignette), rect.topLeft, rect.size, blendMode = BlendMode.SrcAtop)
    drawContext.canvas.restore()
}
