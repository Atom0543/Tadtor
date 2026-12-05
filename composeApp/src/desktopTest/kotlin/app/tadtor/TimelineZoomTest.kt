package app.tadtor

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import kotlin.test.Test

/** Ctrl+wheel zooms the timeline; all the way out (and back in) must keep drawing. */
class TimelineZoomTest {
    @Test
    fun zoomOutAndIn() {
        val items = listOf(TItem("a", 0.0, 4.0, Color.Blue, "คลิป", 0.0, 0.0), TItem("b", 4.0, 0.3, Color.Red, "สั้น", 0.0, 3600.0))
        val lanes = listOf(TLane(0, "วิดีโอ", 60.dp, items, magnetic = true, onAdd = {}), TLane(1, "เสียง", 48.dp, listOf(TItem("c", 1.0, 2.0, Color.Green, "เสียง", 1.0, 3600.0))))
        ImageComposeScene(1200, 300, Density(1f)) {
            TadtorTheme(LANG_TH) { Timeline(lanes, 1.0, setOf("a"), modifier = Modifier.fillMaxSize(), onSeek = {}, onSelect = { _, _ -> }, onMove = { _, _, _, _ -> }, onReorder = { _, _ -> }, onTrim = { _, _, _, _ -> }) }
        }.use { scene ->
            var t = 0L
            scene.render(t)
            for (dir in listOf(1f, -1f)) repeat(40) {
                scene.sendPointerEvent(PointerEventType.Scroll, Offset(600f, 120f), scrollDelta = Offset(0f, dir), keyboardModifiers = PointerKeyboardModifiers(isCtrlPressed = true))
                t += 16_000_000L
                scene.render(t)
            }
        }
    }
}
