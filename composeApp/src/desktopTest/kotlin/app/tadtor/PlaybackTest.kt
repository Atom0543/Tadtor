package app.tadtor

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import app.tadtor.video.CLIP_IMAGE
import app.tadtor.video.CLIP_VIDEO
import app.tadtor.video.TR_FADE
import app.tadtor.video.TR_SLIDE_L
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Plays the editor in real time across transitions: both clips show while they cross, and playing goes on past them. */
class PlaybackTest {
    private val out = File("build/screens").apply { mkdirs() }
    private var clock = 0L
    // one thread draws and runs the editor's coroutines, as the window's does: a frame is never freed while it is drawn
    private val ui = java.util.concurrent.Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private fun <T> onUi(f: () -> T): T = runBlocking(ui) { f() }

    /** Lets [ms] of real time pass, drawing as the window would. */
    private fun ImageComposeScene.run(ms: Long) {
        val end = System.nanoTime() + ms * 1_000_000
        while (System.nanoTime() < end) { clock += 16_000_000L; onUi { render(clock) }; Thread.sleep(16) }
    }

    private fun ImageComposeScene.shot(name: String) = File(out, "$name.png").writeBytes(onUi { render(clock) }.encodeToData(EncodedImageFormat.PNG)!!.bytes)

    private fun ImageComposeScene.click(x: Float, y: Float) {
        onUi { sendPointerEvent(PointerEventType.Press, Offset(x, y)); sendPointerEvent(PointerEventType.Release, Offset(x, y)) }
    }

    /**
     * The preview's middle row of pixels, as a fingerprint of what it shows, and how long the draw had to wait for the
     * window's thread (ns): a long wait means playing holds that thread and the window would freeze.
     */
    private fun ImageComposeScene.row(): Pair<IntArray, Long> {
        val asked = System.nanoTime()
        var waited = 0L
        val img = onUi { waited = System.nanoTime() - asked; clock += 16_000_000L; render(clock) }
        val bmp = org.jetbrains.skia.Bitmap.makeFromImage(img)
        return IntArray(100) { bmp.getColor(420 + it * 7, 280) } to waited
    }

    @Test
    fun playsAcrossTransitions() = runBlocking {
        Fonts.install()
        ffmpegExe = assertNotNull(findFfmpeg(""))
        // its colours turn all the time, so every frame looks different
        val video = File(out, "play-clip-hue.mp4")
        if (!video.exists()) assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", "testsrc=size=640x360:rate=30,hue=H=2*PI*t", "-f", "lavfi", "-i", "sine=frequency=440", "-t", "4", "-pix_fmt", "yuv420p", "-shortest", video.path)))
        val pic = File(out, "tr-b.png")
        if (!pic.exists()) assertNull(runFfmpeg(listOf("-f", "lavfi", "-i", "smptebars=size=640x360", "-frames:v", "1", pic.path)))
        val meta = Store.createProject(TYPE_VIDEO, "เล่นข้ามทรานซิชั่น")
        val v = Store.importAsset(meta.id, video.path)
        val p = Store.importAsset(meta.id, pic.path)
        // a picture fading into a video at 1 s, which slides into another part of it at 2 s; 4 s in all
        val doc = VideoDoc(
            fps = 30,
            clips = listOf(
                VClip("p", p, "ภาพ", CLIP_IMAGE, 0.0, 1.5, 3600.0),
                VClip("a", v, "คลิป ก", CLIP_VIDEO, 0.0, 2.0, 4.0, hasAudio = true, trans = TR_FADE, transDur = .5),
                VClip("b", v, "คลิป ข", CLIP_VIDEO, 2.0, 4.0, 4.0, hasAudio = true, trans = TR_SLIDE_L, transDur = 1.0),
            ),
        )
        Store.writeProjectFile(meta, VIDEO_DOC, json.encodeToString(doc))
        onUi { ImageComposeScene(1536, 800, Density(1f), coroutineContext = ui) { TadtorTheme(LANG_TH) { VideoEditor(meta, emptyList(), {}, {}) } } }.use { scene ->
            scene.run(2500)
            scene.shot("play-0-still")
            scene.click(1241f, 527f)
            // sample the picture over and over while it plays through both transitions. It waits for the sound to start
            // (how long depends on the machine), so counting starts when the still picture first gives way
            val seen = mutableListOf<IntArray>()
            var longestWait = 0L
            val began = System.nanoTime()
            var still: IntArray? = null
            var moving = 0L
            var shotTaken = false
            while (System.nanoTime() - began < 8_000_000_000L && (moving == 0L || System.nanoTime() - moving < 2_400_000_000L)) {
                val (r, waited) = scene.row()
                longestWait = maxOf(longestWait, waited)
                if (still == null) still = r
                if (moving == 0L && !r.contentEquals(still)) moving = System.nanoTime()
                if (moving != 0L) seen += r
                if (!shotTaken && moving != 0L && System.nanoTime() - moving > 1_200_000_000L) { scene.shot("play-in-slide"); shotTaken = true }
                Thread.sleep(50)
            }
            val changes = seen.zipWithNext().count { (x, y) -> !x.contentEquals(y) }
            assertTrue(seen.size >= 5 && changes == seen.size - 1, "the video stood still: $changes changes in ${seen.size} samples")
            assertTrue(longestWait < 100_000_000L, "playing held the window's thread for ${longestWait / 1_000_000} ms")
            // let it play out, start again from the top, pause in the middle of the slide (about 2.5 s, after the wait for the sound): both clips stay on screen
            // played to the end once the picture holds still (when depends on how long the sound took to start)
            var last = scene.row().first
            val ending = System.nanoTime()
            while (System.nanoTime() - ending < 6_000_000_000L) {
                scene.run(300)
                val now = scene.row().first
                if (now.contentEquals(last)) break
                last = now
            }
            scene.click(1241f, 527f)
            scene.run(3200)
            scene.click(1241f, 527f)
            // paused: the picture stays exactly as it stopped, not swapped for a new decode of about the same frame
            scene.run(100)
            val stopped = scene.row().first
            scene.run(1500)
            assertTrue(stopped.contentEquals(scene.row().first), "the picture changed after pausing")
            scene.shot("play-paused-in-slide")
            // play on, and jump back into the slide while it plays (2.2 s on the ruler)
            scene.click(1241f, 527f)
            scene.run(200)
            scene.click(76f + 2.2f * 60f, 560f)
            scene.run(400)
            scene.shot("play-jumped-into-slide")
            // stopped, so its readers let go of the project's files
            scene.click(1241f, 527f)
            scene.run(800)
        }
        // the editor's readers end with it; ffmpeg may take a moment to let go of the files
        val closed = System.nanoTime()
        var gone = false
        while (!gone && System.nanoTime() - closed < 8_000_000_000L) { gone = runCatching { Store.deleteProject(meta.id) }.isSuccess; if (!gone) Thread.sleep(200) }
        println("deleted: $gone after ${(System.nanoTime() - closed) / 1_000_000} ms")
        assertTrue(gone, "the project's files stayed in use")
    }
}
