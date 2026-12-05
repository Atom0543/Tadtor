package app.tadtor

import androidx.compose.ui.graphics.asSkiaBitmap
import app.tadtor.video.ANIM_FADE
import app.tadtor.video.ANIM_POP
import app.tadtor.video.CLIP_IMAGE
import app.tadtor.video.CLIP_VIDEO
import app.tadtor.video.Key
import app.tadtor.video.OV_STICKER
import app.tadtor.video.OV_TEXT
import app.tadtor.video.Overlay
import app.tadtor.video.VClip
import app.tadtor.video.VideoDoc
import app.tadtor.video.clipFrame
import app.tadtor.video.exportVideo
import kotlinx.coroutines.runBlocking
import kotlinx.io.files.Path
import org.jetbrains.skia.Color
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Surface
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TextTest {
    private val out = File("build/screens").apply { mkdirs() }

    @Test
    fun textStickersEffectsAndCutout() = runBlocking {
        Fonts.install()
        Stickers.load()
        assertNotNull(Fonts.faces.firstOrNull { it.name == "Kanit" }?.bold)
        val art = OverlayArt()
        val spec = TextSpec("สวัสดี Tadtor\nบรรทัดสอง", "Kanit", 90f, bold = true, stroke = 6f, bg = 0xCC000000)
        val full = assertNotNull(art.text(spec))
        assertTrue(full.width > 400 && full.height > 180, "${full.width}x${full.height}")
        val typed = assertNotNull(art.text(spec, 3))
        assertEquals(full.width, typed.width); assertEquals(full.height, typed.height)
        File(out, "text-render.png").writeBytes(encodePng(full))
        val logo = assertNotNull(art.sticker("si_youtube", 0xFFFF0000))
        assertEquals(512, maxOf(logo.width, logo.height))

        // export: red background, a picture clip, text fading in, a sticker popping in
        ffmpegExe = findFfmpeg("")
        val meta = Store.createProject(TYPE_VIDEO, "text")
        val pic = File(out, "pic-src.png").apply { writeBytes(samplePicture(400, 200)) }
        val (still, img) = assertNotNull(importPicture(meta.id, pic.path))
        val doc = VideoDoc(
            clips = listOf(VClip("c", still, "p", CLIP_IMAGE, 0.0, 2.0, 3600.0), VClip("k", "", "k", app.tadtor.video.CLIP_COLOR, 0.0, 1.0, 3600.0, color = 0xFF34C759)),
            overlays = listOf(
                Overlay("t", "", "t", 0.0, 2.0, listOf(Key(0.0, 960f, 300f, full.width.toFloat(), full.height.toFloat())), kind = OV_TEXT, text = spec, animIn = ANIM_FADE, animDur = .5f),
                Overlay("s", "", "s", 0.0, 2.0, listOf(Key(0.0, 1600f, 800f, 240f, 240f)), lane = 1, kind = OV_STICKER, sticker = "si_youtube", tint = 0xFFFF0000, animIn = ANIM_POP),
            ),
            background = 0xFFCC2222,
        )
        val mp4 = File(out, "text-export.mp4")
        assertNull(exportVideo(doc, meta.id, mp4.path, 720, 30, mapOf(still to img)) {})
        for (t in listOf(.1, 1.0, 2.5)) {
            val f = assertNotNull(videoFrame(mp4.path, t, 640, 360))
            File(out, "text-export-$t.png").writeBytes(encodePng(f))
        }

        // a cut-out clip reads back with its transparency
        val folder = "cut_test"
        for (n in 0 until 3) {
            val s = Surface.makeRasterN32Premul(64, 36)
            s.canvas.clear(Color.TRANSPARENT)
            s.canvas.drawRect(org.jetbrains.skia.Rect.makeXYWH(16f, 8f, 32f, 20f), org.jetbrains.skia.Paint().apply { color = Color.GREEN })
            Store.writeBytes(Path(Store.assetPath(meta.id, "$folder/${n.toString().padStart(5, '0')}.png")), s.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
        val clip = VClip("v", "none.mp4", "v", CLIP_VIDEO, 1.0, 1.1, 5.0, cutout = folder, cutFrom = 1.0, cutFps = 30)
        val frame = assertNotNull(clipFrame(meta.id, clip, 1.033, 64, 36))
        val bmp = frame.asSkiaBitmap()
        assertEquals(0, Color.getA(bmp.getColor(2, 2)))
        assertEquals(255, Color.getA(bmp.getColor(32, 18)))
        Store.deleteProject(meta.id)
        Unit
    }
}
