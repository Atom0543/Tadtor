package app.tadtor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import app.tadtor.video.CLIP_VIDEO
import app.tadtor.video.ChromaSection
import app.tadtor.video.KEY_GREEN
import app.tadtor.video.Look
import app.tadtor.video.VClip
import app.tadtor.video.VideoDoc
import app.tadtor.video.exportVideo
import app.tadtor.video.ffmpegCanDo
import app.tadtor.video.keyPixels
import app.tadtor.video.renderStill
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.awt.image.BufferedImage
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Chroma key: a green screen goes, the person in front stays, and an export keys the same as the preview. */
class ChromaTest {
    private val out = File("build/screens").apply { mkdirs() }

    @Test
    fun greenGoesOtherColoursStay() {
        val look = Look(keyColor = KEY_GREEN)
        // green screen, its shadow, a red shirt, skin, grey, white, black
        val px = intArrayOf(0xFF00B140.toInt(), 0xFF006020.toInt(), 0xFFD02020.toInt(), 0xFFE0B090.toInt(), 0xFF808080.toInt(), -1, 0xFF000000.toInt())
        keyPixels(px, look)
        assertEquals(0, px[0] ushr 24, "green screen stays")
        assertEquals(0, px[1] ushr 24, "its shadow stays")
        for (i in 2 until px.size) assertEquals(255, px[i] ushr 24, "colour $i went")
        // a greenish edge keeps less green than it had
        val edge = intArrayOf(0xFF60A060.toInt())
        keyPixels(edge, look)
        assertTrue((edge[0] shr 8 and 0xFF) <= 0x60, "the green spill stays on the edge")
    }

    private fun at(img: BufferedImage, x: Int, y: Int) = img.getRGB(x, y).let { Triple(it shr 16 and 0xFF, it shr 8 and 0xFF, it and 0xFF) }

    /** Two seconds of green screen with a red box in front. */
    private suspend fun greenScreen(): File {
        ffmpegExe = assertNotNull(findFfmpeg(""))
        val src = File(out, "chroma-src.mp4")
        if (!src.exists()) assertNull(runFfmpeg(listOf(
            "-f", "lavfi", "-i", "color=c=0x00B140:size=640x360:rate=30", "-t", "2",
            "-vf", "drawbox=x=220:y=100:w=200:h=160:color=0xD02020:t=fill", "-pix_fmt", "yuv420p", src.path,
        )))
        return src
    }

    @Test
    fun keyedClipExportsAsPreviewed() = runBlocking {
        val src = greenScreen()
        val meta = Store.createProject(TYPE_VIDEO, "ฉากเขียว")
        val a = Store.importAsset(meta.id, src.path)
        val clip = VClip("a", a, "a", CLIP_VIDEO, 0.0, 2.0, 2.0, look = Look(keyColor = KEY_GREEN))
        val doc = VideoDoc(fps = 30, clips = listOf(clip), background = 0xFF2050FF)
        assertFalse(doc.ffmpegCanDo())
        val file = File(out, "chroma.mp4").absolutePath
        assertNull(exportVideo(doc, meta.id, file, 360, 30, emptyMap()) {})
        val got = assertNotNull(videoFrame(file, 1.0, 640, 360)).toAwtImage()
        val want = renderStill(doc, meta.id, 1.0, 360, emptyMap()).toAwtImage()
        javax.imageio.ImageIO.write(got, "png", File(out, "chroma-export.png"))
        javax.imageio.ImageIO.write(want, "png", File(out, "chroma-preview.png"))
        for (img in listOf(got, want)) {
            val (r, g, b) = at(img, 40, 40)
            assertTrue(b > 200 && g < 120 && r < 80, "the backdrop shows the background: $r $g $b")
            val (r2, g2, b2) = at(img, 320, 180)
            assertTrue(r2 > 170 && g2 < 70 && b2 < 70, "the red box stays: $r2 $g2 $b2")
        }
        Store.deleteProject(meta.id)
    }

    @Test
    fun panel() = runBlocking {
        Fonts.install()
        val src = greenScreen()
        val sample = assertNotNull(videoFrame(src.path, .5, 320, 180))
        ImageComposeScene(360, 520, Density(1f)) {
            TadtorTheme(LANG_TH) { Column(Modifier.width(360.dp).background(Palette.panel)) { ChromaSection(Look(keyColor = KEY_GREEN), sample, {}, {}) } }
        }.use { scene ->
            repeat(5) { scene.render(it * 50_000_000L) }
            File(out, "chroma-panel.png").writeBytes(scene.render(300_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
    }
}
