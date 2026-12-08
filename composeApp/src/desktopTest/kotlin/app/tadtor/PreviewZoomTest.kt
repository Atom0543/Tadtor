package app.tadtor

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import app.tadtor.video.CLIP_COLOR
import app.tadtor.video.VClip
import app.tadtor.video.VideoDoc
import app.tadtor.video.VideoPreview
import app.tadtor.video.ZOOM_MAX
import app.tadtor.video.previewPlace
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The wheel zooms the preview about the pointer, a drag on the empty frame moves it, and it never leaves the view. */
class PreviewZoomTest {
    @Test
    fun wheelZoomsAndDragMoves() {
        val doc = VideoDoc(clips = listOf(VClip("c", "", "สี", CLIP_COLOR, 0.0, 3.0, 3600.0, color = 0xFF3366CC)))
        val (cw, ch) = doc.canvas
        val w = 800f
        val h = 500f
        var zoom by mutableStateOf(1f)
        var pan by mutableStateOf(Offset.Zero)
        ImageComposeScene(w.toInt(), h.toInt(), Density(1f)) {
            TadtorTheme(LANG_TH) {
                VideoPreview(
                    doc, 1.0, null, null, emptyMap(), OverlayArt(), emptySet(), null, zoom, pan, Modifier.fillMaxSize(),
                    onSelect = { _, _ -> }, onView = { z, p -> zoom = z; pan = p }, onPreview = {}, onCommit = {},
                )
            }
        }.use { scene ->
            var clock = 0L
            fun frame() { clock += 16_000_000L; scene.render(clock) }
            frame()
            // the part of the frame under the pointer stays under it while zooming in
            val at = Offset(300f, 200f)
            val (s0, o0) = previewPlace(w, h, cw, ch, zoom, pan)
            val spot = (at - o0) / s0
            repeat(6) { scene.sendPointerEvent(PointerEventType.Scroll, at, scrollDelta = Offset(0f, -1f)); frame() }
            assertTrue(zoom > 2f, "zoomed only to $zoom")
            val (s1, o1) = previewPlace(w, h, cw, ch, zoom, pan)
            val back = o1 + spot * s1
            assertTrue((back - at).getDistance() < 1f, "the spot under the pointer moved to $back")
            File("build/screens").mkdirs()
            File("build/screens/preview-zoomed.png").writeBytes(scene.render(clock).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            // a drag moves the view by as much, and a long one stops where the frame's edge reaches the view's
            val p0 = pan
            scene.sendPointerEvent(PointerEventType.Press, Offset(400f, 250f))
            scene.sendPointerEvent(PointerEventType.Move, Offset(430f, 270f)); frame()
            assertTrue(abs(pan.x - p0.x - 30f) < .5f && abs(pan.y - p0.y - 20f) < .5f, "moved by ${pan - p0}")
            scene.sendPointerEvent(PointerEventType.Move, Offset(5000f, 270f)); frame()
            scene.sendPointerEvent(PointerEventType.Release, Offset(5000f, 270f)); frame()
            val (s2, o2) = previewPlace(w, h, cw, ch, zoom, pan)
            assertEquals(24f, o2.x, .5f, "the frame's left edge should stop 24 px in")
            assertTrue(o2.x + cw * s2 > w, "the frame no longer covers the view")
            // all the way in stops at the most
            repeat(40) { scene.sendPointerEvent(PointerEventType.Scroll, at, scrollDelta = Offset(0f, -1f)); frame() }
            assertEquals(ZOOM_MAX, zoom)
        }
    }
}
