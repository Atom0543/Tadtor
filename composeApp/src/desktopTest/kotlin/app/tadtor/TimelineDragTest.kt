package app.tadtor

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import app.tadtor.video.LOOP_BOUNCE
import app.tadtor.video.StickerShelf
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** Dragging the playhead to the edge keeps the view going; resting on the playhead shows its time. */
class TimelineDragTest {
    private val out = File("build/screens").apply { mkdirs() }
    private var clock = 0L
    private fun ImageComposeScene.frame() { clock += 16_000_000L; render(clock) }
    private fun ImageComposeScene.shot(name: String) = File(out, "$name.png").writeBytes(render(clock).encodeToData(EncodedImageFormat.PNG)!!.bytes)

    @Test
    fun edgeScrollAndTip() {
        val items = listOf(TItem("a", 0.0, 60.0, Color.Blue, "คลิปยาว", 0.0, 0.0))
        val lanes = listOf(TLane(0, "วิดีโอ", 60.dp, items, magnetic = true))
        var head by mutableStateOf(2.0)
        ImageComposeScene(1200, 200, Density(1f)) {
            TadtorTheme(LANG_TH) {
                Timeline(lanes, head, emptySet(), modifier = Modifier.fillMaxSize(), onSeek = { head = it }, onSelect = { _, _ -> }, onMove = { _, _, _, _ -> }, onReorder = { _, _ -> }, onTrim = { _, _, _, _ -> })
            }
        }.use { scene ->
            scene.frame()
            // rest the mouse on the playhead (2 s = x 76 + 120): its time shows after half a second
            scene.sendPointerEvent(PointerEventType.Move, Offset(196f, 100f))
            repeat(45) { Thread.sleep(20); scene.frame() }
            scene.shot("timeline-tip")
            // take the playhead line and pull it to the right edge, then hold it there
            scene.sendPointerEvent(PointerEventType.Press, Offset(196f, 100f))
            scene.sendPointerEvent(PointerEventType.Move, Offset(600f, 100f))
            scene.sendPointerEvent(PointerEventType.Move, Offset(1195f, 100f))
            repeat(60) { Thread.sleep(16); scene.frame() }
            scene.shot("timeline-edge")
            scene.sendPointerEvent(PointerEventType.Release, Offset(1195f, 100f))
            scene.frame()
            // the view is 1124 px at 60 px a second: without scrolling the playhead could not pass ~18.7 s
            assertTrue(head > 20.0, "playhead stopped at $head")
        }
    }

    @Test
    fun wheelScrollsSideways() {
        val items = listOf(TItem("a", 0.0, 60.0, Color.Blue, "คลิปยาว", 0.0, 0.0))
        val lanes = listOf(TLane(0, "วิดีโอ", 60.dp, items, magnetic = true))
        var head by mutableStateOf(0.0)
        ImageComposeScene(1200, 200, Density(1f)) {
            TadtorTheme(LANG_TH) {
                Timeline(lanes, head, emptySet(), modifier = Modifier.fillMaxSize(), onSeek = { head = it }, onSelect = { _, _ -> }, onMove = { _, _, _, _ -> }, onReorder = { _, _ -> }, onTrim = { _, _, _, _ -> })
            }
        }.use { scene ->
            scene.frame()
            repeat(10) { scene.sendPointerEvent(PointerEventType.Scroll, Offset(600f, 100f), scrollDelta = Offset(0f, 1f)); scene.frame() }
            // a click on the ruler's far left now lands well past the start
            scene.sendPointerEvent(PointerEventType.Press, Offset(80f, 10f))
            scene.sendPointerEvent(PointerEventType.Release, Offset(80f, 10f))
            scene.frame()
            assertTrue(head > 5.0, "wheel did not scroll sideways: click landed at $head")
        }
    }

    @Test
    fun settingsAndShelf() {
        ImageComposeScene(900, 1500, Density(1f)) {
            TadtorTheme(LANG_TH) { CompositionLocalProvider(LocalSettings provides Settings()) { SettingsScreen(Settings(), "ffmpeg", {}, {}) } }
        }.use { scene -> repeat(5) { scene.frame() }; scene.shot("settings-keys") }
        kotlinx.coroutines.runBlocking { Stickers.load() }
        ImageComposeScene(420, 700, Density(1f)) { TadtorTheme(LANG_TH) { StickerShelf { _, _ -> } } }.use { scene ->
            repeat(20) { scene.frame() }
            Thread.sleep(500)
            repeat(10) { scene.frame() }
            scene.shot("sticker-shelf")
        }
    }
}
