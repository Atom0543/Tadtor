package app.tadtor

// ffmpeg runs as its own program on both Windows and Android; only turning pixels into pictures differs.

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.OutputStream
import java.util.concurrent.TimeUnit

/** A picture from [w]x[h] BGRA pixels (straight alpha); [bytes] may be reused afterwards. */
internal expect fun bgraBitmap(bytes: ByteArray, w: Int, h: Int): ImageBitmap

/** [frame]'s pixels as [w]x[h] BGRA bytes. */
internal expect fun bgraBytes(frame: ImageBitmap, w: Int, h: Int): ByteArray

// Redirect.DISCARD is newer than Android's Java
internal val discard: ProcessBuilder.Redirect = ProcessBuilder.Redirect.to(File(if (File.separatorChar == '\\') "NUL" else "/dev/null"))

/** Reads until [buf] is full or the stream ends; how many bytes came (readNBytes is newer than Android's Java). */
internal fun java.io.InputStream.fill(buf: ByteArray): Int {
    var n = 0
    while (n < buf.size) {
        val r = read(buf, n, buf.size - n)
        if (r < 0) break
        n += r
    }
    return n
}

internal fun runs(exe: String): Boolean = runCatching {
    val p = ProcessBuilder(exe, "-hide_banner", "-version").redirectErrorStream(true).redirectOutput(discard).start()
    p.waitFor(5, TimeUnit.SECONDS) && p.exitValue() == 0
}.getOrDefault(false)

internal fun command(vararg head: String, args: List<String>): List<String> = listOf(ffmpegExe ?: "ffmpeg", "-hide_banner", "-nostdin", *head) + args

/** Stops [p] if the calling coroutine is cancelled. */
private suspend fun killOnCancel(p: Process) = currentCoroutineContext()[Job]?.invokeOnCompletion { if (p.isAlive) p.destroyForcibly() }

actual suspend fun runFfmpeg(args: List<String>, dir: String?, onTime: (Double) -> Unit): String? = withContext(Dispatchers.IO) {
    if (ffmpegExe == null) return@withContext "ffmpeg not found"
    val log = File.createTempFile("tadtor-ffmpeg", ".log")
    val p = ProcessBuilder(command("-y", "-progress", "pipe:1", "-nostats", args = args)).apply { if (dir != null) directory(File(dir)) }.redirectError(log).start()
    val cancel = killOnCancel(p)
    try {
        p.inputStream.bufferedReader().forEachLine { l ->
            if (l.startsWith("out_time_us=")) l.substringAfter('=').toLongOrNull()?.let { onTime(it / 1e6) }
        }
        if (p.waitFor() == 0) null else log.readText().takeLast(2000).ifBlank { "ffmpeg exit ${p.exitValue()}" }
    } finally {
        cancel?.dispose()
        if (p.isAlive) p.destroyForcibly()
        log.delete()
    }
}

actual suspend fun probeMedia(path: String): MediaInfo? = withContext(Dispatchers.IO) {
    if (ffmpegExe == null) return@withContext null
    val p = ProcessBuilder(command(args = listOf("-i", path))).redirectErrorStream(true).start()
    val report = p.inputStream.bufferedReader().readText()
    p.waitFor()
    parseMediaInfo(report)
}

actual suspend fun audioPeaks(path: String, perSecond: Int): FloatArray? = withContext(Dispatchers.IO) {
    if (ffmpegExe == null) return@withContext null
    val each = 32
    val p = ProcessBuilder(command("-loglevel", "error", args = listOf("-i", path, "-vn", "-ac", "1", "-ar", (perSecond * each).toString(), "-f", "s16le", "-")))
        .redirectError(discard).start()
    val cancel = killOnCancel(p)
    try {
        val bytes = p.inputStream.readBytes()
        p.waitFor()
        val samples = bytes.size / 2
        if (samples == 0) return@withContext null
        val out = FloatArray((samples + each - 1) / each)
        for (i in 0 until samples) {
            val v = (bytes[i * 2].toInt() and 0xFF) or (bytes[i * 2 + 1].toInt() shl 8)
            val a = kotlin.math.abs(v.toShort().toInt()) / 32768f
            if (a > out[i / each]) out[i / each] = a
        }
        out
    } finally {
        cancel?.dispose()
        if (p.isAlive) p.destroyForcibly()
    }
}

