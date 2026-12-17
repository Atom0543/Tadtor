package app.tadtor.video

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.runtime.Composable
import app.tadtor.tr
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

const val TR_NONE = 0
const val TR_FADE = 1
const val TR_BLACK = 2
const val TR_WHITE = 3
const val TR_WIPE_L = 4
const val TR_WIPE_R = 5
const val TR_SLIDE_L = 6
const val TR_SLIDE_R = 7
const val TR_CIRCLE = 8
const val TR_CLOCK = 9
const val TR_ZOOM = 10
const val TR_COUNT = 11

/** ffmpeg's xfade name of each transition. */
val xfadeNames = listOf("", "fade", "fadeblack", "fadewhite", "wipeleft", "wiperight", "slideleft", "slideright", "circleopen", "radial", "zoomin")

@Composable
fun transitionNames() = listOf(
    tr("ไม่มี", "None"), tr("จางซ้อน", "Fade"), tr("ผ่านสีดำ", "Through black"), tr("ผ่านสีขาว", "Through white"),
    tr("กวาดไปซ้าย", "Wipe left"), tr("กวาดไปขวา", "Wipe right"), tr("เลื่อนไปซ้าย", "Slide left"), tr("เลื่อนไปขวา", "Slide right"),
    tr("วงกลมเปิด", "Circle open"), tr("กวาดแบบนาฬิกา", "Clock wipe"), tr("ซูมเข้า", "Zoom in"),
)

