package app.tadtor

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import app.tadtor.video.CLIP_COLOR
import app.tadtor.video.CLIP_IMAGE
import app.tadtor.video.CLIP_VIDEO
import app.tadtor.video.Key
import app.tadtor.video.OV_VIDEO
import app.tadtor.video.Overlay
import app.tadtor.video.TR_COUNT
import app.tadtor.video.TR_FADE
import app.tadtor.video.TR_SLIDE_L
import app.tadtor.video.TR_ZOOM
import app.tadtor.video.TransitionPanel
import app.tadtor.video.VClip
import app.tadtor.video.VideoDoc
import app.tadtor.video.exportVideo
import app.tadtor.video.ffmpegCanDo
import app.tadtor.video.renderStill
import app.tadtor.video.xfadeNames
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.awt.image.BufferedImage
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Transitions overlap two main clips; ffmpeg's export, the drawn export and the preview all show the same thing. */
class TransitionTest {
    private val out = File("build/screens").apply { mkdirs() }

    private fun meanDiff(a: BufferedImage, b: BufferedImage): Double {
        var diff = 0L
        var count = 0
        for (y in 0 until a.height step 6) for (x in 0 until a.width step 6) {
            count++
            val p = a.getRGB(x, y)
            val q = b.getRGB(x, y)
            diff += kotlin.math.abs((p shr 16 and 0xFF) - (q shr 16 and 0xFF)) + kotlin.math.abs((p shr 8 and 0xFF) - (q shr 8 and 0xFF)) + kotlin.math.abs((p and 0xFF) - (q and 0xFF))
        }
        return diff / (count * 3.0)
    }

    /** Frames of [path]'s video and seconds of its sound. */
    private fun measure(path: String): Pair<Int, Double> {
        fun probe(stream: String): String {
            val p = ProcessBuilder(listOf(ffmpegExe!!, "-hide_banner", "-i", path, "-map", stream, "-c", "copy", "-f", "null", "-")).redirectErrorStream(true).start()
            return p.inputStream.bufferedReader().readText().also { p.waitFor() }
        }
        val frames = Regex("frame=\\s*(\\d+)").findAll(probe("0:v:0")).last().groupValues[1].toInt()
        val t = Regex("time=(\\d+):(\\d+):([\\d.]+)").findAll(probe("0:a:0")).last().groupValues
        return frames to t[1].toInt() * 3600 + t[2].toInt() * 60 + t[3].toDouble()
    }

    @Test
    fun overlapIsKeptWithinHalfOfEitherClip() {
        val a = VClip("a", "", "a", CLIP_COLOR, 0.0, 4.0, 3600.0)
        val b = VClip("b", "", "b", CLIP_COLOR, 0.0, 1.0, 3600.0, trans = TR_FADE, transDur = 2.0)
        val c = VClip("c", "", "c", CLIP_COLOR, 0.0, 3.0, 3600.0, trans = TR_FADE, transDur = .5)
        val d = VideoDoc(clips = listOf(a, b, c))
        // b is 1 s long: neither of its transitions may take more than half of it
        assertEquals(.5, d.overlap(1), 1e-9)
        assertEquals(.5, d.overlap(2), 1e-9)
        assertEquals(listOf(0.0, 3.5, 4.0), d.starts())
        assertEquals(7.0, d.mainLength, 1e-9)
        val m = assertNotNull(d.mainAt(3.75))
        assertEquals("a", m.a.id)
        assertEquals("b", m.b?.id)
        assertEquals(.5f, m.q, 1e-6f)
        assertEquals("c", d.mainAt(4.5)?.a?.id)
        // a cut has no overlap, and the first clip's transition counts for nothing
        assertEquals(0.0, d.copy(clips = listOf(b, a)).overlap(0))
        assertEquals(5.0, d.copy(clips = listOf(b, a)).mainLength, 1e-9)
    }

