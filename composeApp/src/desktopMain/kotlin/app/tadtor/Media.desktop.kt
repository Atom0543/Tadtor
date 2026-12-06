package app.tadtor

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.OutputStream
import java.util.concurrent.TimeUnit
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

private fun runs(exe: String): Boolean = runCatching {
    val p = ProcessBuilder(exe, "-hide_banner", "-version").redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
    p.waitFor(5, TimeUnit.SECONDS) && p.exitValue() == 0
}.getOrDefault(false)

actual fun findFfmpeg(custom: String): String? {
    val local = System.getenv("LOCALAPPDATA") ?: ""
    val candidates = mutableListOf<String>()
    if (custom.isNotBlank()) candidates += custom.trim().trim('"')
    candidates += "ffmpeg"
    // winget adds ffmpeg to PATH only for programs started after the install, so look where it puts it too
    candidates += File(local, "Microsoft/WinGet/Links/ffmpeg.exe").path
    File(local, "Microsoft/WinGet/Packages").listFiles { f -> f.name.startsWith("Gyan.FFmpeg") }?.forEach { pkg ->
        pkg.walk().maxDepth(4).firstOrNull { it.name == "ffmpeg.exe" }?.let { candidates += it.path }
    }
    return candidates.firstOrNull { runs(it) }
}

private fun command(vararg head: String, args: List<String>): List<String> = listOf(ffmpegExe ?: "ffmpeg", "-hide_banner", "-nostdin", *head) + args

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
        .redirectError(ProcessBuilder.Redirect.DISCARD).start()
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

actual class FrameReader actual constructor(path: String, start: Double, length: Double, speed: Float, private val width: Int, private val height: Int, fps: Int, inputRate: Int) {
    private val p: Process? = if (ffmpegExe == null) null else ProcessBuilder(
        command(
            "-loglevel", "error",
            args = listOf(
                *(if (inputRate > 0) arrayOf("-framerate", inputRate.toString()) else emptyArray()),
                "-ss", start.toString(), "-t", length.toString(), "-i", path,
                "-vf", "setpts=(PTS-STARTPTS)/$speed,fps=$fps,scale=$width:$height:force_original_aspect_ratio=decrease," +
                    "pad=$width:$height:(ow-iw)/2:(oh-ih)/2:color=black@0,format=bgra",
                "-an", "-f", "rawvideo", "-",
            ),
        ),
    ).redirectError(ProcessBuilder.Redirect.DISCARD).start()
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
    ).redirectError(log).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
    private val out: OutputStream = p.outputStream.buffered(1 shl 20)
    private val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.PREMUL)

    actual fun write(frame: ImageBitmap) {
        out.write(frame.asSkiaBitmap().readPixels(info, width * 4, 0, 0)!!)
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

actual class SoundPlayer actual constructor(args: List<String>) {
    private val format = AudioFormat(44100f, 16, 2, true, false)
    private val line: SourceDataLine? = runCatching { AudioSystem.getSourceDataLine(format).apply { open(format, 44100) } }.getOrNull()
    private val p: Process? = if (ffmpegExe == null || line == null) null else ProcessBuilder(
        command("-loglevel", "error", args = args + listOf("-f", "s16le", "-ac", "2", "-ar", "44100", "-")),
    ).redirectError(ProcessBuilder.Redirect.DISCARD).start()
    @Volatile private var stopped = false

    init {
        val l = line
        val proc = p
        if (l != null && proc != null) {
            Thread {
                l.start()
                val buf = ByteArray(8192)
                proc.inputStream.use { s ->
                    while (!stopped) {
                        val n = s.readNBytes(buf, 0, buf.size)
                        if (n <= 0) break
                        l.write(buf, 0, n - n % 4)
                    }
                }
                if (!stopped) l.drain()
                l.close()
            }.apply { isDaemon = true }.start()
        }
    }

    actual val position: Double get() = (line?.microsecondPosition ?: 0L) / 1e6

    actual fun stop() {
        stopped = true
        p?.destroyForcibly()
        line?.stop()
        line?.flush()
    }
}

/** A picture from [w]x[h] BGRA pixels; Skia copies them, so [bytes] can be reused. */
private fun bgraBitmap(bytes: ByteArray, w: Int, h: Int): ImageBitmap {
    val bmp = Bitmap()
    bmp.allocPixels(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL))
    bmp.installPixels(bytes)
    bmp.setImmutable()
    return bmp.asComposeImageBitmap()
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
    ).redirectError(ProcessBuilder.Redirect.DISCARD).start()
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
