package app.tadtor.video

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import app.tadtor.OverlayArt
import app.tadtor.Palette
import androidx.compose.ui.input.pointer.isCtrlPressed
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val DRAG_NONE = 0
private const val DRAG_MOVE = 1
private const val DRAG_RESIZE = 2
private const val DRAG_ROTATE = 3

private fun corners(k: Key): List<Pair<Offset, Offset>> = listOf(Offset(-1f, -1f), Offset(1f, -1f), Offset(1f, 1f), Offset(-1f, 1f)).map { s ->
    Offset(k.x, k.y) + rot(Offset(s.x * k.w / 2f, s.y * k.h / 2f), k.rotation) to s
}

private fun hit(k: Key, p: Offset): Boolean {
    val q = rot(p - Offset(k.x, k.y), -k.rotation)
    return abs(q.x) <= k.w / 2f && abs(q.y) <= k.h / 2f
}

/** Scale and top-left of a [cw]x[ch] frame shown in a [w]x[h] preview. */
fun previewFit(w: Float, h: Float, cw: Int, ch: Int): Pair<Float, Offset> {
    val pad = 24f
    val scale = min((w - pad * 2) / cw, (h - pad * 2) / ch)
    return scale to Offset((w - cw * scale) / 2f, (h - ch * scale) / 2f)
}

/**
 * The frame at timeline second [t]: [base] (the main clip's picture) with the overlays on top.
 * Overlays can be picked (Ctrl adds to the selection; the empty frame picks [BG_ID]), dragged, resized at a corner and rotated with the top knob;
 * changes are made at [t], so animated overlays get a key there. Grouped overlays move together.
 */
