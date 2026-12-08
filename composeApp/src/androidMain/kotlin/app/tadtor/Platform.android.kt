package app.tadtor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.media.MediaScannerConnection
import android.os.Environment
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.PathParser
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

actual val ON_ANDROID = true

actual fun appDataDir(): String = Droid.context.filesDir.absolutePath

/** The system file picker; the chosen files are copied into the app's cache so they have ordinary paths. */
actual suspend fun pickFiles(title: String, extensions: List<String>, multiple: Boolean): List<String> {
    val types = extensions.mapNotNull { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }.distinct().ifEmpty { listOf("*/*") }.toTypedArray()
    val wait = CompletableDeferred<List<android.net.Uri>>()
    val uris = withContext(Dispatchers.Main) {
        Droid.picking = wait
        val launcher = if (multiple) Droid.openMany else Droid.openOne
        launcher?.launch(types) ?: wait.complete(emptyList())
        wait.await()
    }
    Droid.picking = null
    if (uris.isEmpty()) return emptyList()
    val resolver = Droid.context.contentResolver
    // name and size of each, so a long copy can show how far it is
    val found = withContext(Dispatchers.IO) {
        uris.map { uri ->
            runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) (c.getString(0) ?: "file") to (if (c.isNull(1)) 0L else c.getLong(1)) else null
                }
            }.getOrNull() ?: ("file" to 0L)
        }
    }
    val total = found.sumOf { it.second }.coerceAtLeast(1L)
    var done = 0L
    pickProgress = 0f
    try {
        return withContext(Dispatchers.IO) {
            uris.mapIndexedNotNull { i, uri ->
                ensureActive()
                runCatching {
                    // a folder per pick, so two files of the same name never meet
                    val dir = File(pickedDir(), "${System.nanoTime()}").apply { mkdirs() }
                    val dest = File(dir, found[i].first.replace('/', '_'))
                    // streamed a piece at a time: a video of hundreds of MB never sits in memory whole
                    resolver.openInputStream(uri)!!.use { input ->
                        dest.outputStream().use { out ->
                            val buf = ByteArray(1 shl 20)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                // cancelled: the half-copied file goes
                                if (!isActive) { out.close(); dest.delete(); return@runCatching null }
                                out.write(buf, 0, n)
                                done += n
                                pickProgress = (done.toFloat() / total).coerceAtMost(1f)
                            }
                        }
                    }
                    dest.absolutePath
                }.getOrNull()
            }.also { ensureActive() }
        }
    } finally {
        pickProgress = -1f
    }
}

actual fun pickedDir(): String? = File(Droid.context.cacheDir, "picked").absolutePath

/** Saves into Download/Tadtor; a file already there of that name gets a number instead of being replaced. */
actual suspend fun pickSaveFile(title: String, name: String, ext: String): String? {
    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Tadtor")
    dir.mkdirs()
    val base = name.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "Tadtor" }
    var f = File(dir, "$base.$ext")
    var n = 2
    while (f.exists()) { f = File(dir, "$base ($n).$ext"); n++ }
    val path = f.absolutePath
    // the gallery and file apps learn of it once it is written; ask again a little later for slow exports
    scanLater(path)
    return path
}

@OptIn(DelicateCoroutinesApi::class)
private fun scanLater(path: String) {
    GlobalScope.launch(Dispatchers.IO) {
        for (wait in listOf(3_000L, 30_000L, 300_000L)) {
            delay(wait)
            if (File(path).exists()) MediaScannerConnection.scanFile(Droid.context, arrayOf(path), null, null)
        }
    }
}

actual fun squareJpeg(image: ByteArray, left: Int, top: Int, side: Int): ByteArray {
    val src = BitmapFactory.decodeByteArray(image, 0, image.size)
    val out = minOf(side, 1000)
    val bmp = Bitmap.createBitmap(out, out, Bitmap.Config.ARGB_8888)
    Canvas(bmp).drawBitmap(src, Rect(left, top, left + side, top + side), Rect(0, 0, out, out), Paint(Paint.FILTER_BITMAP_FLAG))
    return compress(bmp, Bitmap.CompressFormat.JPEG, 90)
}

private fun compress(bmp: Bitmap, format: Bitmap.CompressFormat, quality: Int): ByteArray {
    val out = ByteArrayOutputStream()
    bmp.compress(format, quality, out)
    return out.toByteArray()
}

actual fun encodePng(image: ImageBitmap): ByteArray = compress(image.asAndroidBitmap(), Bitmap.CompressFormat.PNG, 100)

actual fun encodeJpeg(image: ImageBitmap, quality: Int): ByteArray {
    val bmp = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(Color.WHITE)
    c.drawBitmap(image.asAndroidBitmap(), 0f, 0f, null)
    return compress(bmp, Bitmap.CompressFormat.JPEG, quality)
}

actual fun imageSize(image: ByteArray): Pair<Int, Int>? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(image, 0, image.size, o)
    return if (o.outWidth > 0 && o.outHeight > 0) o.outWidth to o.outHeight else null
}

