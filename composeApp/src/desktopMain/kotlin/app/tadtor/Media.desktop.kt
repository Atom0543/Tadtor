package app.tadtor

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import java.io.File
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

actual fun findFfmpeg(custom: String): String? {
    val local = System.getenv("LOCALAPPDATA") ?: ""
    val candidates = mutableListOf<String>()
    if (custom.isNotBlank()) candidates += custom.trim().trim('"')
    // the one that comes with the installed app
    System.getProperty("compose.application.resources.dir")?.let { candidates += File(it, "ffmpeg.exe").path }
    candidates += "ffmpeg"
    // winget adds ffmpeg to PATH only for programs started after the install, so look where it puts it too
    candidates += File(local, "Microsoft/WinGet/Links/ffmpeg.exe").path
    File(local, "Microsoft/WinGet/Packages").listFiles { f -> f.name.startsWith("Gyan.FFmpeg") }?.forEach { pkg ->
        pkg.walk().maxDepth(4).firstOrNull { it.name == "ffmpeg.exe" }?.let { candidates += it.path }
    }
    return candidates.firstOrNull { runs(it) }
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
                        val n = s.fill(buf)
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

internal actual fun bgraBitmap(bytes: ByteArray, w: Int, h: Int): ImageBitmap {
    val bmp = Bitmap()
    bmp.allocPixels(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL))
    bmp.installPixels(bytes)
    bmp.setImmutable()
    return bmp.asComposeImageBitmap()
}

internal actual fun bgraBytes(frame: ImageBitmap, w: Int, h: Int): ByteArray =
    frame.asSkiaBitmap().readPixels(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.PREMUL), w * 4, 0, 0)!!
