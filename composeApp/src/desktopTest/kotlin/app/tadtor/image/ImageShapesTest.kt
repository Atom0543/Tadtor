package app.tadtor.image

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import app.tadtor.LANG_TH
import app.tadtor.TadtorTheme
import app.tadtor.json
import app.tadtor.video.previewPlace
import kotlinx.serialization.decodeFromString
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Shapes, groups and the canvas view of the image editor. */
class ImageShapesTest {
    @Test
    fun projectFromBeforeShapesStillOpens() {
        // a layer as 0.2.26 saved it: none of the shape or group keys
        val old = """{"width":640,"height":480,"background":4294967295,"layers":[{"id":"a","name":"รูป","src":"x.png","x":320.0,"y":240.0,"w":100.0,"h":80.0,"rotation":0.0,"opacity":1.0,"flipH":false,"flipV":false,"visible":true,"lockRatio":true,"cropL":0.0,"cropT":0.0,"cropR":1.0,"cropB":1.0}]}"""
        val d = json.decodeFromString<ImageDoc>(old)
        val l = d.layers.single()
        assertEquals(KIND_PICTURE, l.kind)
        assertEquals("", l.gid)
        assertEquals("x.png", l.src)
    }

    @Test
    fun shapesExportAsDrawn() {
        val doc = ImageDoc(
            200, 100, 0,
            listOf(
                Layer("r", "r", "", 50f, 50f, 60f, 60f, kind = KIND_SHAPE, shape = SHAPE_RECT, fill = 0xFFFF0000),
                Layer("c", "c", "", 150f, 50f, 60f, 60f, kind = KIND_SHAPE, shape = SHAPE_CIRCLE, fill = 0xFF0000FF),
                Layer("o", "o", "", 100f, 90f, 40f, 10f, kind = KIND_SHAPE, shape = SHAPE_RECT, fill = 0L, stroke = 0xFF00FF00, strokeWidth = 2f),
            ),
        )
        val out = renderDoc(doc, emptyMap(), 1f)
        fun at(x: Int, y: Int): Int { val px = IntArray(1); out.readPixels(px, startX = x, startY = y, width = 1, height = 1); return px[0] }
        assertEquals(0xFFFF0000.toInt(), at(50, 50), "inside the red square")
        assertEquals(0xFFFF0000.toInt(), at(22, 22), "a square fills its corners")
        assertEquals(0xFF0000FF.toInt(), at(150, 50), "inside the blue circle")
        assertEquals(0, at(123, 23) ushr 24, "a circle leaves its box's corners clear")
        assertEquals(0, at(100, 90) ushr 24, "an outline with no fill is clear inside")
        assertEquals(0xFF00FF00.toInt(), at(100, 85), "the outline itself is drawn")
    }

