package app.tadtor.video

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventType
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
import kotlin.math.pow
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

const val ZOOM_MIN = .25f
const val ZOOM_MAX = 8f

/** How far a [sw]x[sh] frame may be moved off the middle of a [w]x[h] preview: no further than its edges reach in. */
private fun keepPan(pan: Offset, w: Float, h: Float, sw: Float, sh: Float): Offset {
    val pad = 24f
    val mx = max(0f, (sw - w) / 2f + pad)
    val my = max(0f, (sh - h) / 2f + pad)
    return Offset(pan.x.coerceIn(-mx, mx), pan.y.coerceIn(-my, my))
}

/** Scale and top-left of a [cw]x[ch] frame in a [w]x[h] preview, zoomed [zoom] times (1 fits it) and moved [pan] off the middle. */
fun previewPlace(w: Float, h: Float, cw: Int, ch: Int, zoom: Float, pan: Offset): Pair<Float, Offset> {
    val pad = 24f
    val scale = min((w - pad * 2) / cw, (h - pad * 2) / ch) * zoom
    val p = keepPan(pan, w, h, cw * scale, ch * scale)
    return scale to Offset((w - cw * scale) / 2f + p.x, (h - ch * scale) / 2f + p.y)
}

/** The zoom and pan after zooming [z] times more about point [c]: the part of the frame under [c] stays there. */
internal fun zoomAbout(w: Float, h: Float, cw: Int, ch: Int, zoom: Float, pan: Offset, z: Float, c: Offset): Pair<Float, Offset> {
    val (s, o) = previewPlace(w, h, cw, ch, zoom, pan)
    val nz = (zoom * z).coerceIn(ZOOM_MIN, ZOOM_MAX)
    val ns = s * nz / zoom
    val no = c - (c - o) / s * ns
    return nz to keepPan(no - Offset((w - cw * ns) / 2f, (h - ch * ns) / 2f), w, h, cw * ns, ch * ns)
}

/**
 * The frame at timeline second [t]: [base] (the main clip's picture; during a transition [next] is the incoming one's) with the overlays on top.
 * Overlays can be picked (Ctrl adds to the selection; the empty frame picks [BG_ID]), dragged, resized at a corner and rotated with the top knob;
 * changes are made at [t], so animated overlays get a key there. Grouped overlays move together.
 * The view is zoomed [zoom] times and moved [pan] off the middle, and [onView] asks for another: the wheel and two
 * fingers zoom, and a drag where there is no overlay moves it.
 * [clip] is the selected main clip seen as an overlay: it is moved, sized and turned the same way, under every overlay.
 */
@Composable
fun VideoPreview(
    doc: VideoDoc,
    t: Double,
    base: ImageBitmap?,
    next: ImageBitmap?,
    images: Map<String, ImageBitmap>,
    art: OverlayArt,
    selected: Set<String>,
    clip: Overlay?,
    zoom: Float,
    pan: Offset,
    modifier: Modifier,
    onSelect: (id: String?, additive: Boolean) -> Unit,
    onView: (zoom: Float, pan: Offset) -> Unit,
    onPreview: (List<Overlay>) -> Unit,
    onCommit: () -> Unit,
) {
    val docNow by rememberUpdatedState(doc)
    val tNow by rememberUpdatedState(t)
    val selNow by rememberUpdatedState(selected)
    val clipNow by rememberUpdatedState(clip)
    val zoomNow by rememberUpdatedState(zoom)
    val panNow by rememberUpdatedState(pan)
    BoxWithConstraints(modifier.background(Color(0xFF0C0D10)).clipToBounds()) {
        val (cw, ch) = doc.canvas
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val (scale, origin) = previewPlace(w, h, cw, ch, zoom, pan)
        Canvas(
            Modifier.fillMaxSize().pointerInput(w, h, cw, ch) {
                // the wheel zooms about the pointer
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.first()
                        if (ev.type != PointerEventType.Scroll || c.scrollDelta.y == 0f) continue
                        val (nz, np) = zoomAbout(w, h, cw, ch, zoomNow, panNow, 1.15f.pow(-c.scrollDelta.y), c.position)
                        onView(nz, np)
                        ev.changes.forEach { it.consume() }
                    }
                }
            }.pointerInput(w, h, cw, ch) {
                /** Two fingers zoom and move the view, or one moves it, until all are lifted. */
                suspend fun AwaitPointerEventScope.moveView() {
                    var z = zoomNow
                    var p = panNow
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.none { it.pressed }) break
                        val (nz, np) = zoomAbout(w, h, cw, ch, z, p, ev.calculateZoom(), ev.calculateCentroid())
                        // kept to where the frame can go, so moving back starts right away
                        val (s, o) = previewPlace(w, h, cw, ch, nz, np + ev.calculatePan())
                        z = nz
                        p = o - Offset((w - cw * s) / 2f, (h - ch * s) / 2f)
                        onView(z, p)
                        ev.changes.forEach { it.consume() }
                    }
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val (scale, origin) = previewPlace(w, h, cw, ch, zoomNow, panNow)
                    val grab = 10.dp.toPx() / scale
                    val additive = currentEvent.keyboardModifiers.isCtrlPressed
                    val p0 = (down.position - origin) / scale
                    val d0 = docNow
                    val now = tNow
                    val showing = (listOfNotNull(clipNow?.copy(lane = Int.MIN_VALUE)) + d0.overlays).filter { now >= it.at && now < it.end }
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
                    // no overlay under the finger: the drag moves the view
                    val o = target ?: return@awaitEachGesture moveView()
                    val rt = now - o.at
                    val k0 = o.stateAt(rt)
                    val mates = if (o.gid.isNotEmpty()) d0.overlays.filter { it.gid == o.gid } else listOf(o)
                    val anchor = Offset(k0.x, k0.y) + rot(Offset(-corner.x * k0.w / 2f, -corner.y * k0.h / 2f), k0.rotation)
                    var moved = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        // a second finger before anything moved: the two zoom the view instead
                        if (!moved && ev.changes.count { it.pressed } >= 2) { moveView(); break }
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
                    drawMain(doc, doc.mainAt(t), base, next, cw.toFloat(), ch.toFloat(), t)
                    drawOverlays(doc, t, images, art)
                }
            }
            if (BG_ID in selected) drawRect(Palette.accent, origin, androidx.compose.ui.geometry.Size(sw, sh), style = Stroke(2.dp.toPx()))
            val all = listOfNotNull(clip) + doc.overlays
            for (m in all.filter { it.id in selected && t >= it.at && t < it.end }) {
                val pts = corners(m.stateAt(t - m.at)).map { origin + it.first * scale }
                val outline = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }
                drawPath(outline, Palette.accent, style = Stroke(1.5.dp.toPx()))
            }
            val o = all.firstOrNull { it.id == selected.singleOrNull() && t >= it.at && t < it.end }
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
