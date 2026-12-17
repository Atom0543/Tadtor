package app.tadtor.video

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.tadtor.audio.AudioClip
import app.tadtor.OverlayArt
import app.tadtor.TextSpec
import app.tadtor.image.ImageDoc
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

const val ASPECT_16_9 = 0
const val ASPECT_9_16 = 1
const val ASPECT_1_1 = 2
// any shape, [VideoDoc.ratioW]:[VideoDoc.ratioH]
const val ASPECT_CUSTOM = 3
// takes the shape of the first video put in the video row; 16:9 until then
const val ASPECT_SOURCE = 4

/** Frame size for an aspect at a resolution given by its short side (720, 1080). */
fun frameSize(aspect: Int, short: Int): Pair<Int, Int> {
    val long = short * 16 / 9
    return if (aspect == ASPECT_9_16) short to long else if (aspect == ASPECT_1_1) short to short else long to short
}

/** The project shape for a [w]x[h] picture: a named shape when it is one (or within 1%), else its own reduced ratio. */
fun shapeFor(w: Int, h: Int): Triple<Int, Int, Int> {
    val r = w.toFloat() / h.coerceAtLeast(1)
    if (kotlin.math.abs(r - 16f / 9f) < .016f) return Triple(ASPECT_16_9, 16, 9)
    if (kotlin.math.abs(r - 9f / 16f) < .006f) return Triple(ASPECT_9_16, 9, 16)
    if (kotlin.math.abs(r - 1f) < .01f) return Triple(ASPECT_1_1, 1, 1)
    var a = w
    var b = h
    while (b != 0) { val t = a % b; a = b; b = t }
    val g = a.coerceAtLeast(1)
    return Triple(ASPECT_CUSTOM, w / g, h / g)
}

/** A shape written as "16:9", "W:H" or "source" (anything else is 16:9): its aspect code and ratio. */
fun parseShape(s: String?): Triple<Int, Int, Int> {
    if (s == "source") return Triple(ASPECT_SOURCE, 16, 9)
    val parts = s?.split(":")?.mapNotNull { it.trim().toIntOrNull() }
    if (parts == null || parts.size != 2 || parts[0] <= 0 || parts[1] <= 0) return Triple(ASPECT_16_9, 16, 9)
    return shapeFor(parts[0], parts[1])
}

/** Frame size for shape [rw]:[rh] (kept within 1:4 and 4:1) with [short] pixels on its short side, even numbers. */
fun ratioSize(rw: Int, rh: Int, short: Int): Pair<Int, Int> {
    val r = (rw.toFloat() / rh.coerceAtLeast(1)).coerceIn(.25f, 4f)
    return if (r >= 1f) ((short * r).roundToInt() / 2 * 2) to short else short to ((short / r).roundToInt() / 2 * 2)
}

const val CLIP_VIDEO = 0
const val CLIP_IMAGE = 1
const val CLIP_COLOR = 2

/** A piece of the main track. Its timeline length is source [inS]..[outS] at [speed] (or along [curve]); pictures and plain [color] slides use 0..duration. */
@Serializable
data class VClip(
    val id: String,
    val src: String,
    val name: String,
    val kind: Int,
    val inS: Double,
    val outS: Double,
    val srcLen: Double,
    val hasAudio: Boolean = false,
    val speed: Float = 1f,
    val volume: Float = 1f,
    val muted: Boolean = false,
    val cutout: String = "",
    val cutFrom: Double = 0.0,
    val cutFps: Int = 0,
    val color: Long = 0xFFFFFFFF,
    // two or more points: the speed changes along the clip and [speed] is not used
    val curve: List<SpeedPt> = emptyList(),
    // set while the clip plays backwards: [src] is then a reversed copy
    val rev: Rev? = null,
    // how the clip before turns into this one ([TR_NONE]: a cut), and for how many seconds the two overlap
    val trans: Int = TR_NONE,
    val transDur: Double = .5,
    // its light and colour
    val look: Look = PLAIN_LOOK,
    // where its picture sits in the frame, as an overlay's keys (seconds from the clip's start); none: filling the frame
    val keys: List<Key> = emptyList(),
    val keyed: Boolean = false,
    @Transient val draft: Key? = null,
    // entrance and exit effects, as an overlay's, and a ready-made camera move: a zoom or a pan takes [moveDur]
    // seconds from the clip's start and then holds, a punch is quick, a shake goes on through the whole clip
    val animIn: Int = ANIM_NONE,
    val animOut: Int = ANIM_NONE,
    val animDur: Float = .5f,
    val move: Int = MOVE_NONE,
    val moveDur: Float = 3f,
) {
    val length get() = timeAt(outS)
}

