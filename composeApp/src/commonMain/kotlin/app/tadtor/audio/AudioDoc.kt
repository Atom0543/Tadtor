package app.tadtor.audio

import androidx.compose.ui.graphics.Color
import app.tadtor.MixPart
import app.tadtor.Store
import app.tadtor.TItem
import app.tadtor.nowMillis
import kotlinx.serialization.Serializable
import kotlin.math.abs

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
    val vol: List<VolKey> = emptyList(),
) {
    val length get() = (outS - inS) / speed
    val end get() = at + length
}

/**
 * An audio project: the clips plus the tags written into the exported file. [mode] is [AUDIO_ADVANCED] (a timeline of many sounds)
 * or [AUDIO_SIMPLE] (one song cut at its head and tail: its one clip sits at 0 and keeps its own tags and cover when saved).
 */
@Serializable
data class AudioDoc(
    val clips: List<AudioClip> = emptyList(),
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val mode: Int = AUDIO_ADVANCED,
)

// how an audio project is edited; projects made before there was a choice are advanced
const val AUDIO_ADVANCED = 0
const val AUDIO_SIMPLE = 1

private var idCounter = 0
fun newId(): String = nowMillis().toString(36) + (idCounter++).toString(36)

fun List<AudioClip>.update(id: String, f: (AudioClip) -> AudioClip) = map { if (it.id == id) f(it) else it }

/** Pulls the left edge by [dl] and the right edge by [dr] timeline seconds. */
fun AudioClip.trimmed(dl: Double, dr: Double) = copy(inS = inS + dl * speed, at = at + dl, outS = outS + dr * speed)

/** A volume point of a sound clip: at source second [s] it is [v] loud (1 = as recorded). Between points it slides straight. */
@Serializable
data class VolKey(val s: Double, val v: Float)

/** Seconds into the clip (on the timeline) where volume point [k] sits. */
fun AudioClip.volT(k: VolKey) = (k.s - inS) / speed

/** Volume [t] seconds into the clip: the points when there are any, otherwise [AudioClip.volume]. */
fun AudioClip.volumeAt(t: Double): Float {
    if (vol.isEmpty()) return volume
    val s = inS + t * speed
    if (s <= vol.first().s) return vol.first().v
    if (s >= vol.last().s) return vol.last().v
    val i = vol.indexOfLast { it.s <= s }
    val a = vol[i]
    val b = vol[i + 1]
    return a.v + (b.v - a.v) * ((s - a.s) / (b.s - a.s)).toFloat()
}

/** Index of the volume point [t] seconds into the clip, or -1. */
fun AudioClip.volKeyAt(t: Double) = vol.indexOfFirst { abs(volT(it) - t) < 1 / 120.0 }

/** Adds a volume point [t] seconds into the clip, holding the volume heard there. */
fun AudioClip.addVolKey(t: Double): AudioClip =
    if (volKeyAt(t) >= 0) this else copy(vol = (vol + VolKey(inS + t * speed, volumeAt(t))).sortedBy { it.s })

/** Removes the volume point [t] seconds in; when the last one goes, the clip keeps its loudness. */
fun AudioClip.removeVolKey(t: Double): AudioClip {
    val i = volKeyAt(t)
    return if (i < 0) this else if (vol.size == 1) copy(vol = emptyList(), volume = vol[0].v) else copy(vol = vol.filterIndexed { j, _ -> j != i })
}

/** Sets the volume [t] seconds in: the whole clip without points, else the point there (between points nothing changes). */
fun AudioClip.setVolumeAt(t: Double, v: Float): AudioClip {
    if (vol.isEmpty()) return copy(volume = v)
    val i = volKeyAt(t)
    return if (i < 0) this else copy(vol = vol.mapIndexed { j, k -> if (j == i) k.copy(v = v) else k })
}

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
    MixPart(i, c.inS, c.outS, c.at, c.volume, c.fadeIn, c.fadeOut, c.speed, c.vol.map { c.volT(it) to it.v })
}

fun AudioClip.toItem(color: Color, peaks: FloatArray?) =
    TItem(id, at, length, color, name, leftRoom = inS / speed, rightRoom = (srcLen - outS) / speed, peaks = peaks, peaksPerSec = PEAKS_PER_SEC, srcFrom = inS, speed = speed, muted = muted,
        marks = vol.map { volT(it) }.filter { it >= 0 && it <= length }, gain = vol.map { volT(it) to it.v })

const val PEAKS_PER_SEC = 50

val soundExts = listOf("mp3", "wav", "m4a", "aac", "flac", "ogg", "opus", "wma", "mp4", "mov", "mkv", "webm", "avi")
