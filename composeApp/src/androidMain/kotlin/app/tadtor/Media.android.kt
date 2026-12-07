package app.tadtor

import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The app carries its own ffmpeg, built for Android with the phone's video chip (MediaCodec). It sits with the
 * app's native libraries as libffmpeg.so, the one place Android lets an app run a program from.
 */
actual fun findFfmpeg(custom: String): String? =
    File(Droid.context.applicationInfo.nativeLibraryDir, "libffmpeg.so").absolutePath.takeIf { runs(it) }

/** Plays the sound ffmpeg makes from [args]: stereo 16-bit at 44.1 kHz into an AudioTrack. */
actual class SoundPlayer actual constructor(args: List<String>) {
    private val rate = 44100
    private val track: AudioTrack? = runCatching {
        val min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(maxOf(min, rate))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }.getOrNull()
    private val p: Process? = if (ffmpegExe == null || track == null) null else ProcessBuilder(
        command("-loglevel", "error", args = args + listOf("-f", "s16le", "-ac", "2", "-ar", "$rate", "-")),
    ).redirectError(discard).start()
    @Volatile private var stopped = false

    init {
        val t = track
        val proc = p
        if (t != null && proc != null) {
            Thread {
                t.play()
                val buf = ByteArray(8192)
                proc.inputStream.use { s ->
                    while (!stopped) {
                        val n = s.fill(buf)
                        if (n <= 0) break
                        t.write(buf, 0, n - n % 4)
                    }
                }
                if (!stopped) t.stop() // plays out what is queued, then stops
            }.apply { isDaemon = true }.start()
        }
    }

    actual val position: Double get() = (track?.playbackHeadPosition ?: 0).toLong().and(0xFFFFFFFFL) / rate.toDouble()

    actual fun stop() {
        stopped = true
        p?.destroyForcibly()
        track?.let { runCatching { it.pause(); it.flush(); it.release() } }
    }
}

// BGRA bytes read as little-endian ints are Android's 0xAARRGGBB colours; setPixels and getPixels deal in
// straight (not premultiplied) alpha, as ffmpeg does, and convert for the bitmap themselves.

internal actual fun bgraBitmap(bytes: ByteArray, w: Int, h: Int): ImageBitmap {
    val px = IntArray(w * h)
    ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(px)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bmp.setPixels(px, 0, w, 0, 0, w, h)
    return bmp.asImageBitmap()
}

internal actual fun bgraBytes(frame: ImageBitmap, w: Int, h: Int): ByteArray {
    val px = IntArray(w * h)
    frame.asAndroidBitmap().getPixels(px, 0, w, 0, 0, w, h)
    val out = ByteBuffer.allocate(w * h * 4).order(ByteOrder.LITTLE_ENDIAN)
    out.asIntBuffer().put(px)
    return out.array()
}