/** A main clip as an overlay starting at timeline second [start] in a [cw]x[ch] frame, so it moves, keys and eases as one does. */
fun VClip.track(start: Double, cw: Int, ch: Int) = Overlay(
    id, src, name, start, length, keys.ifEmpty { listOf(Key(0.0, cw / 2f, ch / 2f, cw.toFloat(), ch.toFloat())) },
    keyed = keyed, draft = draft, animIn = animIn, animOut = animOut, animDur = animDur,
)

/** This clip placed and keyed as [o] says, in a [cw]x[ch] frame. A single key that fills the frame is no key at all. */
fun VClip.fromTrack(o: Overlay, cw: Int, ch: Int): VClip {
    val k = o.keys.singleOrNull()
    val filling = !o.keyed && k != null && abs(k.x - cw / 2f) < .5f && abs(k.y - ch / 2f) < .5f && abs(k.w - cw) < .5f && abs(k.h - ch) < .5f &&
        k.rotation == 0f && k.opacity == 1f && !k.flipH && !k.flipV
    return copy(keys = if (filling) emptyList() else o.keys, keyed = o.keyed, draft = o.draft, animIn = o.animIn, animOut = o.animOut, animDur = o.animDur)
}

/** Whether it moves or sits anywhere but filling the frame: then ffmpeg cannot put it together alone. */
val VClip.moves get() = keys.isNotEmpty() || animIn != ANIM_NONE || animOut != ANIM_NONE || move != MOVE_NONE

const val EASE_LINEAR = 0
const val EASE_IN = 1
const val EASE_OUT = 2
const val EASE_IN_OUT = 3
const val EASE_CUSTOM = 4

/**
 * An overlay's state at time [t] (seconds from the overlay's start), in frame pixels of the
 * 1080-based canvas. [ease] shapes the change from this key to the next; a custom ease is the
 * cubic bezier (0,0) ([c1x],[c1y]) ([c2x],[c2y]) (1,1). Flips switch at the key, they do not blend.
 */
@Serializable
data class Key(
    val t: Double,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val rotation: Float = 0f,
    val opacity: Float = 1f,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val ease: Int = EASE_LINEAR,
    val c1x: Float = .42f,
    val c1y: Float = 0f,
    val c2x: Float = .58f,
    val c2y: Float = 1f,
)

const val OV_PICTURE = 0
const val OV_TEXT = 1
const val OV_STICKER = 2
const val OV_VIDEO = 3

/** Selection id of the frame's background (its colour is picked on the right). */
const val BG_ID = "bg"

/** Selection id of the join into a main clip, followed by that clip's id: its transition is picked on the right. */
const val JOIN = "join:"

const val ANIM_NONE = 0
const val ANIM_FADE = 1
const val ANIM_SLIDE = 2
const val ANIM_POP = 3
const val ANIM_WIPE = 4
const val ANIM_TYPE = 5
const val ANIM_ZOOM_IN = 6
const val ANIM_ZOOM_OUT = 7
const val ANIM_SPIN = 8
const val ANIM_DROP = 9
const val ANIM_LEFT = 10
const val ANIM_RIGHT = 11
const val ANIM_FLIP = 12
const val ANIM_SWING = 13
const val ANIM_ELASTIC = 14
const val ANIM_COUNT = 15

// a ready-made camera move on a main clip
const val MOVE_NONE = 0
const val MOVE_ZOOM_IN = 1
const val MOVE_ZOOM_OUT = 2
const val MOVE_PAN_LEFT = 3
const val MOVE_PAN_RIGHT = 4
const val MOVE_PAN_UP = 5
const val MOVE_PAN_DOWN = 6
const val MOVE_PUNCH = 7
const val MOVE_SHAKE = 8
const val MOVE_COUNT = 9