private fun smooth(e0: Float, e1: Float, x: Float): Float {
    val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** [content] drawn at [alpha] as one picture, so its own layers do not show through each other. */
private fun DrawScope.faded(alpha: Float, w: Float, h: Float, content: DrawScope.() -> Unit) {
    if (alpha <= 0f) return
    if (alpha >= 1f) { content(); return }
    drawContext.canvas.saveLayer(Rect(0f, 0f, w, h), Paint().apply { this.alpha = alpha })
    content()
    drawContext.canvas.restore()
}

/** [content] kept only where [mask] is opaque. */
private fun DrawScope.masked(mask: Brush, w: Float, h: Float, content: DrawScope.() -> Unit) {
    drawContext.canvas.saveLayer(Rect(0f, 0f, w, h), Paint())
    content()
    drawRect(mask, Offset.Zero, Size(w, h), blendMode = BlendMode.DstIn)
    drawContext.canvas.restore()
}

/**
 * Clip [a] turning into clip [b] by transition [type], [q] of the way (0 all [a], 1 all [b]), over a [w]x[h] area.
 * Each draws itself whole, background included. The maths is ffmpeg's xfade (whose progress p runs 1 to 0, so
 * p = 1 - q), so an export done by ffmpeg looks like this.
 */
fun DrawScope.drawTransition(type: Int, q: Float, w: Float, h: Float, a: DrawScope.() -> Unit, b: DrawScope.() -> Unit) {
    val p = 1f - q
    if (type == TR_FADE) {
        a()
        faded(q, w, h, b)
    } else if (type == TR_BLACK || type == TR_WHITE) {
        // xfade: p * mix(a, c, s1) + (1 - p) * mix(c, b, s2); here c, then a, then b laid over it in those shares
        val s1 = smooth(.8f, 1f, p)
        val s2 = smooth(.2f, 1f, p)
        val ka = p * s1
        val kb = (1 - p) * (1 - s2)
        drawRect(if (type == TR_BLACK) Color.Black else Color.White, Offset.Zero, Size(w, h))
        faded(if (kb >= 1f) 0f else ka / (1 - kb), w, h, a)
        faded(kb, w, h, b)
        // ffmpeg's white is Y 255 and its black Y 0 in a 16..235 picture: past white by about 23 steps and past
        // black by about 19, which shows while they mix; black is taken away by adding to the picture turned over
        val extra = (1 - ka - kb) * (if (type == TR_WHITE) 23.3f else 18.6f) / 255f
        if (type == TR_BLACK) drawRect(Color.White, Offset.Zero, Size(w, h), blendMode = BlendMode.Difference)
        drawRect(Color.White.copy(alpha = extra), Offset.Zero, Size(w, h), blendMode = BlendMode.Plus)
        if (type == TR_BLACK) drawRect(Color.White, Offset.Zero, Size(w, h), blendMode = BlendMode.Difference)
    } else if (type == TR_WIPE_L) {
        a()
        clipRect(w * p, 0f, w, h) { b() }
    } else if (type == TR_WIPE_R) {
        a()
        clipRect(0f, 0f, w * q, h) { b() }
    } else if (type == TR_SLIDE_L) {
        clipRect(0f, 0f, w, h) {
            translate(-w * q, 0f) { a() }
            translate(w * p, 0f) { b() }
        }
    } else if (type == TR_SLIDE_R) {
        clipRect(0f, 0f, w, h) {
            translate(w * q, 0f) { a() }
            translate(-w * p, 0f) { b() }
        }
    } else if (type == TR_CIRCLE) {
        // b shows where smoothstep(d / z + 3 (p - .5)) is low, d the distance from the middle
        val z = hypot(w / 2, h / 2)
        val stops = (0..32).map { k -> val f = k / 32f; f to Color.Black.copy(alpha = 1f - smooth(0f, 1f, f + 3 * (p - .5f))) }
        a()
        masked(Brush.radialGradient(*stops.toTypedArray(), center = Offset(w / 2, h / 2), radius = z), w, h, b)
    } else if (type == TR_CLOCK) {
        // b shows where smoothstep(angle - (p - .5) 2.5 pi) is high, the angle from straight down towards the right
        val stops = (0..72).map { k ->
            val f = k / 72f
            val th = f * 2 * PI.toFloat()
            val ang = atan2(cos(th), sin(th))
            f to Color.Black.copy(alpha = smooth(0f, 1f, ang - (p - .5f) * PI.toFloat() * 2.5f))
        }
        a()
        masked(Brush.sweepGradient(*stops.toTypedArray(), center = Offset(w / 2, h / 2)), w, h, b)
    } else if (type == TR_ZOOM) {
        // a grows from the middle (halfway, all of it is its middle pixel) while b comes in over it
        val zf = smooth(.5f, 1f, p)
        val s = 1f / max(zf, 1e-4f)
        clipRect(0f, 0f, w, h) { withTransform({ scale(s, s, Offset(w / 2 + .5f, h / 2 + .5f)) }) { a() } }
        faded(1f - smooth(0f, .5f, p), w, h, b)
    } else {
        if (q < .5f) a() else b()
    }
}

/**
 * The main row over a [w]x[h] area: the background, clip [MainAt.a] (its colour, or [pa] fitted in), and during
 * a transition clip [MainAt.b] showing [pb] coming in. Past the clips, the background alone.
 */
fun DrawScope.drawMain(doc: VideoDoc, m: MainAt?, pa: ImageBitmap?, pb: ImageBitmap?, w: Float, h: Float, t: Double) {
    fun DrawScope.one(c: VClip?, start: Double, pic: ImageBitmap?) {
        drawRect(Color(doc.background.toInt()), Offset.Zero, Size(w, h))
        if (c == null) return
        fun DrawScope.picture(alpha: Float) {
            if (c.kind == CLIP_COLOR) drawRect(Color(c.color.toInt()), Offset.Zero, Size(w, h), alpha = alpha)
            pic?.let { drawFitted(it, w, h, c.look, alpha) }
        }
        if (!c.moves) { picture(1f); return }
        val (cw, ch) = doc.canvas
        val sc = w / cw
        val local = t - start
        val k = c.track(start, cw, ch).stateAt(local)
        val bw = k.w * sc
        val bh = k.h * sc
        val (effect, p) = effectAt(c.animIn, c.animOut, c.animDur, local, c.length)
        val fx = animFx(effect, p, bw, bh)
        val mv = moveMotion(c.move, local, min(c.moveDur.toDouble(), c.length), w, h)
        val pivot = Offset(k.x * sc, k.y * sc)
        val alpha = k.opacity * fx.alpha
        clipRect(0f, 0f, w, h) {
            withTransform({
                translate(fx.dx, fx.dy)
                rotate(k.rotation, pivot)
                if (fx.turn != 0f) rotate(fx.turn, if (fx.fromTop) Offset(pivot.x, pivot.y - bh / 2) else pivot)
                scale((if (k.flipH) -1f else 1f) * fx.sx * k.w / cw, (if (k.flipV) -1f else 1f) * fx.sy * k.h / ch, pivot)
                translate(pivot.x - w / 2, pivot.y - h / 2)
            }) {
                // the camera move and a wipe stay inside the clip's own box
                clipRect(0f, 0f, w * fx.reveal, h) {
                    withTransform({
                        translate(mv.dx, mv.dy)
                        if (mv.turn != 0f) rotate(mv.turn, Offset(w / 2, h / 2))
                        scale(mv.sx, mv.sy, Offset(w / 2, h / 2))
                    }) { picture(alpha) }
                }
            }
        }
    }
    val b = m?.b
    if (m == null || b == null) one(m?.a, m?.aStart ?: 0.0, pa) else drawTransition(b.trans, m.q, w, h, { one(m.a, m.aStart, pa) }, { one(b, m.bStart, pb) })
}
