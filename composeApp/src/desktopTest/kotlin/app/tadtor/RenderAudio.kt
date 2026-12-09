package app.tadtor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import app.tadtor.audio.AUDIO_ADVANCED
import app.tadtor.audio.AUDIO_SIMPLE
import app.tadtor.audio.AudioClip
import app.tadtor.audio.AudioDoc
import app.tadtor.audio.AudioEditor
import app.tadtor.audio.NewAudioDialog
import app.tadtor.audio.createSimpleAudio
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Renders the audio editors at phone size (360 dp wide, as on the test phone) and at window size, and works them with a finger and a mouse. */
class RenderAudio {
    private val out = File("build/screens").apply { mkdirs() }
    private var clock = 0L
    private val ui = java.util.concurrent.Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private fun <T> onUi(f: () -> T): T = runBlocking(ui) { f() }

    private fun ImageComposeScene.settle(frames: Int = 40) {
        repeat(frames) { onUi { render(clock) }; clock += 50_000_000L; Thread.sleep(40) }
    }

    private fun ImageComposeScene.shot(name: String) = File(out, "$name.png").writeBytes(onUi { render(clock) }.encodeToData(EncodedImageFormat.PNG)!!.bytes)

    private fun ImageComposeScene.tap(x: Float, y: Float, touch: Boolean = true) {
        val type = if (touch) PointerType.Touch else PointerType.Mouse
        onUi { sendPointerEvent(PointerEventType.Press, Offset(x, y), type = type); sendPointerEvent(PointerEventType.Release, Offset(x, y), type = type) }
        settle(10)
    }

    private fun ImageComposeScene.drag(x0: Float, y: Float, x1: Float, touch: Boolean = true) {
        val type = if (touch) PointerType.Touch else PointerType.Mouse
        onUi { sendPointerEvent(PointerEventType.Press, Offset(x0, y), type = type) }
        for (i in 1..12) { onUi { sendPointerEvent(PointerEventType.Move, Offset(x0 + (x1 - x0) * i / 12, y), type = type) }; settle(1) }
        onUi { sendPointerEvent(PointerEventType.Release, Offset(x1, y), type = type) }
        settle(10)
    }

    /** Three minutes of a tone that swells and fades, so the waveform has a shape. */
    private fun song(): String = runBlocking {
        ffmpegExe = assertNotNull(findFfmpeg(""))
        val f = File(System.getenv("APPDATA"), "fixtures/render-song.mp3").apply { parentFile.mkdirs() }
        if (!f.exists()) {
            val src = "aevalsrc=exprs='0.8*sin(2*PI*220*t)*(0.15+0.85*abs(sin(2*PI*t*0.021)))*(0.6+0.4*abs(sin(2*PI*t*0.7)))':s=44100:d=180"
            assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", src, "-c:a", "libmp3lame", "-q:a", "4", "-metadata", "title=เพลงทดสอบ", "-metadata", "artist=ศิลปิน", f.path)))
        }
        f.path
    }

    private fun saved(meta: ProjectMeta) = json.decodeFromString<AudioDoc>(assertNotNull(Store.readProjectFile(meta.id, "audio.json")))

    // a phone 360 dp wide, drawn at 2.5 pixels a dp
    private val phoneW = 900
    private val phoneH = 1950
    private val dp = 2.5f

    @Test
    fun chooser() = runBlocking {
        Fonts.install()
        onUi { ImageComposeScene(phoneW, phoneH, Density(dp), coroutineContext = ui) { TadtorTheme(LANG_TH) { Box(Modifier.fillMaxSize().background(Palette.ground)) { NewAudioDialog({}, {}, {}) } } } }.use { scene ->
            scene.settle(20)
            scene.shot("audio-chooser-phone")
        }
    }