// a motion that repeats all the time the overlay shows (ready-made, no keys needed)
const val LOOP_NONE = 0
const val LOOP_BOUNCE = 1
const val LOOP_SPIN = 2
const val LOOP_PULSE = 3
const val LOOP_WIGGLE = 4
const val LOOP_FLOAT = 5
const val LOOP_SHAKE = 6
const val LOOP_SWING = 7
const val LOOP_BLINK = 8
const val LOOP_JELLY = 9
const val LOOP_SWAY = 10
const val LOOP_HEART = 11
const val LOOP_ORBIT = 12
const val LOOP_TADA = 13
const val LOOP_FLIP = 14
const val LOOP_FLASH = 15
const val LOOP_RAINBOW = 16
const val LOOP_COUNT = 17

/**
 * Something over the video from timeline second [at] for [length] seconds, on row [lane] (higher rows on top):
 * a picture ([src]), a text ([text]), a built-in sticker ([sticker] in [tint]) or a video ([src], played from source second [inS] of [srcLen], with its own sound when [hasAudio]).
 * With one key it stands still; with more it moves between them. [group] keeps the image project it was made
 * from (its layers' pictures copied into this project) so it can be split back into separate pictures.
 * Overlays sharing a non-empty [gid] are grouped: picked and moved together.
 * [animIn]/[animOut] are entrance and exit effects lasting [animDur] seconds. [loop] is a motion repeated
 * the whole time it shows, one round every second divided by [loopSpeed].
 */
@Serializable
data class Overlay(
    val id: String,
    val src: String,
    val name: String,
    val at: Double,
    val length: Double,
    val keys: List<Key>,
    val lane: Int = 0,
    val lockRatio: Boolean = true,
    val group: ImageDoc? = null,
    val kind: Int = OV_PICTURE,
    val text: TextSpec? = null,
    val sticker: String = "",
    val tint: Long = 0xFFFFFFFF,
    val gid: String = "",
    val animIn: Int = ANIM_NONE,
    val animOut: Int = ANIM_NONE,
    val animDur: Float = .5f,
    val loop: Int = LOOP_NONE,
    val loopSpeed: Float = 1f,
    val inS: Double = 0.0,
    val srcLen: Double = 0.0,
    val hasAudio: Boolean = false,
    val keyed: Boolean = false,
    // light and colour of a picture or video
    val look: Look = PLAIN_LOOK,
    // a change made between keys, shown at its own moment but not kept until a key is added there
    @Transient val draft: Key? = null,
) {
    val end get() = at + length
    /** Keyframed: the user placed keys, so edits make keys instead of changing the whole overlay. */
    val animated get() = keyed || keys.size > 1
}


const val LIB_VIDEO = 0
const val LIB_PICTURE = 1
const val LIB_SOUND = 2

/**
 * A file brought into the project, kept on the media shelf even after its clips are deleted.
 * [length] is 0 for pictures; [extracted] marks the sound pulled out of a video (its [src] is that video).
 */
@Serializable
data class MediaItem(val src: String, val name: String, val kind: Int, val length: Double = 0.0, val hasAudio: Boolean = false, val extracted: Boolean = false)