/** Android has no SVG drawer; the icons are each one filled path, which this draws (other shapes are left out). */
actual fun svgToPng(svg: ByteArray, side: Int): ByteArray? = runCatching {
    val text = svg.decodeToString()
    val root = Regex("""<svg\b[^>]*>""").find(text)!!.value
    fun attr(tag: String, name: String) = Regex("""\s$name\s*=\s*"([^"]*)"""").find(tag)?.groupValues?.get(1)
    val box = attr(root, "viewBox")?.trim()?.split(Regex("""[\s,]+"""))?.map { it.toFloat() }
        ?: listOf(0f, 0f, attr(root, "width")!!.toFloat(), attr(root, "height")!!.toFloat())
    val s = side / maxOf(box[2], box[3])
    val w = maxOf(1, (box[2] * s).toInt())
    val h = maxOf(1, (box[3] * s).toInt())
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val m = Matrix().apply { setTranslate(-box[0], -box[1]); postScale(s, s) }
    val rootFill = attr(root, "fill")
    for (tag in Regex("""<path\b[^>]*>""").findAll(text).map { it.value }) {
        val d = attr(tag, "d") ?: continue
        val fill = attr(tag, "fill") ?: rootFill
        if (fill == "none") continue
        val path = Path(PathParser.createPathFromPathData(d))
        if (attr(tag, "fill-rule") == "evenodd") path.fillType = Path.FillType.EVEN_ODD
        path.transform(m)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = runCatching { Color.parseColor(fill!!) }.getOrDefault(Color.BLACK) }
        canvas.drawPath(path, paint)
    }
    compress(bmp, Bitmap.CompressFormat.PNG, 100)
}.getOrNull()

/** Cutting out the subject needs the ONNX model runner, which is not on Android yet. */
private var cutoutSession: Pair<String, ai.onnxruntime.OrtSession>? = null

/** Cuts the subject out with the ISNet model, as on Windows: the model sees a 1024x1024 copy and gives a mask. */
actual fun removeBackground(image: ImageBitmap, model: String): ImageBitmap? = runCatching {
    val env = ai.onnxruntime.OrtEnvironment.getEnvironment()
    val session = cutoutSession?.takeIf { it.first == model }?.second
        ?: env.createSession(model, ai.onnxruntime.OrtSession.SessionOptions()).also { cutoutSession = model to it }
    val side = 1024
    val src = image.asAndroidBitmap()
    val small = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    Canvas(small).apply {
        drawColor(Color.WHITE)
        drawBitmap(src, Rect(0, 0, src.width, src.height), Rect(0, 0, side, side), Paint(Paint.FILTER_BITMAP_FLAG))
    }
    val n = side * side
    val px = IntArray(n).also { small.getPixels(it, 0, side, 0, 0, side, side) }
    small.recycle()
    // colours shifted by the ImageNet means, one plane per channel
    val input = java.nio.FloatBuffer.allocate(3 * n)
    for (i in 0 until n) {
        val c = px[i]
        input.put(i, ((c shr 16) and 0xFF) / 255f - .485f)
        input.put(n + i, ((c shr 8) and 0xFF) / 255f - .456f)
        input.put(2 * n + i, (c and 0xFF) / 255f - .406f)
    }
    val tensor = ai.onnxruntime.OnnxTensor.createTensor(env, input, longArrayOf(1, 3, side.toLong(), side.toLong()))
    val mask = tensor.use {
        session.run(mapOf(session.inputNames.first() to it)).use { r -> (r.get(0) as ai.onnxruntime.OnnxTensor).floatBuffer }
    }
    var lo = Float.MAX_VALUE
    var hi = -Float.MAX_VALUE
    for (i in 0 until n) { val v = mask.get(i); if (v < lo) lo = v; if (v > hi) hi = v }
    val range = maxOf(hi - lo, 1e-6f)
    for (i in 0 until n) px[i] = (((mask.get(i) - lo) / range * 255f).toInt().coerceIn(0, 255)) shl 24
    val maskBmp = Bitmap.createBitmap(px, side, side, Bitmap.Config.ARGB_8888)
    // the mask, stretched back to the picture's size, becomes its transparency
    val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
    Canvas(out).apply {
        drawBitmap(src, 0f, 0f, null)
        drawBitmap(maskBmp, Rect(0, 0, side, side), Rect(0, 0, src.width, src.height), Paint(Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
        })
    }
    maskBmp.recycle()
    out.asImageBitmap()
}.getOrNull()

/** Unloads the model (a few hundred MB) once a cut-out job is done. */
actual fun releaseCutout() {
    cutoutSession?.second?.close()
    cutoutSession = null
}

actual fun releaseFrame(frame: ImageBitmap) {
    frame.asAndroidBitmap().recycle()
}

/** Full screen hides the status and navigation bars; a swipe from the edge shows them for a moment. */
actual fun setFullScreen(on: Boolean) {
    val window = Droid.activity?.window ?: return
    val bars = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
    bars.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    if (on) bars.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars()) else bars.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
    Droid.full = on
}

actual fun isFullScreen() = Droid.full

actual fun mcpEndpoint() = ""

actual fun mcpBridge(): List<String>? = null

@androidx.compose.runtime.Composable
actual fun SystemBack(enabled: Boolean, onBack: () -> Unit) = androidx.activity.compose.BackHandler(enabled, onBack)
