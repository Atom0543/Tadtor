package app.tadtor

import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class ImportTest {
    @Test
    fun importedPicturesDecode() {
        val meta = Store.createProject(TYPE_IMAGE, "ทดสอบ")
        for (fmt in listOf(EncodedImageFormat.PNG, EncodedImageFormat.JPEG, EncodedImageFormat.WEBP)) {
            val src = File.createTempFile("รูป ทดสอบ", "." + fmt.name.lowercase()).apply { writeBytes(samplePicture(300, 200, format = fmt)) }
            val (_, img) = assertNotNull(importPicture(meta.id, src.absolutePath), "decode $fmt")
            assertEquals(300, img.width)
        }
        // A logo as SVG is drawn to a sharp PNG with its own proportions.
        val svg = File.createTempFile("โลโก้", ".svg").apply {
            writeText("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 100"><circle cx="50" cy="50" r="40" fill="#e33"/></svg>""")
        }
        val (name, logo) = assertNotNull(importPicture(meta.id, svg.absolutePath), "svg")
        assertEquals(2000, logo.width)
        assertEquals(1000, logo.height)
        assert(name.endsWith(".png"))
        Store.deleteProject(meta.id)
    }
}