@Serializable
data class VideoDoc(
    val aspect: Int = ASPECT_16_9,
    // the shape when [aspect] is [ASPECT_CUSTOM]
    val ratioW: Int = 16,
    val ratioH: Int = 9,
    val fps: Int = 30,
    val clips: List<VClip> = emptyList(),
    val overlays: List<Overlay> = emptyList(),
    val audio: List<AudioClip> = emptyList(),
    val background: Long = 0xFF000000,
    val library: List<MediaItem> = emptyList(),
    /** The cover: the frame at this timeline second, or a picture of its own ([coverPic]); neither set (-1, "") picks one itself. */
    val coverAt: Double = -1.0,
    val coverPic: String = "",
    val subs: List<Sub> = emptyList(),
    val subStyle: TextSpec = DEFAULT_SUB_STYLE,
    // where subtitles sit: their middle at this share of the height
    val subY: Float = .86f,
) {
    /** The shelf: [library] plus what older projects only have on the timeline. */
    val shelf: List<MediaItem> get() {
        val videos = clips.filter { it.kind == CLIP_VIDEO }.map { it.src }.toSet()
        val found = clips.filter { it.kind == CLIP_VIDEO }.map { MediaItem(it.src, it.name, LIB_VIDEO, it.srcLen, it.hasAudio) } +
            clips.filter { it.kind == CLIP_IMAGE }.map { MediaItem(it.src, it.name, LIB_PICTURE) } +
            overlays.filter { it.kind == OV_PICTURE && it.group == null }.map { MediaItem(it.src, it.name, LIB_PICTURE) } +
            overlays.filter { it.kind == OV_VIDEO }.map { MediaItem(it.src, it.name, LIB_VIDEO, it.srcLen, it.hasAudio) } +
            audio.map { MediaItem(it.src, it.name, LIB_SOUND, it.srcLen, true, it.src in videos) }
        return (library + found).distinctBy { it.kind to it.src }
    }
    /** This project with [items] added to the shelf. */
    fun shelve(items: List<MediaItem>) = copy(library = (library + items).distinctBy { it.kind to it.src })

    /** Canvas size: the frame at 1080. */
    val canvas get() = frameSize(1080)

    /** Frame size of this project with [short] pixels on its short side. */
    fun frameSize(short: Int): Pair<Int, Int> =
        if (aspect == ASPECT_CUSTOM) ratioSize(ratioW, ratioH, short) else frameSize(if (aspect == ASPECT_SOURCE) ASPECT_16_9 else aspect, short)

    /** The shape as people write it: 16:9, 9:16, 1:1 or its own W:H. */
    val shapeName get() = if (aspect == ASPECT_9_16) "9:16" else if (aspect == ASPECT_1_1) "1:1" else if (aspect == ASPECT_CUSTOM) "$ratioW:$ratioH" else "16:9"

    /**
     * This project in shape [a] ([rw]:[rh] for [ASPECT_CUSTOM]). Things on top keep their place relative to the
     * frame (a logo in the corner stays in the corner) and their size.
     */
    fun reshaped(a: Int, rw: Int, rh: Int): VideoDoc {
        val (ow, oh) = canvas
        val next = copy(aspect = a, ratioW = rw, ratioH = rh)
        val (nw, nh) = next.canvas
        if (ow == nw && oh == nh) return next
        val sx = nw.toFloat() / ow
        val sy = nh.toFloat() / oh
        return next.copy(overlays = overlays.map { o -> o.copy(keys = o.keys.map { k -> k.copy(x = k.x * sx, y = k.y * sy) }, draft = o.draft?.let { k -> k.copy(x = k.x * sx, y = k.y * sy) }) }).let { d ->
            // a moved main clip keeps its place and size relative to the frame
            val zx = nw.toFloat() / ow
            val zy = nh.toFloat() / oh
            d.copy(clips = clips.map { c -> c.copy(keys = c.keys.map { k -> k.copy(x = k.x * zx, y = k.y * zy, w = k.w * zx, h = k.h * zy) }, draft = null) })
        }
    }
    /**
     * Seconds main clip [i] overlaps the one before it: its transition's length, but never more than half of
     * either clip, so a clip always shows on its own between its two transitions.
     */
    fun overlap(i: Int): Double {
        if (i <= 0 || i >= clips.size || clips[i].trans == TR_NONE) return 0.0
        return minOf(clips[i].transDur, clips[i - 1].length / 2, clips[i].length / 2)
    }
    val mainLength get() = clips.sumOf { it.length } - clips.indices.sumOf { overlap(it) }
    val length get() = maxOf(mainLength, overlays.maxOfOrNull { it.end } ?: 0.0, audio.maxOfOrNull { it.end } ?: 0.0)

    /** Where each main clip starts on the timeline: where the one before ends, less their overlap. */
    fun starts(): List<Double> {
        var end = 0.0
        return clips.mapIndexed { i, c -> (end - overlap(i)).also { end = it + c.length } }
    }

    /** The main row at timeline second [t], null past its end. */
    fun mainAt(t: Double): MainAt? {
        val s = starts()
        for (i in clips.indices) {
            if (t >= s[i] + clips[i].length) continue
            val j = i + 1
            if (j < clips.size && t >= s[j]) return MainAt(clips[i], s[i], clips[j], s[j], ((t - s[j]) / overlap(j)).toFloat().coerceIn(0f, 1f))
            return MainAt(clips[i], s[i])
        }
        return null
    }

    /** The main clip playing at timeline second [t] (during a transition, the one going out) and its start, null past the end. */
    fun clipAt(t: Double): Pair<VClip, Double>? = mainAt(t)?.let { it.a to it.aStart }
}

/** The main row at one moment: clip [a] from [aStart], and while a transition runs, clip [b] from [bStart] coming in, [q] of the way (0..1). */
class MainAt(val a: VClip, val aStart: Double, val b: VClip? = null, val bStart: Double = 0.0, val q: Float = 0f)

