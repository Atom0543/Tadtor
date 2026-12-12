package app.tadtor.image

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.serialization.Serializable
import kotlin.math.PI
import app.tadtor.TextSpec
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// What a layer is.
const val KIND_PICTURE = 0
const val KIND_SHAPE = 1
const val KIND_TEXT = 2
const val KIND_INK = 3
const val KIND_LINE = 4

// Which shape a shape layer draws.
const val SHAPE_RECT = 0
const val SHAPE_CIRCLE = 1
const val SHAPE_TRIANGLE = 2
const val SHAPE_STAR = 3
const val SHAPE_HEXAGON = 4
const val SHAPE_LINE = 5
const val SHAPE_ARROW = 6
const val SHAPE_HEART = 7
const val SHAPE_BUBBLE = 8
const val SHAPE_BANNER = 9
const val SHAPE_RING = 10

/**
 * One picture or shape on the canvas. Position is the layer's centre in canvas pixels; [w]/[h] its drawn size.
 * Crop keeps the part of the source between the fractions [cropL]..[cropR] and [cropT]..[cropB].
 * A shape ([kind] [KIND_SHAPE]) has no [src]: it draws [shape] filled with [fill] (ARGB, 0 = none) and outlined
 * [strokeWidth] px wide in [stroke]; [corner] rounds a rectangle's corners, as a share of its shorter side (0..0.5).
 * A text ([KIND_TEXT]) draws [text] stretched to its box, over a copy of itself in [shadow] moved by [shadowX], [shadowY].
 * A pen line ([KIND_INK]) runs through [ink], x,y pairs as shares of its box, [strokeWidth] px wide in [stroke].
 * Layers sharing a non-empty [gid] are one group: picked, moved and sized together.
 */
@Serializable
data class Layer(
    val id: String,
    val name: String,
    val src: String,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val rotation: Float = 0f,
    val opacity: Float = 1f,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val visible: Boolean = true,
    val lockRatio: Boolean = true,
    val cropL: Float = 0f,
    val cropT: Float = 0f,
    val cropR: Float = 1f,
    val cropB: Float = 1f,
    val kind: Int = KIND_PICTURE,
    val shape: Int = SHAPE_RECT,
    val fill: Long = 0xFF7DB7FF,
    val stroke: Long = 0L,
    val strokeWidth: Float = 0f,
    val corner: Float = 0f,
    val gid: String = "",
    val text: TextSpec? = null,
    val shadow: Long = 0L,
    val shadowX: Float = 0f,
    val shadowY: Float = 0f,
    val ink: List<Float> = emptyList(),
    // the id of the [Sheet] this lies in
    val sheet: String = "",
)

/** A layer of the doc, like Photoshop's: it holds any number of things and hides or locks them all at once. */
@Serializable
data class Sheet(val id: String, val name: String, val visible: Boolean = true, val locked: Boolean = false)

