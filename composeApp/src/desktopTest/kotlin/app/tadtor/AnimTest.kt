package app.tadtor

import kotlin.test.BeforeTest
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import app.tadtor.video.ANIM_COUNT
import app.tadtor.video.ANIM_FADE
import app.tadtor.video.ANIM_NONE
import app.tadtor.video.ANIM_SLIDE
import app.tadtor.video.ANIM_SPIN
import app.tadtor.video.ANIM_ZOOM_IN
import app.tadtor.video.CLIP_IMAGE
import app.tadtor.video.CameraSection
import app.tadtor.video.ClipKeySections
import app.tadtor.video.EffectSection
import app.tadtor.video.Key
import app.tadtor.video.MOVE_COUNT
import app.tadtor.video.MOVE_PAN_LEFT
import app.tadtor.video.MOVE_SHAKE
import app.tadtor.video.MOVE_ZOOM_IN
import app.tadtor.video.Overlay
import app.tadtor.video.TR_FADE
import app.tadtor.video.VClip
import app.tadtor.video.VideoDoc
import app.tadtor.video.VideoPreview
import app.tadtor.video.animFx
import app.tadtor.video.effectAt
import app.tadtor.video.exportVideo
import app.tadtor.video.ffmpegCanDo
import app.tadtor.video.moveMotion
import app.tadtor.video.previewPlace
import app.tadtor.video.renderStill
import app.tadtor.video.track
import app.tadtor.video.fromTrack
import app.tadtor.video.moves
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

/** Animation: effects end where the item rests, main clips move, and an export looks like the preview. */
class AnimTest {
    /** Compose sets up its drawing when the first window or scene opens; the app always has one, a test may not yet. */
    @BeforeTest
    fun openScene() = ImageComposeScene(1, 1).close()

    private val out = File("build/screens").apply { mkdirs() }