    @Test
    fun groupsStayTogether() {
        val d = ImageDoc(
            100, 100, 0,
            listOf(Layer("a", "a", "", 10f, 10f, 5f, 5f), Layer("b", "b", "", 20f, 20f, 5f, 5f), Layer("c", "c", "", 30f, 30f, 5f, 5f)),
        )
        val g = d.group(setOf("a", "c"), "g")
        assertEquals(listOf("b", "a", "c"), g.layers.map { it.id }, "members sit together where the top one was")
        assertEquals(setOf("a", "c"), g.unitOf(g.layers[1]))
        assertEquals(setOf("b"), g.unitOf(g.layers[0]))
        assertTrue(g.ungroup(setOf("a")).layers.all { it.gid.isEmpty() })
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun wheelScrollsCtrlZoomsAndBoxPicksAGroupThatMovesTogether() {
        var doc by mutableStateOf(
            ImageDoc(
                1000, 600, 0xFFFFFFFF,
                listOf(
                    Layer("a", "a", "", 200f, 200f, 100f, 100f, kind = KIND_SHAPE, gid = "g"),
                    Layer("b", "b", "", 400f, 200f, 100f, 100f, kind = KIND_SHAPE, gid = "g"),
                    Layer("c", "c", "", 800f, 450f, 100f, 100f, kind = KIND_SHAPE),
                ),
            ),
        )
        var selected by mutableStateOf(emptySet<String>())
        var zoom by mutableStateOf(1f)
        var pan by mutableStateOf(Offset.Zero)
        val w = 900f
        val h = 600f
        ImageComposeScene(w.toInt(), h.toInt(), Density(1f)) {
            TadtorTheme(LANG_TH) {
                CanvasArea(
                    doc, emptyMap(), selected, zoom, pan, false, false, Modifier.fillMaxSize(),
                    onSelect = { selected = it }, onView = { z, p -> zoom = z; pan = p }, onPreview = { doc = it }, onCommit = {},
                )
            }
        }.use { scene ->
            var clock = 0L
            fun frame() { clock += 16_000_000L; scene.render(clock) }
            frame()
            fun screen(x: Float, y: Float): Offset { val (s, o) = previewPlace(w, h, 1000, 600, zoom, pan); return o + Offset(x, y) * s }

            // a plain wheel does not zoom
            scene.sendPointerEvent(PointerEventType.Scroll, Offset(450f, 300f), scrollDelta = Offset(0f, -1f)); frame()
            assertEquals(1f, zoom)
            // Ctrl+wheel zooms about the pointer
            val at = Offset(300f, 250f)
            val (s0, o0) = previewPlace(w, h, 1000, 600, zoom, pan)
            val spot = (at - o0) / s0
            val ctrl = PointerKeyboardModifiers(isCtrlPressed = true)
            repeat(5) { scene.sendPointerEvent(PointerEventType.Scroll, at, scrollDelta = Offset(0f, -1f), keyboardModifiers = ctrl); frame() }
            assertTrue(zoom > 1.8f, "zoomed only to $zoom")
            val (s1, o1) = previewPlace(w, h, 1000, 600, zoom, pan)
            assertTrue((o1 + spot * s1 - at).getDistance() < 1f, "the spot under the pointer moved")
            // now the wheel scrolls the view down
            val y0 = pan.y
            scene.sendPointerEvent(PointerEventType.Scroll, at, scrollDelta = Offset(0f, 1f)); frame()
            assertTrue(pan.y < y0, "the wheel did not scroll (${pan.y} vs $y0)")
            scene.sendPointerEvent(PointerEventType.Press, Offset(450f, 300f)); frame()
            scene.sendPointerEvent(PointerEventType.Release, Offset(450f, 300f)); frame()

            // back to fit, then drag a box on empty canvas over "a" only: the whole group comes with it
            zoom = 1f; pan = Offset.Zero; selected = emptySet(); frame()
            val from = screen(120f, 120f)
            val to = screen(230f, 260f)
            scene.sendPointerEvent(PointerEventType.Press, from); frame()
            scene.sendPointerEvent(PointerEventType.Move, (from + to) / 2f); frame()
            scene.sendPointerEvent(PointerEventType.Move, to); frame()
            scene.sendPointerEvent(PointerEventType.Release, to); frame()
            assertEquals(setOf("a", "b"), selected)

            // dragging "b" moves both by the same amount and leaves "c" alone
            val grab = screen(400f, 200f)
            val (s, _) = previewPlace(w, h, 1000, 600, zoom, pan)
            scene.sendPointerEvent(PointerEventType.Press, grab); frame()
            scene.sendPointerEvent(PointerEventType.Move, grab + Offset(10f, 10f)); frame()
            scene.sendPointerEvent(PointerEventType.Move, grab + Offset(50f, 30f)); frame()
            scene.sendPointerEvent(PointerEventType.Release, grab + Offset(50f, 30f)); frame()
            val a = doc.layers.first { it.id == "a" }
            val b = doc.layers.first { it.id == "b" }
            assertTrue(abs(a.x - (200f + 50f / s)) < .5f && abs(b.x - (400f + 50f / s)) < .5f, "a=${a.x} b=${b.x}")
            assertEquals(450f, doc.layers.first { it.id == "c" }.y)

            // a click on a member of the picked group picks that member alone
            scene.sendPointerEvent(PointerEventType.Press, screen(a.x, a.y)); frame()
            scene.sendPointerEvent(PointerEventType.Release, screen(a.x, a.y)); frame()
            assertEquals(setOf("a"), selected)
        }
    }

    @Test
    fun penLinesAndTextWithShadowExport() {
        val words = app.tadtor.OverlayArt()
        val spec = app.tadtor.TextSpec("Hello", size = 40f, color = 0xFF000000)
        val img = words.text(spec)!!
        val doc = ImageDoc(
            300, 200, 0,
            listOf(
                inkLayer("i", "i", listOf(Offset(20f, 20f), Offset(120f, 20f)), 0xFF0000FF, 6f),
                Layer("t", "t", "", 150f, 120f, img.width.toFloat(), img.height.toFloat(), kind = KIND_TEXT, text = spec, shadow = 0xFFFF0000, shadowX = 4f, shadowY = 4f),
            ),
        )
        val out = renderDoc(doc, emptyMap(), 1f) { words.text(it) }
        val px = IntArray(300 * 200)
        out.readPixels(px)
        assertEquals(0xFF0000FF.toInt(), px[20 * 300 + 70], "the pen line runs through its points")
        assertEquals(0, px[40 * 300 + 70] ushr 24, "and nowhere else")
        assertTrue(px.count { it == 0xFF000000.toInt() } > 20, "the words are drawn")
        assertTrue(px.count { it == 0xFFFF0000.toInt() } > 20, "and their red shadow")
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun toolsDrawInsteadOfPicking() {
        val doc = ImageDoc(1000, 600, 0xFFFFFFFF)
        var pen by mutableStateOf(Pen(tool = TOOL_PEN))
        val made = mutableListOf<Pair<Int, List<Offset>>>()
        ImageComposeScene(900, 600, Density(1f)) {
            TadtorTheme(LANG_TH) {
                CanvasArea(
                    doc, emptyMap(), emptySet(), 1f, Offset.Zero, false, false, Modifier.fillMaxSize(),
                    onSelect = {}, onView = { _, _ -> }, onPreview = {}, onCommit = {}, pen = pen, onMake = { t, p -> made += t to p },
                )
            }
        }.use { scene ->
            var clock = 0L
            fun frame() { clock += 16_000_000L; scene.render(clock) }
            frame()
            fun drag(at: List<Offset>) {
                scene.sendPointerEvent(PointerEventType.Press, at.first()); frame()
                for (p in at.drop(1)) { scene.sendPointerEvent(PointerEventType.Move, p); frame() }
                scene.sendPointerEvent(PointerEventType.Release, at.last()); frame()
            }
            drag(listOf(Offset(200f, 200f), Offset(240f, 220f), Offset(280f, 260f), Offset(320f, 240f)))
            assertEquals(TOOL_PEN, made.last().first)
            assertEquals(4, made.last().second.size, "the pen keeps every point")
            pen = Pen(tool = TOOL_LINE); frame()
            drag(listOf(Offset(200f, 300f), Offset(300f, 310f), Offset(400f, 300f)))
            assertEquals(TOOL_LINE, made.last().first)
            assertEquals(2, made.last().second.size, "a line is its two ends")
            val (s, o) = previewPlace(900f, 600f, 1000, 600, 1f, Offset.Zero)
            assertTrue((made.last().second[1] - (Offset(400f, 300f) - o) / s).getDistance() < .5f)
            pen = Pen(tool = TOOL_TEXT); frame()
            drag(listOf(Offset(450f, 300f)))
            assertEquals(TOOL_TEXT, made.last().first)
        }
    }

    @Test
    fun layersHoldManyThingsAndHideOrLockTogether() {
        // a doc from before layers: everything lands in one layer, in the order it had
        val old = ImageDoc(100, 100, 0, listOf(Layer("a", "a", "", 50f, 50f, 100f, 100f, kind = KIND_SHAPE, fill = 0xFFFF0000), Layer("b", "b", "", 50f, 50f, 20f, 20f, kind = KIND_SHAPE, fill = 0xFF00FF00)))
        val one = old.tidy("เลเยอร์ 1")
        assertEquals(listOf("เลเยอร์ 1"), one.sheets.map { it.name })
        assertEquals(listOf("a", "b"), one.layers.map { it.id })
        assertTrue(one.layers.all { it.sheet == one.sheets[0].id })
        // a second layer under the first: its things draw first, whatever order they were added in
        val two = one.copy(sheets = listOf(Sheet("under", "ล่าง")) + one.sheets, layers = one.layers + Layer("c", "c", "", 50f, 50f, 100f, 100f, kind = KIND_SHAPE, fill = 0xFF0000FF, sheet = "under")).tidy()
        assertEquals(listOf("c", "a", "b"), two.layers.map { it.id })
        val px = IntArray(100 * 100)
        renderDoc(two, emptyMap(), 1f).readPixels(px)
        assertEquals(0xFFFF0000.toInt(), px[5 * 100 + 5], "the top layer covers the one under it")
        // hiding the top layer hides both its things and shows the layer under
        val hidden = two.copy(sheets = two.sheets.map { if (it.id == "under") it else it.copy(visible = false) })
        renderDoc(hidden, emptyMap(), 1f).readPixels(px)
        assertEquals(0xFF0000FF.toInt(), px[50 * 100 + 50])
        assertTrue(!hidden.shown(hidden.layers.first { it.id == "b" }))
        // a locked layer can't be clicked, a hidden one neither
        val locked = two.copy(sheets = two.sheets.map { it.copy(locked = it.id == "under") })
        assertTrue(!locked.editable(locked.layers.first { it.id == "c" }))
        assertTrue(locked.editable(locked.layers.first { it.id == "a" }))
        // grouping across layers puts the group in the topmost member's layer
        val g = two.group(setOf("c", "b"), "g").tidy()
        assertTrue(g.layers.filter { it.gid == "g" }.all { it.sheet == one.sheets[0].id })
        // and the layers survive saving
        val back = app.tadtor.json.decodeFromString(ImageDoc.serializer(), app.tadtor.json.encodeToString(ImageDoc.serializer(), hidden))
        assertEquals(hidden, back)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun aLineIsTwoEndsThatDragOnTheirOwn() {
        val line = lineLayer("l", "เส้น", Offset(100f, 300f), Offset(500f, 300f), 0xFFFF0000, 10f)
        assertEquals(400f, line.w, .01f)
        assertEquals(10f, line.h, .01f, "its box is as tall as it is thick")
        val doc = ImageDoc(1000, 600, 0xFFFFFFFF, listOf(line)).tidy()
        // it draws as a real line of that width, round at the ends
        val px = IntArray(1000 * 600)
        renderDoc(doc, emptyMap(), 1f).readPixels(px)
        assertEquals(0xFFFF0000.toInt(), px[300 * 1000 + 300])
        assertEquals(0xFFFF0000.toInt(), px[304 * 1000 + 300])
        assertEquals(0xFFFFFFFF.toInt(), px[310 * 1000 + 300])
        var shown: ImageDoc? = null
        ImageComposeScene(900, 600, Density(1f)) {
            TadtorTheme(LANG_TH) {
                CanvasArea(doc, emptyMap(), setOf("l"), 1f, Offset.Zero, false, false, Modifier.fillMaxSize(), onSelect = {}, onView = { _, _ -> }, onPreview = { shown = it }, onCommit = {})
            }
        }.use { scene ->
            var clock = 0L
            fun frame() { clock += 16_000_000L; scene.render(clock) }
            frame()
            val (s, o) = previewPlace(900f, 600f, 1000, 600, 1f, Offset.Zero)
            fun at(p: Offset) = o + p * s
            // drag the right end down: the left end stays where it was
            scene.sendPointerEvent(PointerEventType.Press, at(Offset(500f, 300f))); frame()
            scene.sendPointerEvent(PointerEventType.Move, at(Offset(500f, 400f))); frame()
            scene.sendPointerEvent(PointerEventType.Move, at(Offset(500f, 500f))); frame()
            scene.sendPointerEvent(PointerEventType.Release, at(Offset(500f, 500f))); frame()
            val moved = shown!!.layers.single()
            val (a, b) = lineEnds(moved)
            val ends = listOf(a, b)
            assertTrue(ends.any { (it - Offset(100f, 300f)).getDistance() < 2f }, "one end stays: $ends")
            assertTrue(ends.any { (it - Offset(500f, 500f)).getDistance() < 2f }, "the other follows: $ends")
            assertEquals(10f, moved.strokeWidth, .01f, "and it keeps its width")
        }
    }

    @Test
    fun aShapeStretchesBySideOrCorner() {
        // a 200 x 100 box at (500, 300): sides at x 400..600, y 250..350
        val box = Layer("r", "สี่เหลี่ยม", "", 500f, 300f, 200f, 100f, kind = KIND_SHAPE, shape = SHAPE_RECT, lockRatio = false)
        val doc = ImageDoc(1000, 600, 0xFFFFFFFF, listOf(box)).tidy()
        fun drag(from: Offset, to: Offset): Layer {
            var shown: ImageDoc? = null
            ImageComposeScene(900, 600, Density(1f)) {
                TadtorTheme(LANG_TH) {
                    CanvasArea(doc, emptyMap(), setOf("r"), 1f, Offset.Zero, false, false, Modifier.fillMaxSize(), onSelect = {}, onView = { _, _ -> }, onPreview = { shown = it }, onCommit = {})
                }
            }.use { scene ->
                var clock = 0L
                fun frame() { clock += 16_000_000L; scene.render(clock) }
                frame()
                val (s, o) = previewPlace(900f, 600f, 1000, 600, 1f, Offset.Zero)
                fun at(p: Offset) = o + p * s
                scene.sendPointerEvent(PointerEventType.Press, at(from)); frame()
                scene.sendPointerEvent(PointerEventType.Move, at((from + to) / 2f)); frame()
                scene.sendPointerEvent(PointerEventType.Move, at(to)); frame()
                scene.sendPointerEvent(PointerEventType.Release, at(to)); frame()
            }
            return shown!!.layers.single()
        }
        // the right side handle: only the width grows, the left side stays
        val wide = drag(Offset(600f, 300f), Offset(800f, 300f))
        assertEquals(400f, wide.w, 1f)
        assertEquals(100f, wide.h, .01f)
        assertEquals(400f, wide.x - wide.w / 2f, 1f)
        // the bottom side handle: only the height grows, the top stays
        val tall = drag(Offset(500f, 350f), Offset(500f, 450f))
        assertEquals(200f, tall.w, .01f)
        assertEquals(200f, tall.h, 1f)
        assertEquals(250f, tall.y - tall.h / 2f, 1f)
        // a corner stretches freely, not to the old proportions
        val free = drag(Offset(600f, 350f), Offset(700f, 550f))
        assertEquals(300f, free.w, 1f)
        assertEquals(300f, free.h, 1f)
    }
}
