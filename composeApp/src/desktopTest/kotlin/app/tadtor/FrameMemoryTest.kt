package app.tadtor

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import kotlin.test.Test
import kotlin.test.assertEquals

class FrameMemoryTest {
    /** FrameReader reuses one byte buffer, so a bitmap must keep its own copy of the pixels. */
    @Test
    fun bitmapCopiesPixels() {
        val bytes = ByteArray(2 * 2 * 4) { 10 }
        val bmp = Bitmap()
        bmp.allocPixels(ImageInfo(2, 2, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL))
        bmp.installPixels(bytes)
        bytes.fill(99)
        assertEquals(10, bmp.readPixels()!![0].toInt())
        bmp.close()
    }
}
