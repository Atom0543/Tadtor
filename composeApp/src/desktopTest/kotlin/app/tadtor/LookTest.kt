package app.tadtor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import app.tadtor.video.CLIP_IMAGE
import app.tadtor.video.FILTER_BW
import app.tadtor.video.FILTER_VINTAGE
import app.tadtor.video.Key
import app.tadtor.video.Look
import app.tadtor.video.AdjustSection
import app.tadtor.video.FilterSection
import app.tadtor.video.OV_PICTURE
import app.tadtor.video.Overlay
import app.tadtor.video.VClip
import app.tadtor.video.VideoDoc
import app.tadtor.video.colorFilter
import app.tadtor.video.drawLooked
import app.tadtor.video.exportVideo
import app.tadtor.video.ffmpegCanDo
import app.tadtor.video.renderStill
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.awt.image.BufferedImage
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import androidx.compose.foundation.background
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Light and colour: the numbers do what the sliders say, and an export looks like the preview. */
class LookTest {
    private val out = File("build/screens").apply { mkdirs() }

    /** One [color] pixel drawn with [look], read back as 0..255 red, green and blue. */
    private fun through(color: Color, look: Look): Triple<Int, Int, Int> {
        val src = ImageBitmap(1, 1)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(src), Size(1f, 1f)) { drawRect(color) }
        val dst = ImageBitmap(1, 1)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(dst), Size(1f, 1f)) { drawLooked(src, IntOffset.Zero, IntSize(1, 1), 1f, look) }
        val p = dst.toAwtImage().getRGB(0, 0)
        return Triple(p shr 16 and 0xFF, p shr 8 and 0xFF, p and 0xFF)
    }

    private fun near(want: Int, got: Int, what: String) = assertTrue(abs(want - got) <= 3, "$what: wanted $want, got $got")

    @Test
    fun slidersDoWhatTheySay() {
        assertNull(Look().colorFilter())
        assertNull(Look(vignette = .5f).colorFilter())
        val grey = Color(128, 128, 128)
        // brightness adds a quarter of full white at the top of its slider
        near(128 + 64, through(grey, Look(brightness = 1f)).first, "brightness")
        near(128 - 64, through(grey, Look(brightness = -1f)).first, "darkness")
        // exposure doubles the light at the top
        near(255, through(grey, Look(exposure = 1f)).first, "exposure")
        near(64, through(grey, Look(exposure = -1f)).first, "less exposure")
        // contrast pushes away from the middle; mid grey stays
        near(128, through(grey, Look(contrast = .8f)).first, "contrast on grey")
        near(255, through(Color(200, 200, 200), Look(contrast = 1f)).first, "contrast")
        // no saturation leaves the brightness of the colour, as grey
        val (r, g, b) = through(Color(255, 0, 0), Look(saturation = -1f))
        near(54, r, "grey red")
        assertTrue(r == g && g == b, "not grey: $r $g $b")
        // warmer: more red, less blue
        val (wr, _, wb) = through(grey, Look(temperature = 1f))
        assertTrue(wr > 140 && wb < 116, "not warmer: $wr $wb")
        // a filter at no strength does nothing
        near(128, through(grey, Look(filter = FILTER_VINTAGE, strength = 0f)).third, "filter at 0")
    }

    private fun meanDiff(a: BufferedImage, b: BufferedImage): Double {
        var diff = 0L
        var count = 0
        for (y in 0 until a.height step 6) for (x in 0 until a.width step 6) {
            count++
            val p = a.getRGB(x, y)
            val q = b.getRGB(x, y)
            diff += abs((p shr 16 and 0xFF) - (q shr 16 and 0xFF)) + abs((p shr 8 and 0xFF) - (q shr 8 and 0xFF)) + abs((p and 0xFF) - (q and 0xFF))
        }
        return diff / (count * 3.0)
    }

    @Test
    fun exportLooksLikeThePreview() = runBlocking {
        Fonts.install()
        ffmpegExe = assertNotNull(findFfmpeg(""))
        val pa = File(out, "tr-a.png")
        val pb = File(out, "tr-b.png")
        if (!pa.exists()) assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", "testsrc2=size=640x360", "-frames:v", "1", pa.path)))
        if (!pb.exists()) assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", "smptebars=size=640x360", "-frames:v", "1", pb.path)))
        val meta = Store.createProject(TYPE_VIDEO, "ปรับสี")
        val a = Store.importAsset(meta.id, pa.path)
        val b = Store.importAsset(meta.id, pb.path)
        val pics = mapOf(a to assertNotNull(readBytes(Store.assetPath(meta.id, a)).toImageBitmap()), b to assertNotNull(readBytes(Store.assetPath(meta.id, b)).toImageBitmap()))
        // a picture on top in black and white, warmed: drawn in the top layer, so ffmpeg still joins the clips
        val over = Overlay("o", b, "b", 0.0, 2.0, listOf(Key(0.0, 1400f, 300f, 640f, 360f)), kind = OV_PICTURE, look = Look(filter = FILTER_BW, temperature = .5f))
        val clip = VClip("a", a, "a", CLIP_IMAGE, 0.0, 2.0, 3600.0)
        val layered = VideoDoc(fps = 30, clips = listOf(clip), overlays = listOf(over))
        assertTrue(layered.ffmpegCanDo())
        // the clip itself changed too: every frame is drawn here instead
        val drawn = layered.copy(clips = listOf(clip.copy(look = Look(filter = FILTER_VINTAGE, brightness = .2f, saturation = .3f, vignette = .7f))))
        assertFalse(drawn.ffmpegCanDo())
        for ((name, doc) in listOf("look-layered" to layered, "look-drawn" to drawn)) {
            val file = File(out, "$name.mp4").absolutePath
            assertNull(exportVideo(doc, meta.id, file, 360, 30, pics) {}, name)
            val got = assertNotNull(videoFrame(file, 1.0, 640, 360)).toAwtImage()
            val want = renderStill(doc, meta.id, 1.0, 360, pics).toAwtImage()
            javax.imageio.ImageIO.write(want, "png", File(out, "$name-preview.png"))
            javax.imageio.ImageIO.write(got, "png", File(out, "$name-export.png"))
            val mean = meanDiff(got, want)
            println("$name: $mean")
            assertTrue(mean < 6, "$name differs from the preview by $mean")
        }
        Store.deleteProject(meta.id)
    }

    @Test
    fun panel() = runBlocking {
        Fonts.install()
        val sample = assertNotNull(readBytes(File(out, "tr-a.png").takeIf { it.exists() }?.path ?: return@runBlocking).toImageBitmap())
        ImageComposeScene(360, 1100, Density(1f)) {
            TadtorTheme(LANG_TH) {
                Column(Modifier.width(360.dp).background(Palette.panel).verticalScroll(rememberScrollState())) {
                    val look = Look(filter = FILTER_VINTAGE, strength = .7f, contrast = .3f, vignette = .4f)
                    FilterSection(look, sample, {}, {})
                    AdjustSection(look, {}, {})
                }
            }
        }.use { scene ->
            var t = 0L
            repeat(10) { scene.render(t); t += 50_000_000L }
            File(out, "look-panel.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
    }
}
