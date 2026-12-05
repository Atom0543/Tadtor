package app.tadtor.audio

import androidx.compose.ui.graphics.Color
import app.tadtor.MixPart
import app.tadtor.Store
import app.tadtor.TItem
import app.tadtor.nowMillis
import kotlinx.serialization.Serializable

/**
 * A piece of sound on a timeline: source seconds [inS]..[outS] of asset [src] (whose full length is
 * [srcLen]), starting at timeline second [at] on row [lane].
 */
@Serializable
data class AudioClip(
    val id: String,
    val src: String,
    val name: String,
    val inS: Double,
    val outS: Double,
    val srcLen: Double,
    val at: Double,
    val lane: Int = 0,
    val volume: Float = 1f,
    val fadeIn: Double = 0.0,
    val fadeOut: Double = 0.0,
    val muted: Boolean = false,
    val speed: Float = 1f,
) {
    val length get() = (outS - inS) / speed
    val end get() = at + length
}

/** An audio project: the clips plus the tags written into the exported file. */
@Serializable
data class AudioDoc(
    val clips: List<AudioClip> = emptyList(),
    val title: String = "",
    val artist: String = "",
    val album: String = "",
)

private var idCounter = 0
fun newId(): String = nowMillis().toString(36) + (idCounter++).toString(36)

fun List<AudioClip>.update(id: String, f: (AudioClip) -> AudioClip) = map { if (it.id == id) f(it) else it }

/** Pulls the left edge by [dl] and the right edge by [dr] timeline seconds. */
fun AudioClip.trimmed(dl: Double, dr: Double) = copy(inS = inS + dl * speed, at = at + dl, outS = outS + dr * speed)

/** Cuts the clip under timeline second [t] in two; prefers [preferred]. Returns the new list and the right half's id. */
fun List<AudioClip>.splitAt(t: Double, preferred: String?): Pair<List<AudioClip>, String>? {
    fun inside(c: AudioClip) = t > c.at + .05 && t < c.end - .05
    val c = firstOrNull { it.id == preferred && inside(it) } ?: firstOrNull { inside(it) } ?: return null
    val cut = c.inS + (t - c.at) * c.speed
    val right = c.copy(id = newId(), inS = cut, at = t, fadeIn = 0.0)
    return flatMap { if (it.id == c.id) listOf(c.copy(outS = cut, fadeOut = 0.0), right) else listOf(it) } to right.id
}

/** Inputs and mix parts for ffmpeg; muted clips are left out. [inputs] gains each new file's path. */
fun List<AudioClip>.mixParts(projectId: String, inputs: MutableList<String>): List<MixPart> = filter { !it.muted }.map { c ->
    val path = Store.assetPath(projectId, c.src)
    var i = inputs.indexOf(path)
    if (i < 0) { inputs += path; i = inputs.size - 1 }
    MixPart(i, c.inS, c.outS, c.at, c.volume, c.fadeIn, c.fadeOut, c.speed)
}

fun AudioClip.toItem(color: Color, peaks: FloatArray?) =
    TItem(id, at, length, color, name, leftRoom = inS / speed, rightRoom = (srcLen - outS) / speed, peaks = peaks, peaksPerSec = PEAKS_PER_SEC, peaksFrom = inS, speed = speed, muted = muted)

const val PEAKS_PER_SEC = 50

val soundExts = listOf("mp3", "wav", "m4a", "aac", "flac", "ogg", "opus", "wma", "mp4", "mov", "mkv", "webm", "avi")