    @Test
    fun everyTransitionExportsLikeThePreview() = runBlocking {
        Fonts.install()
        ffmpegExe = assertNotNull(findFfmpeg(""))
        val pa = File(out, "tr-a.png")
        val pb = File(out, "tr-b.png")
        if (!pa.exists()) assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", "testsrc2=size=640x360", "-frames:v", "1", pa.path)))
        if (!pb.exists()) assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", "smptebars=size=640x360", "-frames:v", "1", pb.path)))
        val meta = Store.createProject(TYPE_VIDEO, "ทรานซิชั่น")
        val a = Store.importAsset(meta.id, pa.path)
        val b = Store.importAsset(meta.id, pb.path)
        val pics = mapOf(a to assertNotNull(readBytes(Store.assetPath(meta.id, a)).toImageBitmap()), b to assertNotNull(readBytes(Store.assetPath(meta.id, b)).toImageBitmap()))
        val worst = mutableListOf<String>()
        for (k in 1 until TR_COUNT) {
            // two 2 s pictures crossing for 1 s: 3 s in all, the transition from 1 s to 2 s
            val doc = VideoDoc(fps = 30, clips = listOf(VClip("a", a, "a", CLIP_IMAGE, 0.0, 2.0, 3600.0), VClip("b", b, "b", CLIP_IMAGE, 0.0, 2.0, 3600.0, trans = k, transDur = 1.0)))
            assertTrue(doc.ffmpegCanDo())
            val file = File(out, "tr-${xfadeNames[k]}.mp4").absolutePath
            assertNull(exportVideo(doc, meta.id, file, 360, 30, pics) {}, xfadeNames[k])
            // times on a frame (30 a second): between two, the preview would be half a frame further on. Halfway through
            // a zoom, the whole frame is its middle pixel, whose colour the video format blurs with its neighbours'
            for (t in if (k == TR_ZOOM) listOf(1.3, 1.9) else listOf(1.3, 1.5)) {
                val got = assertNotNull(videoFrame(file, t, 640, 360)).toAwtImage()
                val want = renderStill(doc, meta.id, t, 360, pics).toAwtImage()
                if (t == 1.3) javax.imageio.ImageIO.write(want, "png", File(out, "tr-${xfadeNames[k]}-preview.png"))
                val mean = meanDiff(got, want)
                worst += "${xfadeNames[k]} at $t: ${"%.1f".format(mean)}"
                assertTrue(mean < 10, "${xfadeNames[k]} at $t differs from the preview by $mean")
            }
        }
        println(worst.joinToString("\n"))
        Store.deleteProject(meta.id)
    }

    @Test
    fun videoClipsCrossWithTheirSound() = runBlocking {
        ffmpegExe = assertNotNull(findFfmpeg(""))
        val src = File(out, "export-src.mp4")
        if (!src.exists()) assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", "testsrc2=size=640x360:rate=30", "-f", "lavfi", "-i", "sine=frequency=440", "-t", "6", "-pix_fmt", "yuv420p", "-shortest", src.path)))
        val meta = Store.createProject(TYPE_VIDEO, "ทรานซิชั่นวิดีโอ")
        val v = Store.importAsset(meta.id, src.path)
        val doc = VideoDoc(
            fps = 30,
            clips = listOf(
                VClip("a", v, "a", CLIP_VIDEO, 0.0, 2.0, 6.0, hasAudio = true),
                VClip("b", v, "b", CLIP_VIDEO, 3.0, 5.0, 6.0, hasAudio = true, trans = TR_SLIDE_L, transDur = .5),
            ),
        )
        // 2 s + 2 s less the half second they share
        val layered = File(out, "tr-video.mp4").absolutePath
        assertNull(exportVideo(doc, meta.id, layered, 720, 30, emptyMap()) {})
        // a floating video makes every frame drawn here instead; it must come out the same
        val drawnDoc = doc.copy(overlays = listOf(Overlay("f", v, "f", 0.0, .2, listOf(Key(0.0, 1800f, 1000f, 32f, 18f)), kind = OV_VIDEO, srcLen = 6.0)))
        assertFalse(drawnDoc.ffmpegCanDo())
        val drawn = File(out, "tr-video-drawn.mp4").absolutePath
        assertNull(exportVideo(drawnDoc, meta.id, drawn, 720, 30, emptyMap()) {})
        for (file in listOf(layered, drawn)) {
            // the two clips' sounds fade across the join instead of making the sound longer
            val (frames, sound) = measure(file)
            assertEquals(105, frames, file)
            assertEquals(3.5, sound, .08, file)
            for (t in listOf(1.6, 1.8)) {
                val got = assertNotNull(videoFrame(file, t, 1280, 720)).toAwtImage()
                val want = renderStill(doc, meta.id, t, 720, emptyMap()).toAwtImage()
                val mean = meanDiff(got, want)
                assertTrue(mean < 10, "$file at $t differs from the preview by $mean")
            }
        }
        Store.deleteProject(meta.id)
    }

