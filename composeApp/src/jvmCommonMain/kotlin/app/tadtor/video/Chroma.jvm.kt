package app.tadtor.video

import androidx.compose.ui.graphics.ImageBitmap
import app.tadtor.bgraBitmap
import java.nio.ByteBuffer
import java.nio.ByteOrder

private data class Keying(val img: ImageBitmap, val color: Long, val range: Float, val soft: Float)

// the last few keyed pictures: a still or a paused frame is keyed once, not on every redraw. The preview and an
// export draw at the same time from different threads, hence the lock.
private val keyed = LinkedHashMap<Keying, ImageBitmap>()

internal actual fun chromaKeyed(img: ImageBitmap, look: Look): ImageBitmap {
    val k = Keying(img, look.keyColor, look.keyRange, look.keySoft)
    synchronized(keyed) { keyed[k] }?.let { return it }
    val px = IntArray(img.width * img.height)
    img.readPixels(px)
    keyPixels(px, look)
    // ARGB ints written little-endian are BGRA bytes
    val bytes = ByteArray(px.size * 4)
    ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().put(px)
    val out = bgraBitmap(bytes, img.width, img.height)
    synchronized(keyed) {
        keyed[k] = out
        if (keyed.size > 6) keyed.remove(keyed.keys.first())
    }
    return out
}