    @Test
    fun simple() = runBlocking {
        Fonts.install()
        val path = song()
        val meta = createSimpleAudio("เพลงทดสอบ")
        onUi { ImageComposeScene(phoneW, phoneH, Density(dp), coroutineContext = ui) { TadtorTheme(LANG_TH) { AudioEditor(meta, listOf(path), {}, {}) } } }.use { scene ->
            scene.settle(80)
            var d = saved(meta)
            assertEquals(AUDIO_SIMPLE, d.mode)
            assertEquals(1, d.clips.size)
            assertEquals(180.0, d.clips[0].srcLen, .1)
            assertEquals("เพลงทดสอบ", d.title)
            scene.shot("audio-simple-phone")
            // the whole song spans x 75..825 (14 dp in from each side of a 328 dp box): the end handle dragged to x 600 ends it at 126 s
            scene.drag(825f, 540f, 600f)
            d = saved(meta)
            assertEquals(126.0, d.clips[0].outS, 1.0)
            assertEquals(0.0, d.clips[0].inS, 1e-9)
            scene.shot("audio-simple-end-dragged")
            // the start chip, then +1 s twice
            scene.tap(240f, 880f)
            scene.tap(765f, 1333f)
            scene.tap(765f, 1333f)
            assertEquals(2.0, saved(meta).clips[0].inS, 1e-6)
            // the close-up: the middle line dragged 100 px right moves the start on by 100 / (820 / 12) s
            scene.drag(450f, 1100f, 550f)
            assertEquals(2.0 + 100 / (820 / 12.0), saved(meta).clips[0].inS, .05)
            // a tap on the song moves the playhead (72 s here), and the big button puts the start there
            scene.tap(375f, 400f)
            scene.tap(450f, 1470f)
            assertEquals(72.0, saved(meta).clips[0].inS, .5)
            scene.shot("audio-simple-start-set")
            // a two-second fade in, then undone
            scene.tap(347f, 1920f)
            assertEquals(2.0, saved(meta).clips[0].fadeIn, 1e-9)
            scene.tap(412f, 65f)
            assertEquals(0.0, saved(meta).clips[0].fadeIn, 1e-9)
            assertEquals(72.0, saved(meta).clips[0].inS, .5)
        }
        // the same project at window size
        onUi { ImageComposeScene(1280, 820, Density(1f), coroutineContext = ui) { TadtorTheme(LANG_TH) { AudioEditor(meta, emptyList(), {}, {}) } } }.use { scene ->
            scene.settle(40)
            scene.shot("audio-simple-desktop")
        }
    }

    @Test
    fun advanced() = runBlocking {
        Fonts.install()
        val path = song()
        val meta = Store.createProject(TYPE_AUDIO, "เสียงละเอียด")
        val src = Store.importAsset(meta.id, path)
        val doc = AudioDoc(listOf(AudioClip("a", src, "เพลงทดสอบ", 0.0, 180.0, 180.0, 0.0), AudioClip("b", src, "ท่อนสอง", 30.0, 60.0, 180.0, 20.0, lane = 1)), "เพลงทดสอบ", mode = AUDIO_ADVANCED)
        Store.writeProjectFile(meta, "audio.json", json.encodeToString(doc))
        onUi { ImageComposeScene(phoneW, phoneH, Density(dp), coroutineContext = ui) { TadtorTheme(LANG_TH) { AudioEditor(meta, emptyList(), {}, {}) } } }.use { scene ->
            scene.settle(60)
            scene.shot("audio-advanced-phone")
            // the whole 3 minutes fit the 710 px beside the row names: the ruler at 30 s, then the second clip (20..50 s) picked
            val pps = 710 * .95 / 180
            scene.tap(190 + (30 * pps).toFloat(), 390f)
            scene.tap(190 + (45 * pps).toFloat() + 10, 715f)
            scene.shot("audio-advanced-phone-selected")
            // "cut before": the clip now starts at the playhead (30 s), 10 s further into its sound
            scene.tap(240f, 1615f)
            val b = saved(meta).clips.first { it.id == "b" }
            assertEquals(30.0, b.at, .2)
            assertEquals(40.0, b.inS, .2)
            assertEquals(50.0, b.end, 1e-6)
            // zoom in twice around the playhead, then fit all again
            scene.tap(448f, 302f)
            scene.tap(448f, 302f)
            scene.shot("audio-advanced-phone-zoomed")
            scene.tap(535f, 302f)
            // the tags, in a box of their own on a phone
            scene.tap(835f, 1095f)
            scene.tap(745f, 1875f)
            scene.shot("audio-advanced-phone-tags")
        }
        onUi { ImageComposeScene(1280, 820, Density(1f), coroutineContext = ui) { TadtorTheme(LANG_TH) { AudioEditor(meta, emptyList(), {}, {}) } } }.use { scene ->
            scene.settle(40)
            scene.shot("audio-advanced-desktop")
        }

    }
}
