package app.tadtor.image

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * One picture on the canvas. Position is the layer's centre in canvas pixels; [w]/[h] its drawn size.
 * Crop keeps the part of the source between the fractions [cropL]..[cropR] and [cropT]..[cropB].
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
)

/** An image project. [background] is ARGB; 0 means transparent. Layers are drawn first to last (last on top). */
@Serializable
data class ImageDoc(
    val width: Int,
    val height: Int,
    val background: Long = 0xFFFFFFFF,
    val layers: List<Layer> = emptyList(),
) {
    fun update(id: String, change: (Layer) -> Layer) = copy(layers = layers.map { if (it.id == id) change(it) else it })
}

fun DrawScope.drawLayer(l: Layer, img: ImageBitmap) {
    if (!l.visible) return
    val sx = (l.cropL * img.width).roundToInt()
    val sy = (l.cropT * img.height).roundToInt()
    val sw = ((l.cropR - l.cropL) * img.width).roundToInt().coerceAtLeast(1)
    val sh = ((l.cropB - l.cropT) * img.height).roundToInt().coerceAtLeast(1)
    val pivot = Offset(l.x, l.y)
    withTransform({
        rotate(l.rotation, pivot)
        scale(if (l.flipH) -1f else 1f, if (l.flipV) -1f else 1f, pivot)
    }) {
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

/** Draws the whole doc in canvas pixel space (the caller scales). */
fun DrawScope.drawDoc(doc: ImageDoc, images: Map<String, ImageBitmap>) {
    if (doc.background != 0L) drawRect(Color(doc.background.toInt()), size = Size(doc.width.toFloat(), doc.height.toFloat()))
    for (l in doc.layers) images[l.src]?.let { drawLayer(l, it) }
}

/** Renders the doc into a new bitmap, [scale] times its size (used for export and thumbnails). */
fun renderDoc(doc: ImageDoc, images: Map<String, ImageBitmap>, scale: Float): ImageBitmap {
    val w = (doc.width * scale).roundToInt().coerceAtLeast(1)
    val h = (doc.height * scale).roundToInt().coerceAtLeast(1)
    val bmp = ImageBitmap(w, h)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bmp), Size(w.toFloat(), h.toFloat())) {
        withTransform({ scale(scale, scale, Offset.Zero) }) { drawDoc(doc, images) }
    }
    return bmp
}