/** Point on the cubic bezier through (0,0) (x1,y1) (x2,y2) (1,1) whose x is [u]; returns its y. */
fun bezier(x1: Float, y1: Float, x2: Float, y2: Float, u: Float): Float {
    fun at(a: Float, b: Float, s: Float): Float { val r = 1 - s; return 3 * r * r * s * a + 3 * r * s * s * b + s * s * s }
    var lo = 0f
    var hi = 1f
    var s = u
    repeat(30) {
        val x = at(x1, x2, s)
        if (abs(x - u) < 1e-5f) return at(y1, y2, s)
        if (x < u) lo = s else hi = s
        s = (lo + hi) / 2
    }
    return at(y1, y2, s)
}

fun eased(k: Key, u: Float): Float =
    if (k.ease == EASE_IN) bezier(.42f, 0f, 1f, 1f, u)
    else if (k.ease == EASE_OUT) bezier(0f, 0f, .58f, 1f, u)
    else if (k.ease == EASE_IN_OUT) bezier(.42f, 0f, .58f, 1f, u)
    else if (k.ease == EASE_CUSTOM) bezier(k.c1x, k.c1y, k.c2x, k.c2y, u)
    else u

private fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f

/** The overlay's state at [t] seconds from its start. */
fun Overlay.stateAt(t: Double): Key {
    if (draft != null && abs(draft.t - t) < 1 / 120.0) return draft.copy(t = t)
    val first = keys.first()
    if (keys.size == 1 || t <= first.t) return first.copy(t = t)
    val last = keys.last()
    if (t >= last.t) return last.copy(t = t)
    val i = keys.indexOfLast { it.t <= t }
    val a = keys[i]
    val b = keys[i + 1]
    val f = eased(a, ((t - a.t) / (b.t - a.t)).toFloat())
    return a.copy(
        t = t, x = lerp(a.x, b.x, f), y = lerp(a.y, b.y, f), w = lerp(a.w, b.w, f), h = lerp(a.h, b.h, f),
        rotation = lerp(a.rotation, b.rotation, f), opacity = lerp(a.opacity, b.opacity, f).coerceIn(0f, 1f),
    )
}

/** Index of the key at [t] (within half a frame at 60 fps), or -1. */
fun Overlay.keyAt(t: Double) = keys.indexOfFirst { abs(it.t - t) < 1 / 120.0 }

/**
 * Applies [f] at [t]. A still overlay changes as a whole; an animated one changes the key at [t].
 * Between keys nothing is recorded: the change waits as a [Overlay.draft] until a key is added there.
 */
fun Overlay.edit(t: Double, f: (Key) -> Key): Overlay {
    if (!animated) return copy(keys = listOf(f(keys[0])))
    val i = keyAt(t)
    if (i >= 0) return copy(keys = keys.mapIndexed { j, k -> if (j == i) f(k) else k })
    return copy(draft = f(stateAt(t)).copy(t = t))
}

/** Adds a key at [t] holding the current state (with any waiting change); on a still overlay this first key starts the animation. */
fun Overlay.addKey(t: Double): Overlay =
    if (!animated) copy(keyed = true, keys = listOf(keys[0].copy(t = t)), draft = null)
    else if (keyAt(t) >= 0) this
    else copy(keys = (keys + stateAt(t)).sortedBy { it.t }, draft = null)

/** Removes the key at [t]; removing the only key makes the overlay still again. */
fun Overlay.removeKey(t: Double): Overlay {
    val i = keyAt(t)
    return if (i < 0) this
    else if (keys.size == 1) copy(keyed = false)
    else copy(keys = keys.filterIndexed { j, _ -> j != i })
}

/** Draws a picture inside [w]x[h], keeping its shape, centred, with light and colour [look]. */
fun DrawScope.drawFitted(img: ImageBitmap, w: Float, h: Float, look: Look = PLAIN_LOOK, alpha: Float = 1f) {
    val s = min(w / img.width, h / img.height)
    val dw = img.width * s
    val dh = img.height * s
    drawLooked(img, IntOffset(((w - dw) / 2).roundToInt(), ((h - dh) / 2).roundToInt()), IntSize(dw.roundToInt().coerceAtLeast(1), dh.roundToInt().coerceAtLeast(1)), alpha, look)
}

