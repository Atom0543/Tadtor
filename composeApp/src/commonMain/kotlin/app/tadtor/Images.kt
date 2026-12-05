package app.tadtor

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.io.files.Path
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap

/** File types accepted as pictures, logos and icons included. */
val pictureExts = listOf("png", "jpg", "jpeg", "webp", "bmp", "gif", "ico", "svg")

/** Decodes PNG/JPEG/WebP/GIF/BMP/ICO bytes; null when the data is not a picture. */
@OptIn(ExperimentalResourceApi::class)
fun ByteArray.toImageBitmap(): ImageBitmap? = runCatching { decodeToImageBitmap() }.getOrNull()

/**
 * Copies a picture into project [id] and decodes it. SVG logos are drawn to a 2000 px PNG first,
 * so they stay sharp when enlarged. Null when the file is not a readable picture.
 */
fun importPicture(id: String, source: String): Pair<String, ImageBitmap>? {
    if (source.substringAfterLast('.').lowercase() == "svg") {
        val png = svgToPng(readBytes(source), 2000) ?: return null
        val base = source.substringAfterLast('\\').substringAfterLast('/').substringBeforeLast('.')
        val name = "${nowMillis().toString(36)}_$base.png"
        Store.writeBytes(Path(Store.assetPath(id, name)), png)
        return png.toImageBitmap()?.let { name to it }
    }
    val name = Store.importAsset(id, source)
    return readBytes(Store.assetPath(id, name)).toImageBitmap()?.let { name to it }
}