    @Test
    fun cutsAndTransitionsUnderTextAndPastTheClips() = runBlocking {
        Fonts.install()
        ffmpegExe = assertNotNull(findFfmpeg(""))
        val src = File(out, "export-src.mp4")
        if (!src.exists()) assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", "testsrc2=size=640x360:rate=30", "-f", "lavfi", "-i", "sine=frequency=440", "-t", "6", "-pix_fmt", "yuv420p", "-shortest", src.path)))
        val pa = File(out, "tr-a.png")
        if (!pa.exists()) assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", "testsrc2=size=640x360", "-frames:v", "1", pa.path)))
        val meta = Store.createProject(TYPE_VIDEO, "ทรานซิชั่นใต้ข้อความ")
        val v = Store.importAsset(meta.id, src.path)
        val p = Store.importAsset(meta.id, pa.path)
        val pics = mapOf(p to assertNotNull(readBytes(Store.assetPath(meta.id, p)).toImageBitmap()))
        val spec = TextSpec("ทดสอบ", "Anuphan", 90f, bold = true)
        val art = assertNotNull(OverlayArt().text(spec))
        // picture 2 s, a plain cut to a 1 s slide, then a circle into the video (half a second, half the slide):
        // the clips end at 4.5 s, and text on top keeps the video going on the background to 5.5 s
        val doc = VideoDoc(
            fps = 30,
            clips = listOf(
                VClip("p", p, "p", CLIP_IMAGE, 0.0, 2.0, 3600.0),
                VClip("c", "", "c", CLIP_COLOR, 0.0, 1.0, 3600.0, color = 0xFF2050C0),
                VClip("v", v, "v", CLIP_VIDEO, 3.0, 5.0, 6.0, hasAudio = true, trans = app.tadtor.video.TR_CIRCLE, transDur = 1.0),
            ),
            overlays = listOf(Overlay("t", "", "t", 2.2, 3.3, listOf(Key(0.0, 960f, 300f, art.width.toFloat(), art.height.toFloat())), kind = app.tadtor.video.OV_TEXT, text = spec)),
        )
        assertEquals(4.5, doc.mainLength, 1e-9)
        assertTrue(doc.ffmpegCanDo())
        val file = File(out, "tr-under-text.mp4").absolutePath
        assertNull(exportVideo(doc, meta.id, file, 720, 30, pics) {})
        val (frames, sound) = measure(file)
        assertEquals(165, frames)
        assertEquals(5.5, sound, .08)
        // the picture, the slide, inside the circle, the video alone, and the background past the clips
        for (t in listOf(1.0, 2.2, 2.7, 3.6, 5.0)) {
            val got = assertNotNull(videoFrame(file, t, 1280, 720)).toAwtImage()
            val want = renderStill(doc, meta.id, t, 720, pics).toAwtImage()
            val mean = meanDiff(got, want)
            assertTrue(mean < 10, "at $t the export differs from the preview by $mean")
        }
        Store.deleteProject(meta.id)
    }

    @Test
    fun panelAndJoins() {
        var clock = 0L
        val c = VClip("b", "", "คลิป 2", CLIP_COLOR, 0.0, 3.0, 3600.0, trans = TR_FADE, transDur = 1.0)
        ImageComposeScene(320, 760, Density(1f)) {
            TadtorTheme(LANG_TH) { androidx.compose.foundation.layout.Column(Modifier.width(320.dp)) { TransitionPanel(c, .75, {}, {}) } }
        }.use { scene ->
            repeat(10) { clock += 16_000_000L; scene.render(clock) }
            // the tiles play their transition: halfway through, 0.8 s into their round
            clock += 640_000_000L
            repeat(3) { clock += 16_000_000L; scene.render(clock) }
            File(out, "transition-panel.png").writeBytes(scene.render(clock).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
        val items = listOf(TItem("a", 0.0, 3.0, Color.Blue, "คลิป 1", 0.0, 0.0), TItem("b", 2.5, 3.0, Color.Blue, "คลิป 2", 0.0, 0.0), TItem("c", 5.5, 2.0, Color.Blue, "คลิป 3", 0.0, 0.0))
        val joins = listOf(TJoin("j1", 2.75, true), TJoin("j2", 5.5, false))
        var picked: String? = null
        var trimmed = ""
        ImageComposeScene(900, 160, Density(1f)) {
            TadtorTheme(LANG_TH) {
                Timeline(listOf(TLane(0, "วิดีโอ", 60.dp, items, magnetic = true, joins = joins)), 0.0, setOf("j1"), modifier = Modifier.fillMaxSize(), onSeek = {}, onSelect = { id, _ -> picked = id }, onMove = { _, _, _, _ -> }, onReorder = { _, _ -> }, onTrim = { id, _, dr, done -> if (done) trimmed = "$id $dr" })
            }
        }.use { scene ->
            clock += 16_000_000L
            scene.render(clock)
            File(out, "timeline-joins.png").writeBytes(scene.render(clock).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            // the second join's tile: 76 + 5.5 s * 60, the lane's middle
            scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, androidx.compose.ui.geometry.Offset(406f, 56f))
            scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Release, androidx.compose.ui.geometry.Offset(406f, 56f))
            clock += 16_000_000L
            scene.render(clock)
            assertEquals("j2", picked)
            // the end of clip 1 lies inside clip 2 (they overlap from 2.5 s): pulling it trims clip 1, half a second shorter
            for ((type, x) in listOf(androidx.compose.ui.input.pointer.PointerEventType.Press to 256f, androidx.compose.ui.input.pointer.PointerEventType.Move to 240f, androidx.compose.ui.input.pointer.PointerEventType.Move to 226f, androidx.compose.ui.input.pointer.PointerEventType.Release to 226f)) {
                scene.sendPointerEvent(type, androidx.compose.ui.geometry.Offset(x, 36f))
                clock += 16_000_000L
                scene.render(clock)
            }
            assertTrue(trimmed.startsWith("a -0.5"), "pulled: $trimmed")
        }
    }
}
