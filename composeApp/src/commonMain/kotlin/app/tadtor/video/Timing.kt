package app.tadtor.video

import app.tadtor.MixPart
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.round

/** A point of a speed curve: at [p] (0..1 along the clip's source part) it plays [v] times as fast. */
@Serializable
data class SpeedPt(val p: Float, val v: Float)

/** Where a reversed clip came from: file [src], whose seconds [from]..[to] were reversed, [srcLen] long. */
@Serializable
data class Rev(val src: String, val from: Double, val to: Double, val srcLen: Double)

const val SPEED_MIN = .1f
const val SPEED_MAX = 10f

/** The curve's pieces in source seconds past inS: start, end, speed at both ends, and timeline seconds before it. */
private class Piece(val s0: Double, val s1: Double, val v0: Double, val v1: Double, val t0: Double) {
    // speed changes by [b] per source second, so time to reach s is ln(v(s)/v0)/b
    val b = if (s1 - s0 < 1e-9) 0.0 else (v1 - v0) / (s1 - s0)
    fun time(s: Double) = if (abs(b) < 1e-6) (s - s0) / v0 else ln((v0 + b * (s - s0)) / v0) / b
    fun source(t: Double) = s0 + if (abs(b) < 1e-6) v0 * t else v0 * (exp(b * t) - 1) / b
    val length get() = time(s1)
}

private fun VClip.pieces(): List<Piece> {
    val span = outS - inS
    val out = ArrayList<Piece>()
    var t = 0.0
    for (k in 0 until curve.size - 1) {
        val a = curve[k]
        val z = curve[k + 1]
        val p = Piece(a.p * span, z.p * span, a.v.toDouble(), z.v.toDouble(), t)
        out += p
        t += p.length
    }
    return out
}

val VClip.curved get() = curve.size >= 2

/** Timeline seconds from the clip's start until source second [s]. */
fun VClip.timeAt(s: Double): Double {
    val u = s - inS
    if (!curved) return u / speed
    if (u <= 0) return u / curve.first().v
    val ps = pieces()
    for (p in ps) if (u <= p.s1) return p.t0 + p.time(u)
    val last = ps.last()
    return last.t0 + last.length + (u - last.s1) / curve.last().v
}

/** Source second shown [t] timeline seconds into the clip. */
fun VClip.srcAt(t: Double): Double {
    if (!curved) return inS + t * speed
    if (t <= 0) return inS + t * curve.first().v
    val ps = pieces()
    for (p in ps) if (t <= p.t0 + p.length) return inS + p.source(t - p.t0)
    val last = ps.last()
    return inS + last.s1 + (t - last.t0 - last.length) * curve.last().v
}

/** Plain decimal for ffmpeg expressions. */
private fun dec(d: Double): String {
    val n = round(abs(d) * 1e6).toLong()
    val s = "${n / 1000000}.${(n % 1000000).toString().padStart(6, '0')}"
    return if (d < 0) "-$s" else s
}

/**
 * ffmpeg setpts expression for this clip's pictures read from source second [from] on: each frame's
 * timeline time, starting at 0. Quoted, ready to follow "setpts=".
 */
fun VClip.ptsExpr(from: Double): String {
    if (!curved) return "(PTS-STARTPTS)/$speed"
    val ps = pieces()
    // x: source seconds past inS; each piece's own formula, the last speed past the end
    val last = ps.last()
    var e = "${dec(last.t0 + last.length)}+(ld(0)-${dec(last.s1)})/${dec(last.v1)}"
    for (p in ps.reversed()) {
        val f = if (abs(p.b) < 1e-6) "${dec(p.t0)}+(ld(0)-${dec(p.s0)})/${dec(p.v0)}" else "${dec(p.t0)}+log((${dec(p.v0)}+${dec(p.b)}*(ld(0)-${dec(p.s0)}))/${dec(p.v0)})/${dec(p.b)}"
        e = "if(lt(ld(0),${dec(p.s1)}),$f,$e)"
    }
    return "'st(0,(PTS-STARTPTS)*TB+${dec(from - inS)});($e-${dec(timeAt(from))})/TB'"
}

/**
 * The clip's own sound as a mix part starting at timeline second [at]. A curved clip's sound goes in
 * short steps (about half a second each), each at its own steady speed.
 */
fun VClip.soundPart(input: Int, at: Double): MixPart {
    if (!curved) return MixPart(input, inS, outS, at, volume, 0.0, 0.0, speed)
    val len = length
    val n = ceil(len / .5).toInt().coerceIn(1, 200)
    val steps = (0 until n).map { j ->
        val t0 = len * j / n
        val t1 = len * (j + 1) / n
        val s0 = srcAt(t0)
        val s1 = min(outS, srcAt(t1))
        (s0 - inS) to ((s1 - s0) / (t1 - t0)).toFloat()
    }
    return MixPart(input, inS, outS, at, volume, steps = steps)
}

/** Seconds of source past either end the clip can be stretched into, in timeline seconds. */
fun VClip.roomBefore() = inS / (if (curved) curve.first().v else speed)
fun VClip.roomAfter() = (srcLen - outS) / (if (curved) curve.last().v else speed)

/** The clip cut at [t] timeline seconds into it; a curve is shared out so the speed carries on across the cut. */
fun VClip.cutAt(t: Double, rightId: String): Pair<VClip, VClip> {
    val cut = srcAt(t)
    if (!curved) return copy(outS = cut) to copy(id = rightId, inS = cut)
    val q = ((cut - inS) / (outS - inS)).toFloat()
    val v = speedAtP(q)
    val left = curve.filter { it.p < q }.map { it.copy(p = it.p / q) } + SpeedPt(1f, v)
    val right = listOf(SpeedPt(0f, v)) + curve.filter { it.p > q }.map { it.copy(p = (it.p - q) / (1 - q)) }
    return copy(outS = cut, curve = left) to copy(id = rightId, inS = cut, curve = right)
}

/** Speed at [p] (0..1 along the source part). */
fun VClip.speedAtP(p: Float): Float {
    if (!curved) return speed
    for (k in 0 until curve.size - 1) {
        val a = curve[k]
        val z = curve[k + 1]
        if (p <= z.p) return if (z.p - a.p < 1e-6) z.v else a.v + (z.v - a.v) * ((p - a.p) / (z.p - a.p)).coerceIn(0f, 1f)
    }
    return curve.last().v
}

/**
 * Trimmed by [dl] timeline seconds at the start and stretched by [dr] at the end. A curve is cut to the new part
 * (past its ends it holds the end speed), so the edge stays where it was dragged.
 */
fun VClip.trimmedBy(dl: Double, dr: Double): VClip {
    val a = srcAt(dl)
    val b = srcAt(length + dr)
    if (!curved) return copy(inS = a, outS = b)
    val span = outS - inS
    val qa = ((a - inS) / span).toFloat()
    val qb = ((b - inS) / span).toFloat()
    val mid = curve.filter { it.p > qa && it.p < qb }.map { it.copy(p = (it.p - qa) / (qb - qa)) }
    return copy(inS = a, outS = b, curve = listOf(SpeedPt(0f, speedAtP(qa))) + mid + SpeedPt(1f, speedAtP(qb)))
}