    @Test
    fun effectsEndInPlace() {
        for (e in 0 until ANIM_COUNT) {
            val m = animFx(e, 1f, 200f, 100f)
            val off = abs(m.dx) + abs(m.dy) + abs(m.turn) + abs(m.sx - 1f) + abs(m.sy - 1f) + abs(m.alpha - 1f) + abs(m.reveal - 1f)
            assertTrue(off < 1e-3f, "effect $e is not in place at its end: $off")
        }
        // the first effects still look as they always did
        assertEquals(.5f, animFx(ANIM_FADE, .5f, 200f, 100f).alpha)
        assertEquals((1f - (1f - .125f)) * 100f * .8f, animFx(ANIM_SLIDE, .5f, 200f, 100f).dy, 1e-3f)
        assertTrue(abs(animFx(ANIM_SPIN, .2f, 200f, 100f).turn) > 10f)
        // a camera move starts from the frame as it is, takes its time, then holds
        assertEquals(1f, moveMotion(MOVE_ZOOM_IN, 0.0, 3.0, 640f, 360f).sx)
        assertTrue(moveMotion(MOVE_ZOOM_IN, 3.0, 3.0, 640f, 360f).sx > 1.1f)
        assertEquals(moveMotion(MOVE_ZOOM_IN, 3.0, 3.0, 640f, 360f).sx, moveMotion(MOVE_ZOOM_IN, 90.0, 3.0, 640f, 360f).sx)
        assertTrue(moveMotion(MOVE_ZOOM_IN, 1.5, 3.0, 640f, 360f).sx < moveMotion(MOVE_ZOOM_IN, 3.0, 3.0, 640f, 360f).sx)
        for (m in 1 until MOVE_COUNT) assertTrue(moveMotion(m, 1.5, 3.0, 640f, 360f).sx >= 1f, "move $m shows past the picture's edge")
        // a shake keeps going late in a long clip, as much as at its start
        fun spread(from: Double) = (0 until 30).map { moveMotion(MOVE_SHAKE, from + it / 30.0, 3.0, 640f, 360f).dx }.let { it.max() - it.min() }
        assertTrue(spread(0.0) > 8f && spread(80.0) > 8f, "the shake died down: ${spread(0.0)} then ${spread(80.0)}")
        // entrance first, exit last, nothing in the middle
        assertEquals(ANIM_ZOOM_IN, effectAt(ANIM_ZOOM_IN, ANIM_FADE, .5f, .1, 3.0).first)
        assertEquals(ANIM_FADE, effectAt(ANIM_ZOOM_IN, ANIM_FADE, .5f, 2.9, 3.0).first)
        assertEquals(ANIM_NONE, effectAt(ANIM_ZOOM_IN, ANIM_FADE, .5f, 1.5, 3.0).first)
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
    fun movingClipExportsAsPreviewed() = runBlocking {
        Fonts.install()
        ffmpegExe = assertNotNull(findFfmpeg(""))
        val pa = File(out, "tr-a.png")
        if (!pa.exists()) assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", "testsrc2=size=640x360", "-frames:v", "1", pa.path)))
        val meta = Store.createProject(TYPE_VIDEO, "ขยับคลิป")
        val a = Store.importAsset(meta.id, pa.path)
        val pics = mapOf(a to assertNotNull(readBytes(Store.assetPath(meta.id, a)).toImageBitmap()))
        val plain = VClip("a", a, "a", CLIP_IMAGE, 0.0, 3.0, 3600.0)
        assertTrue(VideoDoc(fps = 30, clips = listOf(plain)).ffmpegCanDo())
        // half the frame, sliding from the top-left quarter to the bottom-right one, turned a little, zooming in on itself
        val moving = plain.copy(
            keys = listOf(Key(0.0, 480f, 270f, 960f, 540f), Key(3.0, 1440f, 810f, 960f, 540f, rotation = 10f)), keyed = true,
            animIn = ANIM_ZOOM_IN, move = MOVE_PAN_LEFT,
        )
        val doc = VideoDoc(fps = 30, clips = listOf(moving), background = 0xFF000000)
        assertFalse(doc.ffmpegCanDo())
        val file = File(out, "anim-clip.mp4").absolutePath
        assertNull(exportVideo(doc, meta.id, file, 360, 30, pics) {})
        for (t in listOf(.2, 1.5)) {
            val got = assertNotNull(videoFrame(file, t, 640, 360)).toAwtImage()
            val want = renderStill(doc, meta.id, t, 360, pics).toAwtImage()
            javax.imageio.ImageIO.write(want, "png", File(out, "anim-clip-$t-preview.png"))
            javax.imageio.ImageIO.write(got, "png", File(out, "anim-clip-$t-export.png"))
            val mean = meanDiff(got, want)
            println("anim clip at $t: $mean")
            assertTrue(mean < 6, "at $t the export differs from the preview by $mean")
        }
        // half way the clip sits in the middle: the corners show the black background
        val mid = renderStill(doc, meta.id, 1.5, 360, pics).toAwtImage()
        assertEquals(0, mid.getRGB(4, 4) and 0xFFFFFF, "corner is not background")
        assertTrue(mid.getRGB(320, 180) and 0xFFFFFF != 0, "middle is empty")
        Store.deleteProject(meta.id)
    }

    @Test
    fun laterClipsMoveInTheExportToo() = runBlocking {
        Fonts.install()
        ffmpegExe = assertNotNull(findFfmpeg(""))
        val pa = File(out, "tr-a.png")
        if (!pa.exists()) assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", "testsrc2=size=640x360", "-frames:v", "1", pa.path)))
        val meta = Store.createProject(TYPE_VIDEO, "คลิปที่สองขยับ")
        val a = Store.importAsset(meta.id, pa.path)
        val pics = mapOf(a to assertNotNull(readBytes(Store.assetPath(meta.id, a)).toImageBitmap()))
        // the second clip fades in over the first while zooming in on itself, the camera pushes in all along, and it fades away at its end
        val first = VClip("a", a, "a", CLIP_IMAGE, 0.0, 2.0, 3600.0)
        val second = first.copy(id = "b", trans = TR_FADE, transDur = .5, animIn = ANIM_ZOOM_IN, animOut = ANIM_FADE, move = MOVE_ZOOM_IN)
        val doc = VideoDoc(fps = 30, clips = listOf(first, second), background = 0xFF000000)
        assertFalse(doc.ffmpegCanDo())
        val s = doc.starts()[1]
        val file = File(out, "anim-second.mp4").absolutePath
        assertNull(exportVideo(doc, meta.id, file, 360, 30, pics) {})
        for (t in listOf(s + .2, s + .7, s + 1.4, s + 1.8)) {
            val got = assertNotNull(videoFrame(file, t, 640, 360)).toAwtImage()
            val want = renderStill(doc, meta.id, t, 360, pics).toAwtImage()
            javax.imageio.ImageIO.write(want, "png", File(out, "anim-second-$t-preview.png"))
            javax.imageio.ImageIO.write(got, "png", File(out, "anim-second-$t-export.png"))
            val mean = meanDiff(got, want)
            println("second clip at $t: $mean")
            assertTrue(mean < 6, "at $t the export differs from the preview by $mean")
        }
        // between its entrance and its exit the camera still moves
        val early = renderStill(doc, meta.id, s + .7, 360, pics).toAwtImage()
        val late = renderStill(doc, meta.id, s + 1.4, 360, pics).toAwtImage()
        assertTrue(meanDiff(early, late) > 3, "the camera stood still")
        Store.deleteProject(meta.id)
    }

    @Test
    fun longClipsShakeAndZoomAsSet() = runBlocking {
        Fonts.install()
        ffmpegExe = assertNotNull(findFfmpeg(""))
        val pa = File(out, "tr-a.png")
        if (!pa.exists()) assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", "testsrc2=size=640x360", "-frames:v", "1", pa.path)))
        val meta = Store.createProject(TYPE_VIDEO, "คลิปยาวสั่น")
        val a = Store.importAsset(meta.id, pa.path)
        val pics = mapOf(a to assertNotNull(readBytes(Store.assetPath(meta.id, a)).toImageBitmap()))
        suspend fun still(c: VClip, t: Double) = renderStill(VideoDoc(fps = 30, clips = listOf(c), background = 0xFF000000), meta.id, t, 360, pics).toAwtImage()
        // a minute and a half in, a 100 s clip still shakes from one frame to the next
        val shaking = VClip("s", a, "s", CLIP_IMAGE, 0.0, 100.0, 3600.0, move = MOVE_SHAKE)
        val shake = meanDiff(still(shaking, 90.0), still(shaking, 90.0 + 2 / 30.0))
        println("shake at 90 s: $shake")
        assertTrue(shake > 3, "the shake died down on a long clip: $shake")
        // a zoom set to 2 s moves over those 2 s and then holds, however long the clip
        val zooming = VClip("z", a, "z", CLIP_IMAGE, 0.0, 100.0, 3600.0, move = MOVE_ZOOM_IN, moveDur = 2f)
        val moving = meanDiff(still(zooming, .2), still(zooming, 1.8))
        val held = meanDiff(still(zooming, 2.5), still(zooming, 80.0))
        println("zoom: moving $moving, held $held")
        assertTrue(moving > 3, "the zoom did not move in its 2 s: $moving")
        assertTrue(held < .5, "the zoom kept going after its 2 s: $held")
        Store.deleteProject(meta.id)
    }

    @Test
    fun selectedClipDragsOnThePreview() {
        val w = 800f
        val h = 500f
        val clip = VClip("c", "", "c", CLIP_IMAGE, 0.0, 3.0, 3600.0)
        val doc = VideoDoc(fps = 30, clips = listOf(clip))
        val (cw, ch) = doc.canvas
        var got: List<Overlay> = emptyList()
        ImageComposeScene(w.toInt(), h.toInt(), Density(1f)) {
            TadtorTheme(LANG_TH) {
                VideoPreview(
                    doc, 1.0, null, null, emptyMap(), OverlayArt(), setOf("c"), clip.track(0.0, cw, ch), 1f, Offset.Zero, Modifier.fillMaxSize(),
                    onSelect = { _, _ -> }, onView = { _, _ -> }, onPreview = { got = it }, onCommit = {},
                )
            }
        }.use { scene ->
            var clock = 0L
            fun frame() { clock += 16_000_000L; scene.render(clock) }
            frame()
            val (s, o) = previewPlace(w, h, cw, ch, 1f, Offset.Zero)
            val from = o + Offset(cw / 2f, ch / 2f) * s
            scene.sendPointerEvent(PointerEventType.Press, from); frame()
            for (i in 1..10) { scene.sendPointerEvent(PointerEventType.Move, from + Offset(10f * i, 5f * i)); frame() }
            scene.sendPointerEvent(PointerEventType.Release, from + Offset(100f, 50f)); frame()
        }
        val moved = assertNotNull(got.singleOrNull { it.id == "c" }, "the clip did not move")
        val k = moved.keys.single()
        assertEquals(cw / 2f + 100f / previewPlace(w, h, cw, ch, 1f, Offset.Zero).first, k.x, 1f)
        assertEquals(cw.toFloat(), k.w, 1e-3f)
        assertTrue(VideoDoc(fps = 30, clips = listOf(clip.fromTrack(moved, cw, ch))).clips.single().moves)
        // a finger that wobbles a little snaps back to the middle: the clip still fills the frame, and ffmpeg can still join it
        val snapped = moved.copy(keys = listOf(k.copy(x = cw / 2f, y = ch / 2f)))
        val back = clip.fromTrack(snapped, cw, ch)
        assertTrue(back.keys.isEmpty(), "a filling key was kept")
        assertTrue(VideoDoc(fps = 30, clips = listOf(back)).ffmpegCanDo())
    }

    @Test
    fun panel() = runBlocking {
        Fonts.install()
        val clip = VClip("c", "", "คลิปขยับ", CLIP_IMAGE, 0.0, 3.0, 3600.0, animIn = ANIM_ZOOM_IN, move = MOVE_ZOOM_IN)
        ImageComposeScene(360, 2400, Density(1f)) {
            TadtorTheme(LANG_TH) {
                Column(Modifier.width(360.dp).verticalScroll(rememberScrollState())) {
                    EffectSection(clip.animIn, clip.animOut, clip.animDur, false) { _, _, _ -> }
                    CameraSection(clip.move, clip.moveDur, clip.length) { _, _ -> }
                    ClipKeySections(clip, 0.0, 1.0, 1920, 1080, {}, {}, {})
                }
            }
        }.use { scene ->
            var t = 0L
            repeat(10) { scene.render(t); t += 50_000_000L }
            File(out, "anim-panel.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
    }
}