/** An image project. [background] is ARGB; 0 means transparent. Layers are drawn first to last (last on top). */
@Serializable
data class ImageDoc(
    val width: Int,
    val height: Int,
    val background: Long = 0xFFFFFFFF,
    val layers: List<Layer> = emptyList(),
    // bottom first; every layer lies in one of them
    val sheets: List<Sheet> = emptyList(),
) {
    /** The [Sheet] [l] lies in. */
    fun sheetOf(l: Layer): Sheet? = sheets.firstOrNull { it.id == l.sheet }

    /** [l] is drawn: it and its sheet are both shown. */
    fun shown(l: Layer) = l.visible && sheetOf(l)?.visible != false

    /** [l] can be clicked and moved: shown and its sheet not locked. */
    fun editable(l: Layer) = shown(l) && sheetOf(l)?.locked != true

    /**
     * This doc with at least one sheet (one called [first] holds everything of a doc made before sheets), each thing
     * in a sheet that exists (else the top one), and the things in sheet order, bottom sheet first.
     */
    fun tidy(first: String = "เลเยอร์ 1"): ImageDoc {
        val ss = sheets.ifEmpty { listOf(Sheet("s1", first)) }
        val ids = ss.map { it.id }.toSet()
        val fixed = layers.map { if (it.sheet in ids) it else it.copy(sheet = ss.last().id) }
        val sorted = ss.flatMap { s -> fixed.filter { it.sheet == s.id } }
        if (ss == sheets && sorted == layers) return this
        return copy(sheets = ss, layers = sorted)
    }

    fun update(id: String, change: (Layer) -> Layer) = copy(layers = layers.map { if (it.id == id) change(it) else it })

    /** Every layer in [ids] changed by [change]. */
    fun updateAll(ids: Set<String>, change: (Layer) -> Layer) = copy(layers = layers.map { if (it.id in ids) change(it) else it })

    /** [l] and the rest of its group: what a click on it picks. */
    fun unitOf(l: Layer): Set<String> = if (l.gid.isEmpty()) setOf(l.id) else layers.filter { it.gid == l.gid }.map { it.id }.toSet()

    /** [ids] made one group called [gid], their layers moved next to each other where the topmost one was. */
    fun group(ids: Set<String>, gid: String): ImageDoc {
        val topSheet = layers.lastOrNull { it.id in ids }?.sheet ?: ""
        // a group lies in one sheet: the one its topmost member was in
        val members = layers.filter { it.id in ids }.map { it.copy(gid = gid, sheet = topSheet) }
        if (members.size < 2) return this
        val top = layers.indexOfLast { it.id in ids }
        val before = layers.take(top + 1).filter { it.id !in ids }
        return copy(layers = before + members + layers.drop(top + 1))
    }

    /** The groups any of [ids] are in, taken apart. */
    fun ungroup(ids: Set<String>): ImageDoc {
        val gids = layers.filter { it.id in ids && it.gid.isNotEmpty() }.map { it.gid }.toSet()
        return copy(layers = layers.map { if (it.gid in gids) it.copy(gid = "") else it })
    }
}

/** Draws [block] turned and flipped the way [l] is, about its centre. */
private inline fun DrawScope.placed(l: Layer, crossinline block: DrawScope.() -> Unit) {
    val pivot = Offset(l.x, l.y)
    withTransform({
        rotate(l.rotation, pivot)
        scale(if (l.flipH) -1f else 1f, if (l.flipV) -1f else 1f, pivot)
    }) { block() }
}

fun DrawScope.drawLayer(l: Layer, img: ImageBitmap) {
    if (!l.visible) return
    val sx = (l.cropL * img.width).roundToInt()
    val sy = (l.cropT * img.height).roundToInt()
    val sw = ((l.cropR - l.cropL) * img.width).roundToInt().coerceAtLeast(1)
    val sh = ((l.cropB - l.cropT) * img.height).roundToInt().coerceAtLeast(1)
    placed(l) {
        drawImage(
            img,
            srcOffset = IntOffset(sx, sy),
            srcSize = IntSize(sw, sh),
            dstOffset = IntOffset((l.x - l.w / 2f).roundToInt(), (l.y - l.h / 2f).roundToInt()),
            dstSize = IntSize(l.w.roundToInt().coerceAtLeast(1), l.h.roundToInt().coerceAtLeast(1)),
            alpha = l.opacity,
        )
    }
}

fun DrawScope.drawShapeLayer(l: Layer) {
    if (!l.visible) return
    placed(l) {
        withTransform({ translate(l.x - l.w / 2f, l.y - l.h / 2f) }) { drawShape(l.shape, Size(l.w, l.h), l.corner, l.fill, l.stroke, l.strokeWidth, l.opacity) }
    }
}

/** A text layer: [img] is its words drawn, stretched to the layer's box; the shadow goes first. */
fun DrawScope.drawTextLayer(l: Layer, img: ImageBitmap) {
    if (!l.visible) return
    val size = IntSize(l.w.roundToInt().coerceAtLeast(1), l.h.roundToInt().coerceAtLeast(1))
    val at = IntOffset((l.x - l.w / 2f).roundToInt(), (l.y - l.h / 2f).roundToInt())
    placed(l) {
        if ((l.shadow ushr 24) != 0L) {
            drawImage(
                img, dstOffset = at + IntOffset(l.shadowX.roundToInt(), l.shadowY.roundToInt()), dstSize = size, alpha = l.opacity,
                colorFilter = ColorFilter.tint(Color(l.shadow.toInt()), BlendMode.SrcIn),
            )
        }
        drawImage(img, dstOffset = at, dstSize = size, alpha = l.opacity)
    }
}