@Composable
fun VideoPreview(
    doc: VideoDoc,
    t: Double,
    base: ImageBitmap?,
    images: Map<String, ImageBitmap>,
    art: OverlayArt,
    selected: Set<String>,
    modifier: Modifier,
    onSelect: (id: String?, additive: Boolean) -> Unit,
    onPreview: (List<Overlay>) -> Unit,
    onCommit: () -> Unit,
) {
    val docNow by rememberUpdatedState(doc)
    val tNow by rememberUpdatedState(t)
    val selNow by rememberUpdatedState(selected)
    BoxWithConstraints(modifier.background(Color(0xFF0C0D10)).clipToBounds()) {
        val (cw, ch) = doc.canvas
        val (scale, origin) = previewFit(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), cw, ch)
        Canvas(
            Modifier.fillMaxSize().pointerInput(scale, origin) {
                val grab = 10.dp.toPx() / scale
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val additive = currentEvent.keyboardModifiers.isCtrlPressed
                    val p0 = (down.position - origin) / scale
                    val d0 = docNow
                    val now = tNow
                    val showing = d0.overlays.filter { now >= it.at && now < it.end }
                    val sel = showing.firstOrNull { it.id == selNow.singleOrNull() }
                    var mode = DRAG_NONE
                    var corner = Offset.Zero
                    var target: Overlay? = null
                    if (sel != null) {
                        val k = sel.stateAt(now - sel.at)
                        val top = Offset(k.x, k.y) + rot(Offset(0f, -k.h / 2f - 28.dp.toPx() / scale), k.rotation)
                        if ((p0 - top).getDistance() <= grab * 1.4f) { mode = DRAG_ROTATE; target = sel }
                        else corners(k).firstOrNull { (c, _) -> (p0 - c).getDistance() <= grab }?.let { mode = DRAG_RESIZE; corner = it.second; target = sel }
                    }
                    if (mode == DRAG_NONE) {
                        target = showing.sortedBy { it.lane }.lastOrNull { hit(it.stateAt(now - it.at), p0) }
                        mode = if (target != null) DRAG_MOVE else DRAG_NONE
                        val onFrame = p0.x >= 0 && p0.y >= 0 && p0.x <= cw && p0.y <= ch
                        val hitId = target?.id
                        if (hitId != null) onSelect(hitId, additive)
                        else if (!additive) onSelect(if (onFrame) BG_ID else null, false)
                        if (additive) return@awaitEachGesture
                    }
                    val o = target ?: return@awaitEachGesture
                    val rt = now - o.at
                    val k0 = o.stateAt(rt)
                    val mates = if (o.gid.isNotEmpty()) d0.overlays.filter { it.gid == o.gid } else listOf(o)
                    val anchor = Offset(k0.x, k0.y) + rot(Offset(-corner.x * k0.w / 2f, -corner.y * k0.h / 2f), k0.rotation)
                    var moved = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        val chg = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!chg.pressed) break
                        chg.consume()
                        val p = (chg.position - origin) / scale
                        if (!moved && (p - p0).getDistance() * scale < 2f) continue
                        moved = true
                        val next = if (mode == DRAG_MOVE) {
                            var nx = k0.x + (p.x - p0.x)
                            var ny = k0.y + (p.y - p0.y)
                            val snap = 6.dp.toPx() / scale
                            if (abs(nx - cw / 2f) < snap) nx = cw / 2f
                            if (abs(ny - ch / 2f) < snap) ny = ch / 2f
                            k0.copy(x = nx, y = ny)
                        } else if (mode == DRAG_ROTATE) {
                            val v = p - Offset(k0.x, k0.y)
                            var deg = atan2(v.y, v.x) * 180f / PI.toFloat() + 90f
                            deg = ((deg % 360f) + 360f) % 360f
                            val nearest = (deg / 90f).roundToInt() * 90f
                            if (abs(deg - nearest) < 4f) deg = nearest % 360f
                            k0.copy(rotation = deg)
                        } else {
                            val d = rot(p - anchor, -k0.rotation)
                            var nw = max(4f, corner.x * d.x)
                            var nh = max(4f, corner.y * d.y)
                            if (o.lockRatio) {
                                val s = max(4f / min(k0.w, k0.h), (corner.x * d.x * k0.w + corner.y * d.y * k0.h) / (k0.w * k0.w + k0.h * k0.h))
                                nw = k0.w * s
                                nh = k0.h * s
                            }
                            val c = anchor + rot(Offset(corner.x * nw / 2f, corner.y * nh / 2f), k0.rotation)
                            k0.copy(x = c.x, y = c.y, w = nw, h = nh)
                        }
                        if (mode == DRAG_MOVE) {
                            val dx = next.x - k0.x
                            val dy = next.y - k0.y
                            onPreview(mates.map { m ->
                                val mt = (now - m.at).coerceIn(0.0, m.length)
                                val mk = m.stateAt(mt)
                                m.edit(mt) { k -> k.copy(x = mk.x + dx, y = mk.y + dy) }
                            })
                        } else {
                            onPreview(listOf(o.edit(rt) { k -> k.copy(x = next.x, y = next.y, w = next.w, h = next.h, rotation = next.rotation) }))
                        }
                    }
                    if (moved) onCommit()
                }
            },
        ) {
            val sw = cw * scale
            val sh = ch * scale
            drawRect(Color.Black.copy(alpha = .35f), origin + Offset(0f, 6f), androidx.compose.ui.geometry.Size(sw, sh))
            clipRect(origin.x, origin.y, origin.x + sw, origin.y + sh) {
                withTransform({ translate(origin.x, origin.y); scale(scale, scale, Offset.Zero) }) {
                    drawRect(Color(doc.background.toInt()), Offset.Zero, androidx.compose.ui.geometry.Size(cw.toFloat(), ch.toFloat()))
                    doc.clipAt(t)?.first?.takeIf { it.kind == CLIP_COLOR }?.let { drawRect(Color(it.color.toInt()), Offset.Zero, androidx.compose.ui.geometry.Size(cw.toFloat(), ch.toFloat())) }
                    if (base != null) drawFitted(base, cw.toFloat(), ch.toFloat())
                    drawOverlays(doc, t, images, art)
                }
            }
            if (BG_ID in selected) drawRect(Palette.accent, origin, androidx.compose.ui.geometry.Size(sw, sh), style = Stroke(2.dp.toPx()))
            for (m in doc.overlays.filter { it.id in selected && t >= it.at && t < it.end }) {
                val pts = corners(m.stateAt(t - m.at)).map { origin + it.first * scale }
                val outline = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }
                drawPath(outline, Palette.accent, style = Stroke(1.5.dp.toPx()))
            }
            val o = doc.overlays.firstOrNull { it.id == selected.singleOrNull() && t >= it.at && t < it.end }
            if (o != null) {
                val k = o.stateAt(t - o.at)
                val pts = corners(k).map { origin + it.first * scale }
                val topMid = origin + (Offset(k.x, k.y) + rot(Offset(0f, -k.h / 2f), k.rotation)) * scale
                val knob = origin + Offset(k.x, k.y) * scale + rot(Offset(0f, -k.h / 2f * scale - 28.dp.toPx()), k.rotation)
                drawLine(Palette.accent, topMid, knob, 1.5.dp.toPx())
                for (p in pts + knob) {
                    drawCircle(Color.White, 6.dp.toPx(), p)
                    drawCircle(Palette.accent, 6.dp.toPx(), p, style = Stroke(2.dp.toPx()))
                }
            }
        }
    }
}
