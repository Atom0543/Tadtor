package app.tadtor

// ffmpeg runs as its own program on both Windows and Android; only turning pixels into pictures differs.

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.OutputStream
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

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

actual suspend fun audioPeaks(path: String, perSecond: Int, duration: Double, onPart: (FloatArray) -> Unit): FloatArray? = withContext(Dispatchers.IO) {
    if (ffmpegExe == null) return@withContext null
    // past four minutes the file is read in up to four pieces at once, each jumping straight to its start
    val pieces = if (duration > 240) maxOf(1, minOf(4, Runtime.getRuntime().availableProcessors() / 2)) else 1
    val per = if (pieces > 1) kotlin.math.ceil(duration * perSecond / pieces).toInt() else Int.MAX_VALUE
    var out = FloatArray(if (pieces > 1) per * pieces + perSecond else perSecond * 60)
    val filled = IntArray(pieces)
    // grows the outline (a file of unknown length read in one piece) so index [i] fits
    fun room(i: Int) {
        if (i >= out.size) synchronized(filled) { if (i >= out.size) out = out.copyOf(maxOf(i + 1, out.size * 2)) }
    }
    coroutineScope {
        val ticker = launch { while (true) { delay(700); onPart(out.copyOf(filled.max())) } }
        (0 until pieces).map { k ->
            async { peakPiece(path, perSecond, k, if (pieces > 1) per else 0) { i, v -> room(i); if (v > out[i]) out[i] = v; if (i + 1 > filled[k]) filled[k] = i + 1 } }
        }.awaitAll()
        ticker.cancel()
    }
    val n = filled.max()
    if (n == 0) null else out.copyOf(n)
}

/**
 * Peaks of piece [k] of a file cut into pieces of [per] peaks ([per] 0: the whole file as one piece), handed to [put]
 * by their index in the whole outline. Read as it comes, so a long file never sits in memory decoded.
 */
private suspend fun peakPiece(path: String, perSecond: Int, k: Int, per: Int, put: (Int, Float) -> Unit) {
    // the sound is made all positive before it is thinned out to a few thousand values a second: thinning filters away high
    // notes, which would then look silent however loud they are, while their positive half stays and shows how loud they are
    val each = 8000 / perSecond
    val at = k * per / perSecond.toDouble()
    // a piece after the first starts decoding a little early, and that bit is skipped (see PREROLL)
    val pre = if (per > 0) minOf(at, PREROLL) else 0.0
    var skip = (pre * perSecond * each).roundToLong()
    val span = if (per > 0) listOf("-ss", usec(at - pre), "-t", usec(per / perSecond.toDouble() + pre)) else emptyList()
    val p = ProcessBuilder(command("-loglevel", "error", args = span + listOf("-i", path, "-vn", "-af", "aeval=abs(val(ch)):c=same", "-ac", "1", "-ar", (perSecond * each).toString(), "-f", "s16le", "-")))
        .redirectError(discard).start()
    val cancel = killOnCancel(p)
    try {
        val first = k * per
        val buf = ByteArray(each * 2 * 256)
        var sample = 0L
        p.inputStream.use { s ->
            while (true) {
                val n = s.fill(buf)
                if (n <= 1) break
                for (j in 0 until n / 2) {
                    if (skip > 0) { skip--; continue }
                    val v = (buf[j * 2].toInt() and 0xFF) or (buf[j * 2 + 1].toInt() shl 8)
                    put(first + (sample / each).toInt(), kotlin.math.abs(v.toShort().toInt()) / 32768f)
                    sample++
                }
                if (n < buf.size) break
            }
        }
        p.waitFor()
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
