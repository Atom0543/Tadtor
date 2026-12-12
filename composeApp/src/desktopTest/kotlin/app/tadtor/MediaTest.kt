package app.tadtor

import app.tadtor.audio.AudioClip
import app.tadtor.audio.mixParts
import app.tadtor.audio.addVolKey
import app.tadtor.audio.removeVolKey
import app.tadtor.audio.setVolumeAt
import app.tadtor.audio.volumeAt
import app.tadtor.image.ImageDoc
import app.tadtor.image.KIND_SHAPE
import app.tadtor.image.SHAPE_STAR
import app.tadtor.image.Layer
import app.tadtor.video.CLIP_IMAGE
import app.tadtor.video.CLIP_VIDEO
import app.tadtor.video.EASE_IN_OUT
import app.tadtor.video.Key
import app.tadtor.video.Overlay
import app.tadtor.video.VClip
import app.tadtor.video.addKey
import app.tadtor.video.edit
import app.tadtor.video.removeKey
import app.tadtor.video.VideoDoc
import app.tadtor.video.eased
import app.tadtor.video.exportVideo
import app.tadtor.video.autoCoverTime
import app.tadtor.video.renderCover
import androidx.compose.ui.graphics.toAwtImage
import javax.imageio.ImageIO
import app.tadtor.video.stateAt
import app.tadtor.video.ungroup
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MediaTest {
    private val dir = File(System.getenv("APPDATA"), "fixtures").apply { mkdirs() }

    private fun fixtures(): Pair<File, File> = runBlocking {
        ffmpegExe = assertNotNull(findFfmpeg(""), "ffmpeg must be installed for this test")
        val video = File(dir, "คลิป ทดสอบ.mp4")
        val song = File(dir, "เพลง.mp3")
        if (!video.exists()) assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", "testsrc=size=640x360:rate=30", "-f", "lavfi", "-i", "sine=frequency=440", "-t", "2", "-pix_fmt", "yuv420p", "-shortest", video.path)))
        if (!song.exists()) assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", "sine=frequency=220", "-t", "3", song.path)))
        video to song
    }

    @Test
    fun probeAndPeaks() = runBlocking {
        val (video, song) = fixtures()
        val v = assertNotNull(probeMedia(video.path))
        assertEquals(640, v.width); assertEquals(360, v.height); assertTrue(v.hasAudio); assertTrue(abs(v.duration - 2.0) < .1)
        val s = assertNotNull(probeMedia(song.path))
        assertTrue(!s.hasVideo && s.hasAudio && abs(s.duration - 3.0) < .1)
        val p = assertNotNull(audioPeaks(song.path, 50))
        assertTrue(p.size in 140..160 && p.max() > .05f, "peaks ${p.size} ${p.max()}")
        // frames come out at the asked size and rate
        val r = FrameReader(video.path, .5, 1.0, "PTS-STARTPTS", 320, 180, 10)
        var n = 0
        while (true) { val f = r.next() ?: break; assertEquals(320, f.width); n++ }
        r.close()
        assertTrue(n in 9..11, "frames $n")
    }

    @Test
    fun audioProjectExport() = runBlocking {
        val (video, song) = fixtures()
        val meta = Store.createProject(TYPE_AUDIO, "export")
        val a = Store.importAsset(meta.id, song.path)
        val b = Store.importAsset(meta.id, video.path)
        val clips = listOf(
            AudioClip("1", a, "a", .5, 2.5, 3.0, 0.0, fadeIn = .3),
            AudioClip("2", b, "b", 0.0, 2.0, 2.0, 1.5, lane = 1, volume = .5f, fadeOut = .5),
        )
        val inputs = mutableListOf<String>()
        val parts = clips.mixParts(meta.id, inputs)
        for (ext in listOf("mp3", "wav", "m4a")) {
            val out = File(dir, "ผล.$ext")
            assertNull(runFfmpeg(mixArgs(inputs, parts, 0.0, 3.5) + listOf("-metadata", "title=ทดสอบ", out.path)))
            val info = assertNotNull(probeMedia(out.path))
            assertTrue(abs(info.duration - 3.5) < .15, "$ext ${info.duration}")
        }
        // volume points: silent at the start, full by 2 s in, so the sound swells
        val swell = AudioClip("3", a, "a", 0.0, 3.0, 3.0, 0.0).addVolKey(0.0).setVolumeAt(0.0, 0f).addVolKey(2.0).setVolumeAt(2.0, 1f)
        assertEquals(.5f, swell.volumeAt(1.0), 1e-3f)
        assertEquals(1f, swell.volumeAt(2.5), 1e-3f)
        assertEquals(0f, swell.removeVolKey(2.0).removeVolKey(0.0).volume, 1e-3f)
        val swellInputs = mutableListOf<String>()
        val out = File(dir, "ไล่เสียง.wav")
        assertNull(runFfmpeg(mixArgs(swellInputs, listOf(swell).mixParts(meta.id, swellInputs), 0.0, 3.0) + listOf(out.path)))
        val pk = assertNotNull(audioPeaks(out.path, 50))
        val full = assertNotNull(audioPeaks(song.path, 50)).max()
        assertTrue(pk.slice(0..10).max() < full * .15f && pk.slice(110..140).max() > full * .6f, "swell ${pk.slice(0..10).max()} ${pk.slice(110..140).max()}")
        Store.deleteProject(meta.id)
    }

    @Test
    fun videoExport() = runBlocking {
        val (video, song) = fixtures()
        val meta = Store.createProject(TYPE_VIDEO, "export")
        val v = Store.importAsset(meta.id, video.path)
        val s = Store.importAsset(meta.id, song.path)
        val pic = File(dir, "pic.png").apply { writeBytes(samplePicture(200, 100)) }
        val (still, img) = assertNotNull(importPicture(meta.id, pic.path))
        val doc = VideoDoc(
            clips = listOf(
                VClip("c1", v, "v", CLIP_VIDEO, .5, 2.0, 2.0, hasAudio = true, speed = 1.5f),
                VClip("c2", still, "p", CLIP_IMAGE, 0.0, 1.0, 3600.0),
            ),
            overlays = listOf(Overlay("o", still, "o", .2, 1.5, listOf(Key(0.0, 300f, 300f, 200f, 100f, ease = EASE_IN_OUT), Key(1.0, 1500f, 700f, 400f, 200f, 90f, .5f)))),
            audio = listOf(AudioClip("a", s, "s", 0.0, 2.0, 3.0, 1.0, fadeIn = .2)),
        )
        val out = File(dir, "วิดีโอ.mp4")
        var last = 0f
        assertNull(exportVideo(doc, meta.id, out.path, 720, 30, mapOf(still to img)) { last = it })
        val info = assertNotNull(probeMedia(out.path))
        assertEquals(1280, info.width); assertEquals(720, info.height); assertTrue(info.hasAudio)
        assertTrue(abs(info.duration - 3.0) < .15, "duration ${info.duration}")
        assertTrue(last > .95f)
        // the cover rides along as the file's picture
        val report = ProcessBuilder(ffmpegExe, "-hide_banner", "-i", out.path).redirectErrorStream(true).start().inputStream.readBytes().decodeToString()
        assertTrue(report.contains("attached pic"), report)
        // automatic cover: a moment into the first clip; a blank project has none
        assertEquals(.5, doc.autoCoverTime()) // 1 s clip: its middle
        assertNull(VideoDoc().autoCoverTime())
        val cover = assertNotNull(renderCover(doc, meta.id, 360, mapOf(still to img)))
        assertEquals(640, cover.width); assertEquals(360, cover.height)
        ImageIO.write(cover.toAwtImage(), "png", File("build/screens/cover-auto.png").apply { parentFile.mkdirs() })
        Store.deleteProject(meta.id)
    }

    @Test
    fun keyframesAndGroups() {
        assertEquals(0f, eased(Key(0.0, 0f, 0f, 1f, 1f, ease = EASE_IN_OUT), 0f), 1e-3f)
        assertEquals(.5f, eased(Key(0.0, 0f, 0f, 1f, 1f, ease = EASE_IN_OUT), .5f), 1e-3f)
        val o = Overlay("o", "x", "x", 0.0, 2.0, listOf(Key(0.0, 0f, 0f, 10f, 10f), Key(2.0, 100f, 0f, 10f, 10f)))
        assertEquals(50f, o.stateAt(1.0).x, 1e-3f)
        // still picture: a key at 0, then moving it at 1s records a second key, so it travels
        val still = Overlay("s", "x", "x", 0.0, 2.0, listOf(Key(0.0, 0f, 0f, 10f, 10f)))
        assertEquals(80f, still.edit(1.0) { it.copy(x = 80f) }.stateAt(0.0).x, 1e-3f)
        val keyed = still.addKey(0.0)
        assertTrue(keyed.animated)
        // dragging between keys only shows the change there; + keeps it as a key
        val dragged = keyed.edit(1.0) { it.copy(x = 80f) }
        assertEquals(1, dragged.keys.size)
        assertEquals(80f, dragged.stateAt(1.0).x, 1e-3f)
        assertEquals(0f, dragged.stateAt(.5).x, 1e-3f)
        val moved = dragged.addKey(1.0)
        assertEquals(2, moved.keys.size)
        assertEquals(40f, moved.stateAt(.5).x, 1e-3f)
        assertTrue(!keyed.removeKey(0.0).animated)
        // a group 200x100 drawn 400x200 at (500,500), turned 90°: a layer centred at (50,50) lands at (500,400)
        val meta = Store.createProject(TYPE_VIDEO, "group")
        val g = ImageDoc(200, 100, 0, listOf(Layer("l", "l", "pic", 50f, 50f, 100f, 100f, rotation = 10f)))
        val parts = ungroup(Overlay("g", "flat", "g", 0.0, 1.0, listOf(Key(0.0, 500f, 500f, 400f, 200f, 90f)), group = g), meta.id, mutableMapOf<String, ImageBitmap>("pic" to samplePicture(100, 100).toImageBitmap()!!))
        val k = parts.single().keys.single()
        assertEquals(500f, k.x, 1e-2f); assertEquals(400f, k.y, 1e-2f); assertEquals(200f, k.w, 1e-2f); assertEquals(100f, k.rotation, 1e-2f)
        // a shape in the group comes out as its own drawn piece, not dropped for having no picture
        val withShape = g.copy(layers = g.layers + Layer("s", "ดาว", "", 150f, 50f, 40f, 40f, kind = KIND_SHAPE, shape = SHAPE_STAR, fill = 0xFFFF0000))
        val pics = mutableMapOf<String, ImageBitmap>("pic" to samplePicture(100, 100).toImageBitmap()!!)
        val two = ungroup(Overlay("g2", "flat", "g", 0.0, 1.0, listOf(Key(0.0, 500f, 500f, 400f, 200f)), group = withShape), meta.id, pics)
        assertEquals(2, two.size)
        val star = pics.getValue(two[1].src)
        val px = IntArray(1)
        star.readPixels(px, startX = 20, startY = 20, width = 1, height = 1)
        assertEquals(0xFFFF0000.toInt(), px[0], "the star is drawn in its piece")
        Store.deleteProject(meta.id)
    }
}
