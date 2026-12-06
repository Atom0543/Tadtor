package app.tadtor

import androidx.compose.ui.graphics.toAwtImage
import app.tadtor.video.ASPECT_16_9
import app.tadtor.video.ASPECT_9_16
import app.tadtor.video.ASPECT_CUSTOM
import app.tadtor.video.ASPECT_SOURCE
import app.tadtor.video.CLIP_VIDEO
import app.tadtor.video.Key
import app.tadtor.video.Overlay
import app.tadtor.video.Sub
import app.tadtor.video.VClip
import app.tadtor.video.VideoDoc
import app.tadtor.video.exportVideo
import app.tadtor.video.parseShape
import app.tadtor.video.ffmpegCanDo
import app.tadtor.video.ANIM_FADE
import app.tadtor.video.CLIP_COLOR
import app.tadtor.video.CLIP_IMAGE
import app.tadtor.video.OV_TEXT
import app.tadtor.video.OV_VIDEO
import app.tadtor.video.renderStill
import app.tadtor.video.ratioSize
import app.tadtor.video.shapeFor
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExportTest {
    private val ff get() = assertNotNull(ffmpegExe)

    /** Frames and seconds of [path]'s video, and seconds of its sound. */
    private fun measure(path: String): Triple<Int, Double, Double> {
        fun probe(vararg a: String): String {
            val p = ProcessBuilder(listOf(ff, "-hide_banner") + a).redirectErrorStream(true).start()
            return p.inputStream.bufferedReader().readText().also { p.waitFor() }
        }
        val frames = Regex("frame=\\s*(\\d+)").findAll(probe("-i", path, "-map", "0:v:0", "-c", "copy", "-f", "null", "-")).last().groupValues[1].toInt()
        fun dur(stream: String) = Regex("time=(\\d+):(\\d+):([\\d.]+)").findAll(probe("-i", path, "-map", stream, "-c", "copy", "-f", "null", "-")).last().groupValues
            .let { it[1].toInt() * 3600 + it[2].toInt() * 60 + it[3].toDouble() }
        return Triple(frames, dur("0:v:0"), dur("0:a:0"))
    }

    @Test
    fun cutsExportTheSameWithOrWithoutDrawing() = runBlocking {
        Fonts.install()
        ffmpegExe = assertNotNull(findFfmpeg(""))
        val src = File("build/screens/export-src.mp4").apply { parentFile.mkdirs() }
        if (!src.exists()) assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", "testsrc2=size=640x360:rate=30", "-f", "lavfi", "-i", "sine=frequency=440", "-t", "6", "-pix_fmt", "yuv420p", "-shortest", src.path)))
        val meta = Store.createProject(TYPE_VIDEO, "ตัด")
        val a = Store.importAsset(meta.id, src.path)
        // two cuts from one video, the second faster, in a portrait frame
        val doc = VideoDoc(
            aspect = ASPECT_9_16, fps = 30,
            clips = listOf(VClip("a", a, "a", CLIP_VIDEO, .5, 2.0, 6.0, hasAudio = true), VClip("b", a, "b", CLIP_VIDEO, 3.0, 5.0, 6.0, hasAudio = true, speed = 2f)),
        )
        assertTrue(doc.ffmpegCanDo())
        val fast = File("build/screens/export-fast.mp4").absolutePath
        assertNull(exportVideo(doc, meta.id, fast, 720, 30, emptyMap()) {})
        // 1.5 s + 2 s at double speed = 2.5 s = 75 frames, sound as long
        val (frames, vlen, alen) = measure(fast)
        assertEquals(75, frames)
        assertEquals(2.5, vlen, .05)
        assertEquals(2.5, alen, .08)
        // with a picture clip, a colour slide, a subtitle and text that fades in, ffmpeg still does it all,
        // and what comes out looks like the preview, also while the text fades and once the slide shows
        val pic = File("build/screens/export-pic.png")
        if (!pic.exists()) assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", "color=red:size=200x200:d=1", "-frames:v", "1", pic.path)))
        val p = Store.importAsset(meta.id, pic.path)
        val spec = app.tadtor.TextSpec("สวัสดี", "Anuphan", 90f, bold = true)
        val textArt = assertNotNull(OverlayArt().text(spec))
        val full = doc.copy(
            clips = doc.clips + VClip("p", p, "p", CLIP_IMAGE, 0.0, 1.0, 3600.0) + VClip("c", "", "c", CLIP_COLOR, 0.0, 1.0, 3600.0, color = 0xFF2050C0),
            subs = listOf(Sub("s", .2, 1.0, "ทดสอบ")),
            overlays = listOf(Overlay("t", "", "t", .3, 3.5, listOf(Key(0.0, 540f, 500f, textArt.width.toFloat(), textArt.height.toFloat())), kind = OV_TEXT, text = spec, animIn = ANIM_FADE, animDur = .5f)),
        )
        assertTrue(full.ffmpegCanDo())
        val pics = mapOf(p to assertNotNull(readBytes(Store.assetPath(meta.id, p)).toImageBitmap()))
        val layered = File("build/screens/export-layered.mp4").absolutePath
        assertNull(exportVideo(full, meta.id, layered, 720, 30, pics) {})
        assertEquals(135, measure(layered).first)
        for (t in listOf(.5, 3.0, 4.2)) {
            val got = assertNotNull(videoFrame(layered, t + .001, 720, 1280)).toAwtImage()
            val want = renderStill(full, meta.id, t, 720, pics).toAwtImage()
            var diff = 0L
            var count = 0
            for (y in 0 until 1280 step 8) for (x in 0 until 720 step 8) {
                count++
                val a = got.getRGB(x, y)
                val b = want.getRGB(x, y)
                diff += kotlin.math.abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) + kotlin.math.abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) + kotlin.math.abs((a and 0xFF) - (b and 0xFF))
            }
            val mean = diff / (count * 3.0)
            assertTrue(mean < 8, "frame at $t differs from the preview by $mean")
        }
        // a floating video needs every frame drawn here, and comes out just as long
        val floating = doc.copy(overlays = listOf(Overlay("v", a, "v", 0.0, 1.0, listOf(Key(0.0, 540f, 500f, 320f, 180f)), kind = OV_VIDEO, srcLen = 6.0)))
        assertFalse(floating.ffmpegCanDo())
        val slow = File("build/screens/export-drawn.mp4").absolutePath
        assertNull(exportVideo(floating, meta.id, slow, 720, 30, emptyMap()) {})
        assertEquals(75, measure(slow).first)
        Store.deleteProject(meta.id)
    }

    @Test
    fun filmStripFollowsTheVideo() = runBlocking {
        ffmpegExe = assertNotNull(findFfmpeg(""))
        val src = File("build/screens/strip-src.mp4").apply { parentFile.mkdirs() }
        // black for 2 s then white for 2 s, a key frame each second
        if (!src.exists()) assertNull(
            runFfmpeg(listOf("-f", "lavfi", "-i", "color=black:size=320x180:rate=30:d=2", "-f", "lavfi", "-i", "color=white:size=320x180:rate=30:d=2", "-filter_complex", "[0:v][1:v]concat=n=2:v=1[v]", "-map", "[v]", "-g", "30", "-pix_fmt", "yuv420p", src.path)),
        )
        val strip = assertNotNull(videoStrip(src.path, 4.0, 96, 54, 8))
        // it ends at the last key frame (3 s); later moments show that one
        assertTrue(strip.frames.size >= 6, "${strip.frames.size} frames")
        fun bright(t: Double) = (strip.at(t).toAwtImage().getRGB(48, 27) and 0xFF) / 255f
        assertTrue(bright(.5) < .2f && bright(3.5) > .8f, "${bright(.5)} ${bright(3.5)}")
    }

    @Test
    fun shapes() {
        assertEquals(1920 to 1080, ratioSize(16, 9, 1080))
        assertEquals(1080 to 1350, ratioSize(4, 5, 1080))
        assertEquals(2520 to 1080, ratioSize(21, 9, 1080))
        assertEquals(3840 to 2160, ratioSize(16, 9, 2160))
        // phone videos come out as the named shapes, others keep their own ratio
        assertEquals(ASPECT_9_16, shapeFor(1080, 1920).first)
        assertEquals(ASPECT_16_9, shapeFor(1920, 1088).first)
        assertEquals(Triple(ASPECT_CUSTOM, 4, 3), shapeFor(1440, 1080))
        assertEquals(Triple(ASPECT_CUSTOM, 4, 5), parseShape("4:5"))
        assertEquals(ASPECT_SOURCE, parseShape("source").first)
        assertEquals(ASPECT_16_9, parseShape("nonsense").first)
        // a logo in the top right corner stays there when the frame turns portrait
        val logo = Overlay("o", "p.png", "logo", 0.0, 5.0, listOf(Key(0.0, 1820f, 100f, 100f, 100f)))
        val turned = VideoDoc(overlays = listOf(logo)).reshaped(ASPECT_9_16, 9, 16)
        val k = turned.overlays[0].keys[0]
        assertEquals(1080 to 1920, turned.canvas)
        assertEquals(1820f / 1920f * 1080f, k.x, .5f)
        assertEquals(100f / 1080f * 1920f, k.y, .5f)
        assertEquals(100f, k.w)
    }
}