private fun backOut(p: Float): Float {
    val c1 = 1.70158f
    val q = p - 1f
    return 1f + (c1 + 1f) * q * q * q + c1 * q * q
}

/**
 * How an effect or motion moves an item: shift ([dx], [dy]), turn in degrees (about its top when [fromTop], else its middle),
 * stretch ([sx], [sy]), see-through ([alpha]), how much shows ([reveal]) and where a rainbow is round the colour wheel ([hue], 0..2).
 */
class Motion(
    val dx: Float = 0f, val dy: Float = 0f, val turn: Float = 0f, val sx: Float = 1f, val sy: Float = 1f, val alpha: Float = 1f, val fromTop: Boolean = false,
    // how much of it shows, from the left (0..1), and where a rainbow is round the colour wheel (0..2)
    val reveal: Float = 1f, val hue: Float = 0f,
)

private val still = Motion()

/** Loop motion [loop] of a [w]x[h] item, [s] rounds in (one round is one second at normal speed). */
fun loopMotion(loop: Int, s: Double, w: Float, h: Float): Motion {
    val wave = sin(2 * PI * s).toFloat()
    val wave2 = sin(4 * PI * s).toFloat()
    return if (loop == LOOP_BOUNCE) {
        // up and down, a little squashed where it lands
        val up = abs(sin(PI * s)).toFloat()
        val squash = max(0f, .2f - up) / .2f * .08f
        Motion(dy = -up * h * .25f, sx = 1f + squash, sy = 1f - squash)
    } else if (loop == LOOP_SPIN) Motion(turn = 360f * (s - floor(s)).toFloat())
    else if (loop == LOOP_PULSE) max(0f, wave2).let { Motion(sx = 1f + .12f * it, sy = 1f + .12f * it) }
    else if (loop == LOOP_WIGGLE) Motion(turn = 10f * wave2)
    else if (loop == LOOP_FLOAT) Motion(dy = -wave * h * .08f)
    else if (loop == LOOP_SHAKE) Motion(dx = sin(12 * PI * s).toFloat() * w * .03f)
    else if (loop == LOOP_SWING) Motion(turn = 16f * wave, fromTop = true)
    else if (loop == LOOP_BLINK) Motion(alpha = .3f + .35f * (1f + cos(2 * PI * s).toFloat()))
    else if (loop == LOOP_JELLY) Motion(sx = 1f + .1f * wave2, sy = 1f - .1f * wave2)
    else if (loop == LOOP_SWAY) Motion(dx = wave * w * .15f)
    else if (loop == LOOP_HEART) {
        // two quick beats, then a rest
        val f = (s - floor(s)).toFloat()
        val beat = max(0f, sin(f * 2 * PI.toFloat() * 3.3f)) * (if (f < .3f) 1f else if (f < .6f) .7f else 0f)
        Motion(sx = 1f + .14f * beat, sy = 1f + .14f * beat)
    } else if (loop == LOOP_ORBIT) Motion(dx = cos(2 * PI * s).toFloat() * w * .12f, dy = sin(2 * PI * s).toFloat() * h * .12f)
    else if (loop == LOOP_TADA) {
        // grows, shakes, settles; then waits
        val f = (s - floor(s)).toFloat()
        val on = f < .6f
        val g = if (on) 1f + .1f * sin(f / .6f * PI.toFloat()) else 1f
        Motion(sx = g, sy = g, turn = if (on) 8f * sin(f * 40f) * sin(f / .6f * PI.toFloat()) else 0f)
    } else if (loop == LOOP_FLIP) Motion(sx = cos(2 * PI * s).toFloat())
    else if (loop == LOOP_FLASH) Motion(alpha = if ((s * 2 - floor(s * 2)) < .5) 1f else .15f)
    else if (loop == LOOP_RAINBOW) Motion(hue = ((s - floor(s)) * 2).toFloat())
    else still
}

private fun bounceOut(p: Float): Float {
    val n = 7.5625f
    val d = 2.75f
    return if (p < 1 / d) n * p * p
    else if (p < 2 / d) (p - 1.5f / d).let { n * it * it + .75f }
    else if (p < 2.5f / d) (p - 2.25f / d).let { n * it * it + .9375f }
    else (p - 2.625f / d).let { n * it * it + .984375f }
}

private fun elasticOut(p: Float): Float =
    if (p <= 0f) 0f else if (p >= 1f) 1f else 2f.pow(-10f * p) * sin((p * 10f - .75f) * (2f * PI.toFloat() / 3f)) + 1f

