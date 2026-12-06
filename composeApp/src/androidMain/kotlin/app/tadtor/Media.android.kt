package app.tadtor

import androidx.compose.ui.graphics.ImageBitmap

// Video and sound on Android come with their own engine (the phone's video chip); until then there is none,
// and the video and sound editors say so instead of opening.

private const val NO_ENGINE = "Video and sound are not on Android yet"

actual fun findFfmpeg(custom: String): String? = null

actual suspend fun runFfmpeg(args: List<String>, dir: String?, onTime: (Double) -> Unit): String? = NO_ENGINE

actual suspend fun probeMedia(path: String): MediaInfo? = null

actual suspend fun audioPeaks(path: String, perSecond: Int): FloatArray? = null

actual class FrameReader actual constructor(path: String, start: Double, length: Double, pts: String, width: Int, height: Int, fps: Int, inputRate: Int) {
    actual fun next(): ImageBitmap? = null
    actual fun close() {}
}

actual class FrameWriter actual constructor(args: List<String>, width: Int, height: Int, fps: Int) {
    actual fun write(frame: ImageBitmap) {}
    actual fun finish(): String? = NO_ENGINE
    actual fun cancel() {}
}

actual class SoundPlayer actual constructor(args: List<String>) {
    actual val position: Double get() = 0.0
    actual fun stop() {}
}

actual suspend fun videoStrip(path: String, length: Double, w: Int, h: Int, count: Int): Strip? = null
