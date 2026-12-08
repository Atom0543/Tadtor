package app.tadtor

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import app.tadtor.audio.AudioClip
import app.tadtor.video.CLIP_VIDEO
import app.tadtor.video.Key
import app.tadtor.video.NewVideoDialog
import app.tadtor.video.OV_STICKER
import app.tadtor.video.OV_TEXT
import app.tadtor.video.OV_VIDEO
import app.tadtor.video.Overlay
import app.tadtor.video.VClip
import app.tadtor.video.VIDEO_DOC
import app.tadtor.video.VideoDoc
import app.tadtor.video.VideoEditor
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Renders the video editor at the real window size (1536x800 at 1x) and clicks through its tabs. */
class RenderVideo {
    private val out = File("build/screens").apply { mkdirs() }

    private var clock = 0L
    // one thread draws and runs the editor's coroutines, as the window's does, so work finishing on another thread
    // never handles input at the same time as the test
    private val ui = java.util.concurrent.Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private fun <T> onUi(f: () -> T): T = runBlocking(ui) { f() }

    private fun ImageComposeScene.settle(frames: Int = 40) {
        repeat(frames) { onUi { render(clock) }; clock += 50_000_000L; Thread.sleep(40) }
    }

    private fun ImageComposeScene.shot(name: String) = File(out, "$name.png").writeBytes(onUi { render(clock) }.encodeToData(EncodedImageFormat.PNG)!!.bytes)

    private fun ImageComposeScene.click(x: Float, y: Float) {
        onUi { sendPointerEvent(PointerEventType.Press, Offset(x, y)); sendPointerEvent(PointerEventType.Release, Offset(x, y)) }
        settle(10)
    }

    private fun ImageComposeScene.drag(x0: Float, y: Float, x1: Float, y1: Float = y) {
        onUi { sendPointerEvent(PointerEventType.Press, Offset(x0, y)) }
        for (i in 1..10) { onUi { sendPointerEvent(PointerEventType.Move, Offset(x0 + (x1 - x0) * i / 10, y + (y1 - y) * i / 10)) }; settle(1) }
        onUi { sendPointerEvent(PointerEventType.Release, Offset(x1, y1)) }
        settle(10)
    }