/**
 * Entrance effect [effect] of a [w]x[h] item, [p] of the way in (0 hidden, 1 in place); an exit runs it backwards.
 * The typewriter is done by the caller for texts, and is a wipe for anything else.
 */
fun animFx(effect: Int, p: Float, w: Float, h: Float): Motion {
    val e = 1f - (1f - p) * (1f - p) * (1f - p)
    return if (effect == ANIM_FADE) Motion(alpha = p)
    else if (effect == ANIM_SLIDE) Motion(dy = (1f - e) * h * .8f, alpha = p)
    else if (effect == ANIM_POP) (.3f + .7f * backOut(p)).let { Motion(sx = it, sy = it, alpha = min(1f, p * 3f)) }
    else if (effect == ANIM_WIPE || effect == ANIM_TYPE) Motion(reveal = e)
    else if (effect == ANIM_ZOOM_IN) (.1f + .9f * e).let { Motion(sx = it, sy = it, alpha = p) }
    else if (effect == ANIM_ZOOM_OUT) (1f + 1.5f * (1f - e)).let { Motion(sx = it, sy = it, alpha = p) }
    else if (effect == ANIM_SPIN) (.2f + .8f * e).let { Motion(turn = -(1f - e) * 360f, sx = it, sy = it, alpha = p) }
    else if (effect == ANIM_DROP) Motion(dy = -(1f - bounceOut(p)) * h * 1.2f, alpha = min(1f, p * 4f))
    else if (effect == ANIM_LEFT) Motion(dx = -(1f - e) * w * .8f, alpha = p)
    else if (effect == ANIM_RIGHT) Motion(dx = (1f - e) * w * .8f, alpha = p)
    else if (effect == ANIM_FLIP) Motion(sx = e, alpha = min(1f, p * 2f))
    else if (effect == ANIM_SWING) Motion(turn = -70f * (1f - backOut(p)), fromTop = true, alpha = min(1f, p * 2f))
    else if (effect == ANIM_ELASTIC) elasticOut(p).let { Motion(sx = it, sy = it) }
    else still
}

/**
 * Ready-made camera move [move] over a [w]x[h] picture, [t] seconds into its clip. A zoom or a pan takes [dur]
 * seconds and then holds; a punch pushes in over the first moment; a shake goes on for as long as the clip, at
 * the same pace on a long clip as on a short one.
 */
fun moveMotion(move: Int, t: Double, dur: Double, w: Float, h: Float): Motion {
    val big = 1.15f
    val u = if (dur > 0) (t / dur).toFloat().coerceIn(0f, 1f) else 1f
    return if (move == MOVE_ZOOM_IN) (1f + .15f * u).let { Motion(sx = it, sy = it) }
    else if (move == MOVE_ZOOM_OUT) (big - .15f * u).let { Motion(sx = it, sy = it) }
    else if (move == MOVE_PAN_LEFT) Motion(dx = (.06f - .12f * u) * w, sx = big, sy = big)
    else if (move == MOVE_PAN_RIGHT) Motion(dx = (-.06f + .12f * u) * w, sx = big, sy = big)
    else if (move == MOVE_PAN_UP) Motion(dy = (.06f - .12f * u) * h, sx = big, sy = big)
    else if (move == MOVE_PAN_DOWN) Motion(dy = (-.06f + .12f * u) * h, sx = big, sy = big)
    else if (move == MOVE_PUNCH) {
        // a quick push in over the first .36 s, then held
        val f = (t / .36).toFloat().coerceIn(0f, 1f)
        (1f + .2f * f * f * (3f - 2f * f)).let { Motion(sx = it, sy = it) }
    } else if (move == MOVE_SHAKE) {
        // a few jolts a second (about 9, 7 and 5 a second on its three wobbles): slow enough to still read as a
        // shake in a 30 fps preview
        val s = (t * 8.0).toFloat()
        Motion(dx = sin(s * 7.1f) * w * .015f, dy = cos(s * 5.3f) * h * .015f, turn = sin(s * 3.7f) * .8f, sx = 1.08f, sy = 1.08f)
    } else still
}

