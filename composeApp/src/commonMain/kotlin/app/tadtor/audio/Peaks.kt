package app.tadtor.audio

import app.tadtor.Store
import app.tadtor.audioPeaks
import app.tadtor.readBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlin.math.roundToInt

/**
 * Loudness outlines of a project's sound files, kept in the project beside them (a byte a value): an hour-long file is
 * read once, not every time the project opens. Imported files never change, so a kept outline stays right.
 */
object Peaks {
    private fun file(projectId: String, src: String) = Path(Store.projectDir(projectId), "cache", "$src.outline")

    // what versions up to 0.2.26 kept: high notes were missing from it, so it is read again once and this one goes
    private fun old(projectId: String, src: String) = Path(Store.projectDir(projectId), "cache", "$src.peaks")

    /** The outline of asset [src] ([duration] seconds long), kept or read now; while reading, [onPart] gets what is known so far. */
    suspend fun of(projectId: String, src: String, duration: Double, onPart: (FloatArray) -> Unit = {}): FloatArray? {
        val f = file(projectId, src)
        val kept = withContext(Dispatchers.IO) {
            if (SystemFileSystem.exists(f)) runCatching { readBytes(f.toString()) }.getOrNull() else null
        }
        if (kept != null && kept.isNotEmpty()) return FloatArray(kept.size) { (kept[it].toInt() and 0xFF) / 255f }
        val p = audioPeaks(Store.assetPath(projectId, src), PEAKS_PER_SEC, duration, onPart) ?: return null
        withContext(Dispatchers.IO) {
            runCatching { Store.writeBytes(f, ByteArray(p.size) { (p[it].coerceIn(0f, 1f) * 255f).roundToInt().toByte() }) }
            runCatching { SystemFileSystem.delete(old(projectId, src), mustExist = false) }
        }
        return p
    }
}
