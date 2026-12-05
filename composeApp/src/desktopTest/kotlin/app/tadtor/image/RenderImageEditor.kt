package app.tadtor.image

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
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
    @Test
    fun renderEditor() {
        val bg = samplePicture(1600, 900).toImageBitmap()!!
        val photo = samplePicture(800, 1000, Color.makeRGB(250, 200, 90), Color.makeRGB(60, 160, 120), EncodedImageFormat.PNG).toImageBitmap()!!
        val images = mapOf("bg" to bg, "photo" to photo)
        val doc = ImageDoc(
            1280, 720, 0xFFFFFFFF,
            listOf(
                Layer("1", "พื้นหลังทะเล", "bg", 640f, 360f, 1280f, 720f),
                Layer("2", "รูปน้องแมว", "photo", 880f, 380f, 320f, 400f, rotation = 12f),
            ),
        )
        renderScreen("image-editor") {
            Column(Modifier.fillMaxSize().background(Palette.ground)) {
                BackBar("ปกคลิป YouTube ตอนที่ 12", {}, dot = Palette.image)
                Row(Modifier.fillMaxSize()) {
                    LayersPanel(doc, images, "2", {}, {}, {})
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.line))
                    CanvasArea(doc, images, "2", Modifier.weight(1f), {}, {}, {})
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Palette.line))
                    PropertiesPanel(doc, doc.layers[1], {}, { _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}, {}, {})
                }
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
