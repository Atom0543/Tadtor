package app.tadtor

import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import kotlinx.coroutines.ensureActive
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption

actual fun appDataDir(): String {
    val base = System.getenv("APPDATA") ?: System.getProperty("user.home")
    return File(base, "Tadtor").absolutePath
}

actual fun nowMillis(): Long = System.currentTimeMillis()


actual fun readBytes(path: String): ByteArray = File(path).readBytes()

actual fun replaceFileSafely(path: String, bytes: ByteArray, original: ByteArray) {
    val target = File(path)
    val tmp = File(target.parentFile, ".${target.name}.tadtor-tmp")
    try {
        tmp.writeBytes(bytes)
        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    } catch (e: Exception) {
        tmp.delete()
        if (!target.exists() || target.length() != original.size.toLong()) target.writeBytes(original)
        throw e
    }
}

actual fun httpGet(url: String): ByteArray? = try {
    val c = URI(url).toURL().openConnection() as HttpURLConnection
    c.connectTimeout = 8000
    c.readTimeout = 15000
    c.setRequestProperty("User-Agent", "Tadtor/0.1")
    try {
        if (c.responseCode == 200) c.inputStream.use { it.readBytes() } else null
    } finally {
        c.disconnect()
    }
} catch (e: Exception) {
    null
}

actual fun squareJpeg(image: ByteArray, left: Int, top: Int, side: Int): ByteArray {
    val src = Image.makeFromEncoded(image)
    val out = minOf(side, 1000)
    val surface = Surface.makeRasterN32Premul(out, out)
    surface.canvas.drawImageRect(
        src,
        Rect.makeXYWH(left.toFloat(), top.toFloat(), side.toFloat(), side.toFloat()),
        Rect.makeWH(out.toFloat(), out.toFloat()),
        FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR),
        null,
        true,
    )
    return surface.makeImageSnapshot().encodeToData(EncodedImageFormat.JPEG, 90)!!.bytes
}

actual fun encodePng(image: androidx.compose.ui.graphics.ImageBitmap): ByteArray =
    Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes

actual fun imageSize(image: ByteArray): Pair<Int, Int>? =
    runCatching { Image.makeFromEncoded(image).let { it.width to it.height } }.getOrNull()

actual fun svgToPng(svg: ByteArray, side: Int): ByteArray? = runCatching {
    val dom = org.jetbrains.skia.svg.SVGDOM(org.jetbrains.skia.Data.makeFromBytes(svg))
    val root = dom.root!!
    val vb = root.viewBox
    val pct = org.jetbrains.skia.svg.SVGLengthUnit.PERCENTAGE
    var iw = if (vb != null) vb.width else if (root.width.unit != pct) root.width.value else 0f
    var ih = if (vb != null) vb.height else if (root.height.unit != pct) root.height.value else 0f
    if (iw <= 0f || ih <= 0f) { iw = 1f; ih = 1f }
    val s = side / maxOf(iw, ih)
    val w = maxOf(1, (iw * s).toInt())
    val h = maxOf(1, (ih * s).toInt())
    root.width = org.jetbrains.skia.svg.SVGLength(w.toFloat())
    root.height = org.jetbrains.skia.svg.SVGLength(h.toFloat())
    dom.setContainerSize(w.toFloat(), h.toFloat())
    val surface = Surface.makeRasterN32Premul(w, h)
    dom.render(surface.canvas)
    surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
}.getOrNull()


actual fun encodeJpeg(image: androidx.compose.ui.graphics.ImageBitmap, quality: Int): ByteArray {
    val surface = Surface.makeRasterN32Premul(image.width, image.height)
    surface.canvas.clear(org.jetbrains.skia.Color.WHITE)
    surface.canvas.drawImage(Image.makeFromBitmap(image.asSkiaBitmap()), 0f, 0f)
    return surface.makeImageSnapshot().encodeToData(EncodedImageFormat.JPEG, quality)!!.bytes
}

actual suspend fun downloadFile(url: String, dest: String, onProgress: (Float) -> Unit): Boolean =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val target = File(dest)
        val part = File(target.parentFile, target.name + ".part")
        try {
            target.parentFile.mkdirs()
            val c = URI(url).toURL().openConnection() as HttpURLConnection
            c.connectTimeout = 15000
            c.readTimeout = 30000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "Tadtor/0.1")
            if (c.responseCode != 200) return@withContext false
            val total = c.contentLengthLong
            c.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(1 shl 16)
                    var done = 0L
                    while (true) {
                        ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) onProgress(done.toFloat() / total)
                    }
                }
            }
            Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            true
        } catch (e: Exception) {
            part.delete()
            if (e is kotlinx.coroutines.CancellationException) throw e
            false
        }
    }

