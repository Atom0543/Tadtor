package app.tadtor

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.EncodedImageFormat
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test

/** Writes icon/tadtor.ico (PNG entries) from the same drawing the app uses, for the installer and shortcut. */
class IconFile {
    @Test
    fun writeIco() {
        val sizes = listOf(16, 24, 32, 48, 64, 128, 256)
        val pngs: List<ByteArray> = sizes.map { side: Int ->
            val scene = ImageComposeScene(side, side, Density(1f), content = { TadtorMark(Modifier.fillMaxSize()) })
            val png = scene.render().encodeToData(EncodedImageFormat.PNG)!!.bytes
            scene.close()
            png
        }
        val head = ByteBuffer.allocate(6 + 16 * sizes.size).order(ByteOrder.LITTLE_ENDIAN)
        head.putShort(0).putShort(1).putShort(sizes.size.toShort())
        var offset = head.capacity()
        sizes.forEachIndexed { i, side ->
            head.put((side and 0xFF).toByte()).put((side and 0xFF).toByte()).put(0).put(0)
            head.putShort(1).putShort(32).putInt(pngs[i].size).putInt(offset)
            offset += pngs[i].size
        }
        val out = ByteArrayOutputStream()
        out.write(head.array())
        pngs.forEach { out.write(it) }
        File("icon").mkdirs()
        File("icon/tadtor.ico").writeBytes(out.toByteArray())
        File("build/screens").mkdirs()
        File("build/screens/icon-256.png").writeBytes(pngs.last())
    }
}