actual class FrameReader actual constructor(path: String, start: Double, length: Double, pts: String, private val width: Int, private val height: Int, fps: Int, inputRate: Int) {
    private val p: Process? = if (ffmpegExe == null) null else ProcessBuilder(
        command(
            "-loglevel", "error",
            args = listOf(
                *(if (inputRate > 0) arrayOf("-framerate", inputRate.toString()) else emptyArray()),
                "-ss", start.toString(), "-t", length.toString(), "-i", path,
                "-vf", "setpts=$pts,fps=$fps,scale=$width:$height:force_original_aspect_ratio=decrease," +
                    "pad=$width:$height:(ow-iw)/2:(oh-ih)/2:color=black@0,format=bgra",
                "-an", "-f", "rawvideo", "-",
            ),
        ),
    ).redirectError(discard).start()
    private val input = p?.let { DataInputStream(it.inputStream.buffered(1 shl 20)) }
    // one buffer for every frame: Skia copies it into the bitmap's own memory
    private val bytes = ByteArray(width * height * 4)

    actual fun next(): ImageBitmap? {
        try {
            input?.readFully(bytes) ?: return null
        } catch (e: EOFException) {
            return null
        } catch (e: java.io.IOException) {
            return null
        }
        return bgraBitmap(bytes, width, height)
    }

    actual fun close() {
        p?.destroyForcibly()
    }
}

actual class FrameWriter actual constructor(args: List<String>, private val width: Int, private val height: Int, fps: Int) {
    private val log = File.createTempFile("tadtor-encode", ".log")
    private val p = ProcessBuilder(
        command(
            "-y", "-loglevel", "error",
            args = listOf("-f", "rawvideo", "-pix_fmt", "bgra", "-s", "${width}x$height", "-r", fps.toString(), "-i", "-") + args,
        ),
    ).redirectError(log).redirectOutput(discard).start()
    private val out: OutputStream = p.outputStream.buffered(1 shl 20)

    actual fun write(frame: ImageBitmap) {
        out.write(bgraBytes(frame, width, height))
    }

    actual fun finish(): String? {
        runCatching { out.close() }
        val code = p.waitFor()
        val text = log.readText()
        log.delete()
        return if (code == 0) null else text.takeLast(2000).ifBlank { "ffmpeg exit $code" }
    }

    actual fun cancel() {
        p.destroyForcibly()
        log.delete()
    }
}

actual suspend fun videoStrip(path: String, length: Double, w: Int, h: Int, count: Int): Strip? = withContext(Dispatchers.IO) {
    if (ffmpegExe == null || length <= 0) return@withContext null
    val step = maxOf(.5, length / count)
    val p = ProcessBuilder(
        command(
            "-loglevel", "error", "-skip_frame", "nokey",
            args = listOf(
                "-i", path, "-an",
                "-vf", "fps=${1.0 / step},scale=$w:$h:force_original_aspect_ratio=decrease,pad=$w:$h:(ow-iw)/2:(oh-ih)/2:color=black,format=bgra",
                "-f", "rawvideo", "-",
            ),
        ),
    ).redirectError(discard).start()
    val cancel = killOnCancel(p)
    try {
        val input = DataInputStream(p.inputStream.buffered(1 shl 16))
        val bytes = ByteArray(w * h * 4)
        val frames = mutableListOf<ImageBitmap>()
        try {
            while (true) { input.readFully(bytes); frames += bgraBitmap(bytes, w, h) }
        } catch (e: java.io.IOException) {
            // the end of the strip (EOFException is one too)
        }
        if (frames.isEmpty()) null else Strip(step, frames)
    } finally {
        cancel?.dispose()
        if (p.isAlive) p.destroyForcibly()
    }
}