private var cutoutSession: Pair<String, ai.onnxruntime.OrtSession>? = null

actual fun releaseCutout() {
    cutoutSession?.second?.close()
    cutoutSession = null
}

actual fun releaseFrame(frame: androidx.compose.ui.graphics.ImageBitmap) {
    frame.asSkiaBitmap().close()
}

actual fun removeBackground(image: androidx.compose.ui.graphics.ImageBitmap, model: String): androidx.compose.ui.graphics.ImageBitmap? = runCatching {
    val env = ai.onnxruntime.OrtEnvironment.getEnvironment()
    val session = cutoutSession?.takeIf { it.first == model }?.second
        ?: env.createSession(model, ai.onnxruntime.OrtSession.SessionOptions()).also { cutoutSession = model to it }
    val side = 1024
    val src = Image.makeFromBitmap(image.asSkiaBitmap())
    val sampling = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)
    // the model looks at a 1024x1024 copy, colours shifted by ImageNet means
    val small = Surface.makeRasterN32Premul(side, side)
    small.canvas.clear(org.jetbrains.skia.Color.WHITE)
    small.canvas.drawImageRect(src, Rect.makeWH(src.width.toFloat(), src.height.toFloat()), Rect.makeWH(side.toFloat(), side.toFloat()), sampling, null, true)
    val px = small.makeImageSnapshot().let { Bitmap.makeFromImage(it) }
        .readPixels(org.jetbrains.skia.ImageInfo(side, side, org.jetbrains.skia.ColorType.RGBA_8888, org.jetbrains.skia.ColorAlphaType.UNPREMUL), side * 4, 0, 0)!!
    val n = side * side
    val input = java.nio.FloatBuffer.allocate(3 * n)
    val mean = floatArrayOf(.485f, .456f, .406f)
    for (ch in 0 until 3) for (i in 0 until n) input.put(ch * n + i, (px[i * 4 + ch].toInt() and 0xFF) / 255f - mean[ch])
    val tensor = ai.onnxruntime.OnnxTensor.createTensor(env, input, longArrayOf(1, 3, side.toLong(), side.toLong()))
    val mask = tensor.use {
        session.run(mapOf(session.inputNames.first() to it)).use { r -> (r.get(0) as ai.onnxruntime.OnnxTensor).floatBuffer }
    }
    var lo = Float.MAX_VALUE
    var hi = -Float.MAX_VALUE
    for (i in 0 until n) { val v = mask.get(i); if (v < lo) lo = v; if (v > hi) hi = v }
    val alpha = ByteArray(n) { i -> (((mask.get(i) - lo) / maxOf(hi - lo, 1e-6f)) * 255f).toInt().coerceIn(0, 255).toByte() }
    val maskBmp = Bitmap()
    maskBmp.allocPixels(org.jetbrains.skia.ImageInfo(side, side, org.jetbrains.skia.ColorType.ALPHA_8, org.jetbrains.skia.ColorAlphaType.PREMUL))
    maskBmp.installPixels(alpha)
    // the mask, stretched back to the picture's size, becomes its transparency
    val out = Surface.makeRasterN32Premul(src.width, src.height)
    out.canvas.drawImage(src, 0f, 0f)
    out.canvas.drawImageRect(
        Image.makeFromBitmap(maskBmp), Rect.makeWH(side.toFloat(), side.toFloat()), Rect.makeWH(src.width.toFloat(), src.height.toFloat()),
        sampling, org.jetbrains.skia.Paint().apply { blendMode = org.jetbrains.skia.BlendMode.DST_IN }, true,
    )
    out.makeImageSnapshot().toComposeImageBitmap()
}.getOrNull()

actual suspend fun postTranscription(path: String, language: String, key: String): Pair<String?, String?> =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            val boundary = "tadtor" + System.nanoTime()
            val c = URI("https://api.openai.com/v1/audio/transcriptions").toURL().openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 15000
            c.readTimeout = 600000
            c.setRequestProperty("Authorization", "Bearer $key")
            c.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            c.outputStream.use { out ->
                fun field(name: String, value: String) = out.write("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n".toByteArray())
                field("model", "whisper-1")
                field("response_format", "verbose_json")
                field("timestamp_granularities[]", "segment")
                if (language != "auto") field("language", language)
                out.write("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"sound.mp3\"\r\nContent-Type: audio/mpeg\r\n\r\n".toByteArray())
                File(path).inputStream().use { it.copyTo(out) }
                out.write("\r\n--$boundary--\r\n".toByteArray())
            }
            val ok = c.responseCode == 200
            val body = (if (ok) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty()
            c.disconnect()
            if (ok) body to null else null to "OpenAI ${c.responseCode}: ${body.take(300)}"
        } catch (e: Exception) {
            null to (e.message ?: e.toString())
        }
    }
