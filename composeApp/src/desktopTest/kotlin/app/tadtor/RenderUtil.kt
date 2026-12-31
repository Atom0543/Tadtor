package app.tadtor

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.Color
import org.jetbrains.skia.Color4f
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Gradient
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Shader
import org.jetbrains.skia.Surface
import java.io.File

/** Renders [content] off-screen at desktop size into build/screens/[name].png for a visual check. */
fun renderScreen(name: String, content: @Composable () -> Unit) {
    val out = File("build/screens").apply { mkdirs() }
    ImageComposeScene(1280, 820, Density(1f)) { TadtorTheme(LANG_TH, content) }.use { scene ->
        // a few frames so fonts and async loads land before the kept frame
        var t = 0L
        repeat(30) { scene.render(t); t += 50_000_000L; Thread.sleep(30) }
        File(out, "$name.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }
}

/** A gradient picture standing in for user media. */
fun samplePicture(w: Int, h: Int, from: Int = Color.makeRGB(40, 60, 140), to: Int = Color.makeRGB(230, 110, 150), format: EncodedImageFormat = EncodedImageFormat.JPEG): ByteArray {
    val s = Surface.makeRasterN32Premul(w, h)
    val p = Paint().apply { shader = Shader.makeLinearGradient(0f, 0f, w.toFloat(), h.toFloat(), Gradient(Gradient.Colors(arrayOf(Color4f(from), Color4f(to)), null, FilterTileMode.CLAMP, null))) }
    s.canvas.drawRect(Rect.makeWH(w.toFloat(), h.toFloat()), p)
    return s.makeImageSnapshot().encodeToData(format, 90)!!.bytes
}
