package app.tadtor.image

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import app.tadtor.BackBar
import app.tadtor.Palette
import app.tadtor.ProjectMeta
import app.tadtor.TYPE_IMAGE
import app.tadtor.renderScreen
import app.tadtor.samplePicture
import app.tadtor.toImageBitmap
import org.jetbrains.skia.Color
import org.jetbrains.skia.EncodedImageFormat
import kotlin.test.Test
import kotlin.test.assertEquals

class RenderImageEditor {
    private val bg = samplePicture(1600, 900).toImageBitmap()!!
    private val photo = samplePicture(800, 1000, Color.makeRGB(250, 200, 90), Color.makeRGB(60, 160, 120), EncodedImageFormat.PNG).toImageBitmap()!!
    private val images = mapOf("bg" to bg, "photo" to photo)
    private val doc = ImageDoc(
        1280, 720, 0xFFFFFFFF,
        listOf(
            Layer("1", "พื้นหลังทะเล", "bg", 640f, 360f, 1280f, 720f),
            Layer("2", "รูปน้องแมว", "photo", 880f, 380f, 320f, 400f, rotation = 12f),
            Layer("3", "ป้าย", "", 300f, 560f, 420f, 140f, kind = KIND_SHAPE, shape = SHAPE_BANNER, fill = 0xFFFFD45E, gid = "g"),
            Layer("4", "ดาว", "", 300f, 560f, 90f, 90f, kind = KIND_SHAPE, shape = SHAPE_STAR, fill = 0xFFFF7A8A, stroke = 0xFF111111, strokeWidth = 4f, gid = "g"),
            Layer("5", "คำพูด", "", 1100f, 140f, 220f, 180f, kind = KIND_SHAPE, shape = SHAPE_BUBBLE, fill = 0xFFFFFFFF, stroke = 0xFF111111, strokeWidth = 5f),
        ),
    ).tidy()

    @Test
    fun renderEditor() {
        renderScreen("image-editor") {
            Column(Modifier.fillMaxSize().background(Palette.ground)) {
                BackBar("ปกคลิป YouTube ตอนที่ 12", {}, dot = Palette.image)
                Row(Modifier.fillMaxSize()) {
                    LayersPanel(doc, images, setOf("2"), doc.sheets.last().id, {}, {}, {})
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.line))
                    CanvasArea(doc, images, setOf("2"), 1f, Offset.Zero, false, false, Modifier.weight(1f), {}, { _, _ -> }, {}, {})
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.line))
                    PropertiesPanel(doc, listOf(doc.layers[1]), {}, { _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}, {}, {}, {}, {})
                }
            }
        }
        // shapes on the left, a group picked, zoomed in, a shape's settings on the right
        renderScreen("image-editor-shapes") {
            Column(Modifier.fillMaxSize().background(Palette.ground)) {
                BackBar("ปกคลิป YouTube ตอนที่ 12", {}, dot = Palette.image)
                Row(Modifier.fillMaxSize()) {
                    ShapesPanel({ _, _, _ -> }, Modifier.width(240.dp))
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.line))
                    CanvasArea(doc, images, setOf("3", "4"), 1.6f, Offset(200f, -60f), false, false, Modifier.weight(1f), {}, { _, _ -> }, {}, {})
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.line))
                    PropertiesPanel(doc, listOf(doc.layers[4]), {}, { _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}, {}, {}, {}, {})
                }
            }
        }
        renderScreen("image-editor-group") {
            Row(Modifier.fillMaxSize()) {
                LayersPanel(doc, images, setOf("3", "4"), doc.sheets.last().id, {}, {}, {})
                Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.line))
                PropertiesPanel(doc, doc.layers.filter { it.gid == "g" }, {}, { _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}, {}, {}, {}, {})
            }
        }
        renderScreen("image-setup") { NewImageSetup(ProjectMeta("x", "รูป 1", TYPE_IMAGE, 0, 0)) {} }
    }

    @Test
    fun exportKeepsTransparencyAndSize() {
        val photo = samplePicture(100, 100, format = EncodedImageFormat.PNG).toImageBitmap()!!
        val doc = ImageDoc(200, 100, 0, listOf(Layer("1", "a", "p", 50f, 50f, 100f, 100f)))
        val out = renderDoc(doc, mapOf("p" to photo), 1f)
        assertEquals(200, out.width)
        val px = IntArray(1)
        out.readPixels(px, startX = 150, startY = 50, width = 1, height = 1)
        assertEquals(0, px[0] ushr 24, "right half has no layer, so it must stay transparent")
        out.readPixels(px, startX = 50, startY = 50, width = 1, height = 1)
        assertEquals(255, px[0] ushr 24)
    }
}

/** The whole editor at phone width: the top bar's buttons and the three tabs must fit. */
class RenderImagePhone {
    @Test
    fun phone() {
        val meta = app.tadtor.Store.createProject(TYPE_IMAGE, "ปกคลิป YouTube ตอนที่ 12")
        val doc = ImageDoc(
            1080, 1080, 0xFFFFFFFF,
            listOf(
                Layer("a", "ป้าย", "", 540f, 760f, 700f, 220f, kind = KIND_SHAPE, shape = SHAPE_BANNER, fill = 0xFFFFD45E, sheet = "s1"),
                Layer("b", "หัวใจ", "", 540f, 400f, 360f, 360f, kind = KIND_SHAPE, shape = SHAPE_HEART, fill = 0xFFFF7A8A, sheet = "s1"),
                lineLayer("e", "เส้น", androidx.compose.ui.geometry.Offset(760f, 140f), androidx.compose.ui.geometry.Offset(980f, 300f), 0xFFFF3B30, 18f).copy(sheet = "s1"),
                inkLayer("c", "เส้นปากกา", listOf(androidx.compose.ui.geometry.Offset(120f, 180f), androidx.compose.ui.geometry.Offset(200f, 120f), androidx.compose.ui.geometry.Offset(300f, 190f), androidx.compose.ui.geometry.Offset(380f, 110f)), 0xFF0A84FF, 14f).copy(sheet = "s2"),
                Layer("d", "ลดราคา", "", 540f, 760f, 520f, 150f, kind = KIND_TEXT, text = app.tadtor.TextSpec("ลดราคา", size = 120f, bold = true, color = 0xFF111111), shadow = 0x66000000, shadowX = 8f, shadowY = 8f, sheet = "s2"),
            ),
            sheets = listOf(Sheet("s1", "พื้นหลัง"), Sheet("s2", "ตัวอักษร", locked = true)),
        )
        app.tadtor.Store.writeProjectFile(meta, "image.json", app.tadtor.json.encodeToString(ImageDoc.serializer(), doc))
        try {
            renderScreen("image-desktop") { ImageEditor(meta, {}, {}) }
            renderScreen("image-phone") {
                androidx.compose.foundation.layout.Box(Modifier.size(390.dp, 820.dp)) { ImageEditor(meta, {}, {}) }
            }
        } finally {
            app.tadtor.Store.deleteProject(meta.id)
        }
    }
}
