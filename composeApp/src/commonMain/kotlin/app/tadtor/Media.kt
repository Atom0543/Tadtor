package app.tadtor

import androidx.compose.ui.graphics.ImageBitmap

// Everything that needs FFmpeg. Users install FFmpeg themselves on Windows; Android bundles it.

/** The ffmpeg program in use; null when none was found. Set at start-up and from Settings. */
var ffmpegExe: String? = null

/** What ffmpeg reports about a media file. [width] is 0 when there is no picture track. */
data class MediaInfo(val duration: Double, val width: Int, val height: Int, val fps: Double, val hasAudio: Boolean) {
    val hasVideo get() = width > 0
}

/** Reads the report ffmpeg prints for "-i file". Null when it is not playable media. */
fun parseMediaInfo(report: String): MediaInfo? {
    val d = Regex("""Duration: (\d+):(\d+):(\d+(?:\.\d+)?)""").find(report) ?: return null
    val (h, m, s) = d.destructured
    val duration = h.toInt() * 3600 + m.toInt() * 60 + s.toDouble()
    val lines = report.lines()
    // a song's embedded cover shows up as a video stream marked "attached pic"; it is not a picture track
    val video = lines.firstOrNull { it.contains("Stream #") && it.contains("Video:") && !it.contains("attached pic") }
    val size = video?.let { Regex("""\b(\d{2,5})x(\d{2,5})\b""").find(it) }
    val fps = video?.let { Regex("""([\d.]+) fps""").find(it)?.groupValues?.get(1)?.toDoubleOrNull() } ?: 0.0
    var w = size?.groupValues?.get(1)?.toInt() ?: 0
    var hh = size?.groupValues?.get(2)?.toInt() ?: 0
    // phone videos stored sideways: ffmpeg turns them upright when decoding, so the sides swap
    val rot = Regex("""rotation of (-?[\d.]+)""").find(report)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
    if (kotlin.math.abs(kotlin.math.abs(rot) % 180.0 - 90.0) < 1.0) { val t = w; w = hh; hh = t }
    val audio = lines.any { it.contains("Stream #") && it.contains("Audio:") }
    return MediaInfo(duration, w, hh, fps, audio)
}

/** First ffmpeg that runs: [custom] if set, else on PATH or where winget puts it. */
expect fun findFfmpeg(custom: String): String?

/**
 * Runs ffmpeg with [args] (no program name). [onTime] gets the output seconds written so far.
 * Returns null on success, otherwise the end of ffmpeg's log. Cancelling the coroutine stops ffmpeg.
 */
expect suspend fun runFfmpeg(args: List<String>, dir: String? = null, onTime: (Double) -> Unit = {}): String?

expect suspend fun probeMedia(path: String): MediaInfo?

/** Loudness outline of a file's sound: [perSecond] peak values (0..1) for each second. */
expect suspend fun audioPeaks(path: String, perSecond: Int): FloatArray?

/**
 * Decoded pictures of [path] from source second [start] for [length] source seconds, played at [speed],
 * fitted inside [width]x[height] (clear around it), [fps] per second. [next] gives null at the end.
 * With [inputRate] above 0, [path] is a numbered PNG sequence (%05d) at that rate, transparency kept.
 */
expect class FrameReader(path: String, start: Double, length: Double, speed: Float, width: Int, height: Int, fps: Int, inputRate: Int = 0) {
    fun next(): ImageBitmap?
    fun close()
}

/** Feeds [width]x[height] pictures to an ffmpeg encoder whose output side is [args]. */
expect class FrameWriter(args: List<String>, width: Int, height: Int, fps: Int) {
    fun write(frame: ImageBitmap)
    /** Ends the stream and waits; null on success, otherwise ffmpeg's log. */
    fun finish(): String?
    fun cancel()
}

/** Plays the sound ffmpeg makes from [args] (input side and filters only). */
expect class SoundPlayer(args: List<String>) {
    /** Seconds played so far. */
    val position: Double
    fun stop()
}

/** One picture at source second [t], fitted inside [w]x[h]. */
fun videoFrame(path: String, t: Double, w: Int, h: Int): ImageBitmap? {
    val r = FrameReader(path, t, 0.5, 1f, w, h, 30)
    try {
        return r.next()
    } finally {
        r.close()
    }
}