/** A pen line: smooth through its points, round at the ends and bends. */
fun DrawScope.drawInkLayer(l: Layer) {
    if (!l.visible || l.ink.size < 2) return
    val left = l.x - l.w / 2f
    val top = l.y - l.h / 2f
    val pts = (0 until l.ink.size / 2).map { i -> Offset(left + l.ink[2 * i] * l.w, top + l.ink[2 * i + 1] * l.h) }
    val color = Color(l.stroke.toInt())
    placed(l) {
        if (pts.size == 1) { drawCircle(color, l.strokeWidth / 2f, pts[0], l.opacity); return@placed }
        val path = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            // through the middle of each step, bending at the points: no corners
            for (i in 1 until pts.size - 1) {
                val m = (pts[i] + pts[i + 1]) / 2f
                quadraticTo(pts[i].x, pts[i].y, m.x, m.y)
            }
            lineTo(pts.last().x, pts.last().y)
        }
        drawPath(path, color, l.opacity, Stroke(l.strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** The two ends of line [l] ([KIND_LINE]): its centre, half its length [Layer.w] either way along [Layer.rotation]. */
fun lineEnds(l: Layer): Pair<Offset, Offset> {
    val r = l.rotation * PI.toFloat() / 180f
    val half = Offset(cos(r), sin(r)) * (l.w / 2f)
    return Offset(l.x, l.y) - half to Offset(l.x, l.y) + half
}

/** Line [l] running from [a] to [b]; its box is as tall as the line is thick. */
fun lineBetween(l: Layer, a: Offset, b: Offset): Layer {
    val v = b - a
    val c = (a + b) / 2f
    return l.copy(x = c.x, y = c.y, w = v.getDistance(), h = l.strokeWidth, rotation = atan2(v.y, v.x) * 180f / PI.toFloat())
}

/** A straight line from [a] to [b], [width] px thick in [color], with round ends. */
fun lineLayer(id: String, name: String, a: Offset, b: Offset, color: Long, width: Float): Layer =
    lineBetween(Layer(id, name, "", 0f, 0f, 1f, width, kind = KIND_LINE, stroke = color, strokeWidth = width, lockRatio = false), a, b)

fun DrawScope.drawLineLayer(l: Layer) {
    if (!l.visible) return
    val (a, b) = lineEnds(l)
    drawLine(Color(l.stroke.toInt()), a, b, l.strokeWidth, StrokeCap.Round, alpha = l.opacity)
}

/** A pen layer for points [pts] (canvas pixels) drawn [width] px wide in [color]: its box is round the points. */
fun inkLayer(id: String, name: String, pts: List<Offset>, color: Long, width: Float): Layer {
    val l = pts.minOf { it.x }
    val t = pts.minOf { it.y }
    val w = max(1f, pts.maxOf { it.x } - l)
    val h = max(1f, pts.maxOf { it.y } - t)
    val ink = pts.flatMap { listOf((it.x - l) / w, (it.y - t) / h) }
    return Layer(id, name, "", l + w / 2f, t + h / 2f, w, h, kind = KIND_INK, stroke = color, strokeWidth = width, lockRatio = false, ink = ink)
}

/** [shape] filling a box of [size] at the origin: [fill] inside and a [width]-wide [stroke] line on its edge (clear colours draw nothing). */
fun DrawScope.drawShape(shape: Int, size: Size, corner: Float, fill: Long, stroke: Long, width: Float, alpha: Float = 1f) {
    val path = shapePath(shape, size.width, size.height, corner)
    if ((fill ushr 24) != 0L) drawPath(path, Color(fill.toInt()), alpha)
    if ((stroke ushr 24) != 0L && width > 0f) drawPath(path, Color(stroke.toInt()), alpha, Stroke(width))
}

/** The outline of [shape] in a [w]x[h] box whose top-left is the origin. */
fun shapePath(shape: Int, w: Float, h: Float, corner: Float): Path {
    fun poly(vararg pts: Float) = Path().apply {
        moveTo(pts[0] * w, pts[1] * h)
        var i = 2
        while (i < pts.size) { lineTo(pts[i] * w, pts[i + 1] * h); i += 2 }
        close()
    }
    /** [n] points round the box's middle starting at angle [start]; with [inner] below 1 every other one is pulled in that far. */
    fun around(n: Int, inner: Float, start: Float) = Path().apply {
        for (i in 0 until n) {
            val a = start + i * 2 * PI.toFloat() / n
            val r = if (i % 2 == 1) inner else 1f
            val px = w / 2f + cos(a) * w / 2f * r
            val py = h / 2f + sin(a) * h / 2f * r
            if (i == 0) moveTo(px, py) else lineTo(px, py)
        }
        close()
    }
    fun oval(l: Float, t: Float, r: Float, b: Float) = Path().apply { addOval(Rect(l, t, r, b)) }
    fun box(bottom: Float, radius: Float) = Path().apply { addRoundRect(RoundRect(0f, 0f, w, bottom, CornerRadius(radius))) }
    return if (shape == SHAPE_CIRCLE) oval(0f, 0f, w, h)
    else if (shape == SHAPE_TRIANGLE) poly(.5f, 0f, 1f, 1f, 0f, 1f)
    else if (shape == SHAPE_STAR) around(10, .42f, -PI.toFloat() / 2f)
    else if (shape == SHAPE_HEXAGON) around(6, 1f, 0f)
    else if (shape == SHAPE_LINE) box(h, h / 2f)
    else if (shape == SHAPE_ARROW) poly(0f, .32f, .62f, .32f, .62f, 0f, 1f, .5f, .62f, 1f, .62f, .68f, 0f, .68f)
    else if (shape == SHAPE_BANNER) poly(0f, 0f, 1f, 0f, .88f, .5f, 1f, 1f, 0f, 1f, .12f, .5f)
    else if (shape == SHAPE_HEART) Path().apply {
        moveTo(.5f * w, .28f * h)
        cubicTo(.5f * w, .1f * h, .28f * w, 0f, .14f * w, .07f * h)
        cubicTo(0f, .14f * h, 0f, .38f * h, .1f * w, .5f * h)
        lineTo(.5f * w, h)
        lineTo(.9f * w, .5f * h)
        cubicTo(w, .38f * h, w, .14f * h, .86f * w, .07f * h)
        cubicTo(.72f * w, 0f, .5f * w, .1f * h, .5f * w, .28f * h)
        close()
    }
    else if (shape == SHAPE_BUBBLE) Path.combine(PathOperation.Union, box(h * .78f, min(w, h * .78f) * .22f), poly(.2f, .7f, .16f, 1f, .44f, .7f))
    else if (shape == SHAPE_RING) {
        val t = min(w, h) * .2f
        Path.combine(PathOperation.Difference, oval(0f, 0f, w, h), oval(t, t, w - t, h - t))
    }
    else box(h, corner.coerceIn(0f, .5f) * min(w, h))
}

/** Draws the whole doc in canvas pixel space (the caller scales); [text] draws a text layer's words. */
fun DrawScope.drawDoc(doc: ImageDoc, images: Map<String, ImageBitmap>, text: (TextSpec) -> ImageBitmap? = { null }) {
    if (doc.background != 0L) drawRect(Color(doc.background.toInt()), size = Size(doc.width.toFloat(), doc.height.toFloat()))
    for (l in doc.layers) {
        if (!doc.shown(l)) continue
        if (l.kind == KIND_SHAPE) drawShapeLayer(l)
        else if (l.kind == KIND_INK) drawInkLayer(l)
        else if (l.kind == KIND_LINE) drawLineLayer(l)
        else if (l.kind == KIND_TEXT) l.text?.let(text)?.let { drawTextLayer(l, it) }
        else images[l.src]?.let { drawLayer(l, it) }
    }
}

/** Renders the doc into a new bitmap, [scale] times its size (used for export and thumbnails). */
fun renderDoc(doc: ImageDoc, images: Map<String, ImageBitmap>, scale: Float, text: (TextSpec) -> ImageBitmap? = { null }): ImageBitmap {
    val w = (doc.width * scale).roundToInt().coerceAtLeast(1)
    val h = (doc.height * scale).roundToInt().coerceAtLeast(1)
    val bmp = ImageBitmap(w, h)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bmp), Size(w.toFloat(), h.toFloat())) {
        withTransform({ scale(scale, scale, Offset.Zero) }) { drawDoc(doc, images, text) }
    }
    return bmp
}