/** The entrance or exit effect playing at [local] seconds into an item [length] long, and how far along it is. */
fun effectAt(animIn: Int, animOut: Int, animDur: Float, local: Double, length: Double): Pair<Int, Float> {
    val dur = min(animDur.toDouble(), length / 2)
    return if (animIn != ANIM_NONE && local < dur) animIn to (local / dur).toFloat().coerceIn(0f, 1f)
    else if (animOut != ANIM_NONE && length - local < dur) animOut to ((length - local) / dur).toFloat().coerceIn(0f, 1f)
    else ANIM_NONE to 1f
}

/** Where a video overlay's current frame sits in the picture map. */
val Overlay.videoKey get() = "@$id"

/** The picture an overlay shows, [chars] characters of it for a typewriter text. */
fun Overlay.art(images: Map<String, ImageBitmap>, art: OverlayArt, chars: Int = -1): ImageBitmap? =
    if (kind == OV_TEXT && text != null) art.text(text, chars)
    else if (kind == OV_STICKER) art.sticker(sticker, tint)
    else if (kind == OV_VIDEO) images[videoKey]
    else images[src]

/** Draws the overlays showing at timeline second [t], in canvas pixels (the caller scales). */
fun DrawScope.drawOverlays(doc: VideoDoc, t: Double, images: Map<String, ImageBitmap>, art: OverlayArt) {
    for (o in doc.overlays.filter { t >= it.at && t < it.end }.sortedBy { it.lane }) {
        val local = t - o.at
        val (effect, p) = effectAt(o.animIn, o.animOut, o.animDur, local, o.length)
        val typing = effect == ANIM_TYPE && o.kind == OV_TEXT && o.text != null
        val img = o.art(images, art, if (typing) (o.text!!.text.length * p).toInt() else -1) ?: continue
        val k = o.stateAt(local)
        // a typing text shows its letters one by one instead of being wiped in
        val fx = if (typing) still else animFx(effect, p, k.w, k.h)
        val m = if (o.loop != LOOP_NONE) loopMotion(o.loop, local * o.loopSpeed, k.w, k.h) else still
        val alpha = k.opacity * fx.alpha * m.alpha
        val reveal = fx.reveal
        val pivot = Offset(k.x, k.y)
        val top = Offset(k.x, k.y - k.h / 2)
        withTransform({
            translate(m.dx + fx.dx, m.dy + fx.dy)
            rotate(k.rotation, pivot)
            if (m.turn != 0f) rotate(m.turn, if (m.fromTop) top else pivot)
            if (fx.turn != 0f) rotate(fx.turn, if (fx.fromTop) top else pivot)
            scale((if (k.flipH) -1f else 1f) * fx.sx * m.sx, (if (k.flipV) -1f else 1f) * fx.sy * m.sy, pivot)
        }) {
            val left = k.x - k.w / 2
            val top = k.y - k.h / 2
            clipRect(left, top - 1f, left + k.w * reveal, top + k.h + 1f) {
                drawLooked(img, IntOffset(left.roundToInt(), top.roundToInt()), IntSize(k.w.roundToInt().coerceAtLeast(1), k.h.roundToInt().coerceAtLeast(1)), alpha, if (o.loop == LOOP_RAINBOW) o.look.copy(wash = m.hue * 180f) else o.look)
            }
        }
    }
    drawSubs(doc, t, art)
}

/** One subtitle: [text] shown from timeline second [at] for [length] seconds. */
@Serializable
data class Sub(val id: String, val at: Double, val length: Double, val text: String) {
    val end get() = at + length
}

/** Subtitle look when a project has none set: bold white with a black outline. */
val DEFAULT_SUB_STYLE = TextSpec("", "Anuphan", 64f, bold = true, stroke = 5f)

/** The subtitle showing at timeline second [t], if any. */
fun VideoDoc.subAt(t: Double) = subs.lastOrNull { t >= it.at && t < it.end }

/** Draws the subtitle showing at [t] in canvas pixels: centred across, its middle at [VideoDoc.subY] of the height, wrapped to 86% of the width. */
fun DrawScope.drawSubs(doc: VideoDoc, t: Double, art: OverlayArt) {
    val s = doc.subAt(t) ?: return
    if (s.text.isBlank()) return
    val (cw, ch) = doc.canvas
    val img = art.text(doc.subStyle.copy(text = s.text, wrap = cw * .86f)) ?: return
    drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset((cw / 2f - img.width / 2f).roundToInt(), (ch * doc.subY - img.height / 2f).roundToInt()), IntSize(img.width, img.height))
}