    @Test
    fun editor() = runBlocking {
        Fonts.install()
        Stickers.load()
        ffmpegExe = assertNotNull(findFfmpeg(""))
        val video = File(out, "render-clip.mp4")
        if (!video.exists()) assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", "testsrc=size=640x360:rate=30", "-f", "lavfi", "-i", "sine=frequency=440", "-t", "4", "-pix_fmt", "yuv420p", "-shortest", video.path)))
        val meta = Store.createProject(TYPE_VIDEO, "ทริปทะเล")
        val v = Store.importAsset(meta.id, video.path)
        val spec = TextSpec("ทะเลสวยมาก", "Kanit", 110f, bold = true, stroke = 7f)
        val img = assertNotNull(OverlayArt().text(spec))
        val doc = VideoDoc(
            clips = listOf(VClip("c1", v, "คลิปทะเล", CLIP_VIDEO, 0.0, 4.0, 4.0, hasAudio = true), VClip("c2", v, "คลิปสอง", CLIP_VIDEO, 1.0, 3.0, 4.0, hasAudio = true)),
            overlays = listOf(
                Overlay("t", "", "ทะเลสวยมาก", 0.0, 3.0, listOf(Key(0.0, 960f, 540f, img.width.toFloat(), img.height.toFloat()), Key(1.5, 700f, 400f, img.width.toFloat(), img.height.toFloat())), kind = OV_TEXT, text = spec),
                Overlay("s", "", "YouTube", .5, 2.5, listOf(Key(0.0, 1650f, 900f, 220f, 220f)), lane = 1, kind = OV_STICKER, sticker = "si_youtube", tint = 0xFFFF0000),
            ),
            audio = listOf(AudioClip("a", v, "เสียงคลิป", 0.0, 4.0, 4.0, 0.0, 0, vol = listOf(app.tadtor.audio.VolKey(.5, 1f), app.tadtor.audio.VolKey(3.0, .3f)))),
        )
        Store.writeProjectFile(meta, VIDEO_DOC, json.encodeToString(doc))
        onUi { ImageComposeScene(1536, 800, Density(1f), coroutineContext = ui) { TadtorTheme(LANG_TH) { VideoEditor(meta, emptyList(), {}, {}) } } }.use { scene ->
            scene.settle()
            scene.shot("video-editor")
            scene.click(163f, 80f)
            scene.shot("video-text-tab")
            scene.click(226f, 80f)
            scene.shot("video-sticker-tab")
            scene.click(182f, 80f)
            scene.shot("video-sub-tab")
            scene.click(226f, 80f)
            scene.click(150f, 676f)
            scene.click(99f, 80f)
            scene.shot("probe-text-timeline")
            scene.click(180f, 636f)
            scene.click(36f, 80f)
            scene.shot("probe-sticker-timeline")
            scene.click(200f, 725f)
            scene.shot("video-clip-selected")
            scene.click(284f, 520f)
            scene.shot("video-tool-filter")
            scene.click(284f, 520f)
            scene.click(768f, 268f)
            scene.shot("video-text-selected")
            // clicking the 1.5 s keyframe diamond takes the playhead there
            scene.click(166f, 675f)
            scene.shot("video-key-clicked")
            // a sound with volume keys shows its volume line, and picking it lists the keys
            scene.click(250f, 785f)
            scene.shot("video-sound-keys")
            scene.click(768f, 268f)
            scene.click(36f, 80f)
            scene.shot("video-after-tab")
            // the sticker on layer 2 dragged down to layer 1 must stay on layer 1 (it used to get lane -1 and vanish)
            scene.drag(180f, 636f, 180f, 676f)
            scene.settle(10)
            val moved = json.decodeFromString<VideoDoc>(assertNotNull(Store.readProjectFile(meta.id, VIDEO_DOC))).overlays.first { it.id == "s" }
            assertEquals(0, moved.lane)
            scene.shot("video-dragged-down")
            scene.click(99f, 80f)
            scene.shot("video-audio-shelf")
            scene.click(277f, 80f)
            scene.shot("video-folded")
            scene.click(32f, 110f)
            // an empty part of the frame picks the background, whose colour then shows on the right
            scene.click(500f, 440f)
            scene.shot("video-bg-selected")
            // the shelf's video dragged onto the frame floats there, with its own sound
            scene.drag(150f, 195f, 600f, 150f)
            scene.settle(30)
            fun saved() = json.decodeFromString<VideoDoc>(assertNotNull(Store.readProjectFile(meta.id, VIDEO_DOC)))
            val floating = assertNotNull(saved().overlays.firstOrNull { it.kind == OV_VIDEO })
            assertEquals(true, floating.hasAudio)
            scene.shot("video-floating")
            // a sound dragged onto the first sound row lands there at the drop second
            scene.click(99f, 80f)
            scene.drag(150f, 221f, 600f, 780f)
            scene.settle(10)
            scene.shot("video-sound-dropped")
            assertNotNull(saved().audio.firstOrNull { it.at > 5 && it.lane == 0 }, saved().audio.toString())
            val mp4 = File(out, "floating.mp4")
            assertNull(app.tadtor.video.exportVideo(saved(), meta.id, mp4.path, 720, 30, emptyMap()) {})
            scene.click(1511f, 527f)
            scene.shot("video-full")
        }
        onUi { ImageComposeScene(1536, 800, Density(1f), coroutineContext = ui) { TadtorTheme(LANG_TH) { NewVideoDialog({}, {}, {}) } } }.use { scene ->
            scene.settle(10)
            scene.click(768f, 380f)
            scene.shot("video-new")
        }
        // the cover tile at the head of the video row opens the cover picker
        onUi { ImageComposeScene(1536, 800, Density(1f), coroutineContext = ui) { TadtorTheme(LANG_TH) { VideoEditor(meta, emptyList(), {}, {}) } } }.use { scene ->
            scene.settle(40)
            scene.click(38f, 725f)
            scene.settle(40)
            scene.shot("video-cover")
        }
        // subtitles: their row on top of the timeline, a long Thai line wrapped on the frame, and their panel
        val subbed = json.decodeFromString<VideoDoc>(assertNotNull(Store.readProjectFile(meta.id, VIDEO_DOC)))
        Store.writeProjectFile(meta, VIDEO_DOC, json.encodeToString(subbed.copy(subs = listOf(
            app.tadtor.video.Sub("s1", 0.0, 2.0, "วันนี้พวกเราจะพาทุกคนไปเที่ยวทะเลที่สวยที่สุดในประเทศไทย อากาศดีมากและน้ำทะเลใส"),
            app.tadtor.video.Sub("s2", 2.0, 1.5, "ไปกันเลย!"),
        ))))
        onUi { ImageComposeScene(1536, 800, Density(1f), coroutineContext = ui) { TadtorTheme(LANG_TH) { VideoEditor(meta, emptyList(), {}, {}) } } }.use { scene ->
            scene.settle(40)
            scene.click(150f, 592f)
            scene.settle(20)
            scene.shot("video-subs")
        }
        // a phone (360 dp wide) held upright: preview on top, timeline below, panels slid up from the bar at the bottom
        onUi { ImageComposeScene(360, 740, Density(1f), coroutineContext = ui) { TadtorTheme(LANG_TH) { VideoEditor(meta, emptyList(), {}, {}) } } }.use { scene ->
            scene.settle(40)
            scene.shot("video-phone")
            scene.click(30f, 715f)
            scene.settle(20)
            scene.shot("video-phone-add")
            scene.click(330f, 715f)
            scene.settle(20)
            scene.shot("video-phone-edit")
            scene.click(330f, 715f)
            scene.click(130f, 590f)
            scene.settle(20)
            scene.shot("video-phone-clip")
            scene.click(294f, 352f)
            scene.settle(20)
            scene.shot("video-phone-tool")
        }
        val empty = app.tadtor.video.createVideoProject("ว่าง", app.tadtor.video.ASPECT_9_16)
        onUi { ImageComposeScene(1536, 800, Density(1f), coroutineContext = ui) { TadtorTheme(LANG_TH) { VideoEditor(empty, emptyList(), {}, {}) } } }.use { scene ->
            scene.settle()
            scene.click(120f, 646f)
            scene.shot("video-empty-add")
            scene.click(1000f, 300f)
            scene.click(150f, 292f)
            scene.shot("video-color-slide")
            scene.drag(262f, 646f, 382f)
            scene.shot("video-slide-stretched")
        }
        Store.deleteProject(empty.id)
        Store.deleteProject(meta.id)
    }
}
