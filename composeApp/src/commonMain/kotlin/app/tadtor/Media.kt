package app.tadtor

import kotlin.math.roundToInt
import androidx.compose.ui.graphics.ImageBitmap

// Everything that needs FFmpeg. Users install FFmpeg themselves on Windows; Android bundles it.

/** The ffmpeg program in use; null when none was found. Set at start-up and from Settings. */
var ffmpegExe: String? = null

/**
 * What ffmpeg reports about a media file. [width] is 0 when there is no picture track. [title] and [artist] are its own tags, empty when it has none;
 * [cover] says a song carries a cover picture. [audioCodec] is ffmpeg's name for how its sound is stored ("mp3", "pcm_s24le"…).
 */
data class MediaInfo(
    val duration: Double, val width: Int, val height: Int, val fps: Double, val hasAudio: Boolean,
    val title: String = "", val artist: String = "", val cover: Boolean = false, val audioCodec: String = "",
) {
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
    val sound = lines.firstOrNull { it.contains("Stream #") && it.contains("Audio:") }
    val audio = sound != null
    // the file's own tags come before its streams: "    title           : ..."
    val head = lines.takeWhile { !it.contains("Stream #") }
    fun tag(name: String) = head.firstNotNullOfOrNull { Regex("""^\s+$name\s*:\s(.*)$""", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1)?.trim() }.orEmpty()
    val cover = lines.any { it.contains("Stream #") && it.contains("Video:") && it.contains("attached pic") }
    val codec = sound?.let { Regex("""Audio: (\w+)""").find(it)?.groupValues?.get(1) }.orEmpty()
    return MediaInfo(duration, w, hh, fps, audio, tag("title"), tag("artist"), cover, codec)
}

/** First ffmpeg that runs: [custom] if set, else on PATH or where winget puts it. */
expect fun findFfmpeg(custom: String): String?

/**
 * Runs ffmpeg with [args] (no program name). [onTime] gets the output seconds written so far.
 * Returns null on success, otherwise the end of ffmpeg's log. Cancelling the coroutine stops ffmpeg.
 */
expect suspend fun runFfmpeg(args: List<String>, dir: String? = null, onTime: (Double) -> Unit = {}): String?

expect suspend fun probeMedia(path: String): MediaInfo?

/**
 * Loudness outline of a file's sound: [perSecond] peak values (0..1) for each second. Given the file's [duration], a long
 * one is read in a few pieces side by side; [onPart] gets what is known so far now and then (the rest still 0).
 */
expect suspend fun audioPeaks(path: String, perSecond: Int, duration: Double = 0.0, onPart: (FloatArray) -> Unit = {}): FloatArray?

/**
 * Decoded pictures of [path] from source second [start] for [length] source seconds, timed by [pts] (an ffmpeg setpts expression),
 * fitted inside [width]x[height] (clear around it), [fps] per second. [next] gives null at the end.
 * With [inputRate] above 0, [path] is a numbered PNG sequence (%05d) at that rate, transparency kept.
 */
expect class FrameReader(path: String, start: Double, length: Double, pts: String, width: Int, height: Int, fps: Int, inputRate: Int = 0) {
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

/** A film strip of a video for the timeline: [frames] one every [step] source seconds from its start. */
class Strip(val step: Double, val frames: List<ImageBitmap>) {
    /** The frame nearest source second [t]. */
    fun at(t: Double) = frames[(t / step).roundToInt().coerceIn(0, frames.size - 1)]
}

/**
 * A film strip of [path] ([length] seconds): about [count] [w]x[h] pictures spread over it. Only key frames
 * are decoded, so even a long video takes a moment.
 */
expect suspend fun videoStrip(path: String, length: Double, w: Int, h: Int, count: Int): Strip?

/** One picture at source second [t], fitted inside [w]x[h]. */
fun videoFrame(path: String, t: Double, w: Int, h: Int): ImageBitmap? {
    val r = FrameReader(path, t, 0.5, "PTS-STARTPTS", w, h, 30)
    try {
        return r.next()
    } finally {
        r.close()
    }
}

/** x264 at a quick setting: works everywhere, used when the computer's video chip can't encode. */
val X264_ARGS = listOf("-c:v", "libx264", "-preset", "veryfast", "-crf", "20", "-pix_fmt", "yuv420p")

private var encoderArgs: List<String>? = null

/**
 * H.264 encoder arguments: the computer's video chip (Intel, NVIDIA or AMD) when one works, several times
 * faster than the processor at the same quality; otherwise [X264_ARGS]. Tried once, then remembered.
 */
suspend fun h264Args(): List<String> {
    encoderArgs?.let { return it }
    val chips = if (ON_ANDROID) listOf(
        // the phone's video chip through Android's MediaCodec; it takes a bit rate rather than a quality
        listOf("-c:v", "h264_mediacodec", "-ndk_codec", "1", "-b:v", "16M", "-pix_fmt", "nv12"),
    ) else listOf(
        listOf("-c:v", "h264_qsv", "-preset", "faster", "-global_quality", "23", "-pix_fmt", "nv12"),
        listOf("-c:v", "h264_nvenc", "-preset", "p4", "-rc", "vbr", "-cq", "23", "-b:v", "0", "-pix_fmt", "yuv420p"),
        listOf("-c:v", "h264_amf", "-quality", "balanced", "-rc", "cqp", "-qp_i", "21", "-qp_p", "23", "-pix_fmt", "nv12"),
    )
    val test = listOf("-f", "lavfi", "-i", "testsrc2=size=1920x1080:rate=30", "-t", "0.3")
    val found = chips.firstOrNull { runFfmpeg(test + it + listOf("-f", "null", "-")) == null }
    return (found ?: X264_ARGS).also { encoderArgs = it }
}
