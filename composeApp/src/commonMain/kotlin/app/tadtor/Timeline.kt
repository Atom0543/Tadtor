package app.tadtor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import kotlin.time.TimeSource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A block on a timeline lane, in timeline seconds. [leftRoom]/[rightRoom] say how far each edge may be
 * pulled outwards (the rest of the source). [peaks] draw a waveform: [peaksPerSec] values per source
 * second, [srcFrom] the source second at the block's start. A video block shows [strip] (its pictures along it), else [thumb]. [marks] are keyframe times from the start.
 * [gain] (seconds from the start, volume 0..2) draws a volume line across the block.
 */
class TItem(
    val id: String,
    val start: Double,
    val length: Double,
    val color: Color,
    val label: String,
    val leftRoom: Double,
    val rightRoom: Double,
    val peaks: FloatArray? = null,
    val peaksPerSec: Int = 0,
    val srcFrom: Double = 0.0,
    val speed: Float = 1f,
    // when the speed changes along the block: its source second this many seconds in, instead of [srcFrom] and [speed]
    val srcOf: ((Double) -> Double)? = null,
    val thumb: ImageBitmap? = null,
    val strip: Strip? = null,
    val muted: Boolean = false,
    val marks: List<Double> = emptyList(),
    val gain: List<Pair<Double, Float>> = emptyList(),
) {
    fun src(t: Double) = srcOf?.invoke(t) ?: (srcFrom + t * speed)
}

/** Turns a point on the timeline (its own coordinates) into a second and a row index, for dropping things on it; null off the rows. */
class TimelineProbe {
    var at: (Offset) -> Pair<Double, Int>? = { null }
}

/**
 * One row. Items move only between lanes of the same [kind]. A [magnetic] lane packs its items
 * end to end: dragging one reorders it instead of placing it freely. [onAdd] puts a + tile after the last item; it gets where it was clicked.
 * [onHead] turns the row's label into a cover tile showing [head] (an empty frame when null); clicking it calls [onHead].
 * [joins] puts a small tile on each join between blocks; clicking one selects its id.
 */
class TLane(
    val kind: Int, val label: String, val height: Dp, val items: List<TItem>, val magnetic: Boolean = false, val onAdd: ((Offset) -> Unit)? = null,
    val head: ImageBitmap? = null, val onHead: (() -> Unit)? = null, val joins: List<TJoin> = emptyList(),
)

/** A join between two blocks at timeline second [at], selectable as [id]; [on] when something is set there (a transition). */
class TJoin(val id: String, val at: Double, val on: Boolean)

/** How far a [Timeline] is zoomed and scrolled, so buttons beside it can [zoom] and [fit]. */
class TimelineView {
    // pixels per second (0 until the timeline is first laid out), and the scroll in pixels
    internal var pps by mutableStateOf(0f)
    internal var scrollX by mutableStateOf(0f)
    internal var scrollY by mutableStateOf(0f)
    // pixels of the time area beside the row labels (known once laid out), and the screen density
    var width by mutableStateOf(0f)
        internal set
    internal var density = 1f

    internal fun limit(v: Float) = v.coerceIn(MIN_PPS * density, MAX_PPS * density)

    /** Zooms by [factor] (above 1 closer), keeping timeline second [at] where it is on screen. */
    fun zoom(factor: Float, at: Double) {
        if (pps <= 0f) return
        val x = (at * pps).toFloat() - scrollX
        pps = limit(pps * factor)
        scrollX = max(0f, (at * pps).toFloat() - x)
    }

    /** Zooms so [length] seconds fill the view, from the start. */
    fun fit(length: Double) {
        if (width <= 0f || length <= 0) return
        pps = limit(width * .95f / length.toFloat())
        scrollX = 0f
    }
}

// zoom limits in pixels per second at density 1: far enough out to see a long recording whole, close enough for a tenth of a second
private const val MIN_PPS = .05f
private const val MAX_PPS = 600f

private const val ACT_NONE = 0
private const val ACT_SEEK = 1
private const val ACT_MOVE = 2
private const val ACT_TRIM_L = 3
private const val ACT_TRIM_R = 4
private const val ACT_REORDER = 5
private const val ACT_PAN = 6

fun fmtTime(t: Double): String {
    val tenths = (max(t, 0.0) * 10).roundToInt()
    val s = tenths / 10
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}.${tenths % 10}"
}

/** Keyframe diamonds on the timeline (the one under the playhead takes the accent colour). */
val KeyColor = Color(0xFFFFD45E)

private val steps = doubleArrayOf(.1, .2, .5, 1.0, 2.0, 5.0, 10.0, 15.0, 30.0, 60.0, 120.0, 300.0, 600.0, 900.0, 1800.0, 3600.0)

/**
 * Lanes of blocks over a time ruler, with a playhead. Drag a block to move it, its edges to trim it,
 * the ruler or the playhead line to scrub; near either side a drag scrolls the view by itself. Ctrl+click adds to the selection.
 * The wheel scrolls sideways (up and down with Shift), or the other way round when the setting says so; Ctrl+wheel zooms.
 * On a touch screen a finger on empty space scrolls and two fingers zoom. A playhead that runs out of view turns the page.
 * Drags report live (`commit` false) then once at the end (`commit` true); trim deltas are measured
 * from where the drag started.
 */
@Composable
fun Timeline(
    lanes: List<TLane>,
    playhead: Double,
    selected: Set<String>,
    probe: TimelineProbe? = null,
    view: TimelineView? = null,
    modifier: Modifier,
    onSeek: (Double) -> Unit,
    onSelect: (id: String?, additive: Boolean) -> Unit,
    onMove: (id: String, start: Double, lane: Int, commit: Boolean) -> Unit,
    onReorder: (id: String, index: Int) -> Unit,
    onTrim: (id: String, dLeft: Double, dRight: Double, commit: Boolean) -> Unit,
) {
    val dens = androidx.compose.ui.platform.LocalDensity.current.density
    val v = view ?: remember { TimelineView() }
    v.density = dens
    if (v.pps <= 0f) v.pps = 60f * dens
    var pps by v::pps
    var scrollX by v::scrollX
    var scrollY by v::scrollY
    // the block being reordered and the timeline second under the pointer
    var ghost by remember { mutableStateOf<Pair<String, Double>?>(null) }
    var hoverHead by remember { mutableStateOf(false) }
    var scrubbing by remember { mutableStateOf(false) }
    var tip by remember { mutableStateOf(false) }
    LaunchedEffect(hoverHead) { tip = false; if (hoverHead) { delay(500); tip = true } }
    val lanesNow by rememberUpdatedState(lanes)
    val playNow by rememberUpdatedState(playhead)
    val wheelPans by rememberUpdatedState(LocalSettings.current.wheelPans)
    // room for every ruler label, block name and row name on screen: with the default 8 they pushed each other out
    // and were laid out again on every frame the playhead moved
    val measurer = rememberTextMeasurer(cacheSize = 96)
    BoxWithConstraints(modifier.background(Palette.panel).clipToBounds()) {
        val labelW = with(androidx.compose.ui.platform.LocalDensity.current) { 76.dp.toPx() }
        v.width = constraints.maxWidth - labelW
        val rulerH = with(androidx.compose.ui.platform.LocalDensity.current) { 26.dp.toPx() }
        val edge = with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.toPx() }
        val addTile = with(androidx.compose.ui.platform.LocalDensity.current) { 44.dp.toPx() }
        val addGap = with(androidx.compose.ui.platform.LocalDensity.current) { 22.dp.toPx() }
        val grip = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.toPx() }
        val keyR = with(androidx.compose.ui.platform.LocalDensity.current) { 7.dp.toPx() }
        val laneHs = lanes.map { with(androidx.compose.ui.platform.LocalDensity.current) { it.height.toPx() } }
        val laneHsNow by rememberUpdatedState(laneHs)
        fun xOf(t: Double) = labelW + (t * pps).toFloat() - scrollX
        // a key at either end is pulled in past the trim grip so it is never cut off or in the way
        fun keyX(bx: Float, w: Float, m: Double) = (bx + (m * pps).toFloat()).let { if (w > (grip + keyR) * 2) it.coerceIn(bx + grip + keyR, bx + w - grip - keyR) else it }
        // a key sits mid-block, or on the volume line of a sound ([y]/[ih] the block's inner top and height)
        fun keyY(y: Float, ih: Float, item: TItem, m: Double) = item.gain.firstOrNull { abs(it.first - m) < 1e-6 }?.let { y + ih - (it.second / 2f).coerceIn(0f, 1f) * ih } ?: (y + ih / 2)
        fun tRaw(x: Float) = ((x - labelW + scrollX) / pps).toDouble()
        fun tOf(x: Float) = max(0.0, tRaw(x))
        // while playing (or after a jump), a playhead leaving the view turns the page so it shows near the left again
        val viewW = constraints.maxWidth.toFloat()
        val followPad = with(androidx.compose.ui.platform.LocalDensity.current) { 24.dp.toPx() }
        LaunchedEffect(playhead) {
            val px = xOf(playhead)
            if (!scrubbing && (px < labelW || px > viewW - followPad)) scrollX = max(0f, (playhead * pps).toFloat() - (viewW - labelW) * .15f)
        }
        fun laneTop(i: Int) = rulerH - scrollY + laneHsNow.take(i).sum()
        fun laneAt(y: Float): Int {
            var top = rulerH - scrollY
            laneHsNow.forEachIndexed { i, h -> if (y >= top && y < top + h) return i; top += h }
            return -1
        }
        probe?.at = { p -> laneAt(p.y).takeIf { p.x >= labelW && p.y >= rulerH && it >= 0 }?.let { tOf(p.x) to it } }
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull() ?: continue
                        if (ev.type == PointerEventType.Scroll) {
                            val d = ch.scrollDelta
                            if (ev.keyboardModifiers.isCtrlPressed) {
                                val t = tOf(ch.position.x)
                                pps = v.limit(pps * if (d.y < 0) 1.2f else 1 / 1.2f)
                                scrollX = max(0f, (t * pps).toFloat() - (ch.position.x - labelW))
                            } else if (abs(d.x) > abs(d.y)) {
                                // a trackpad or tilting wheel going sideways
                                scrollX = max(0f, scrollX + d.x * 40f)
                            } else if (wheelPans != ev.keyboardModifiers.isShiftPressed) {
                                scrollX = max(0f, scrollX + d.y * 40f)
                            } else {
                                val total = laneHsNow.sum()
                                scrollY = (scrollY + d.y * 40f).coerceIn(0f, max(0f, total - (size.height - rulerH)))
                            }
                            ch.consume()
                            continue
                        }
                        // resting the mouse on the playhead shows its time
                        if ((ev.type == PointerEventType.Move || ev.type == PointerEventType.Enter) && !ch.pressed) { hoverHead = ch.position.x >= labelW && abs(ch.position.x - xOf(playNow)) <= 5.dp.toPx(); continue }
                        if (ev.type == PointerEventType.Exit) { hoverHead = false; continue }
                        if (ev.type != PointerEventType.Press || !ch.pressed) continue
                        hoverHead = false
                        val p0 = ch.position
                        var action = ACT_NONE
                        var target: TItem? = null
                        var lane0 = -1
                        val additive = ev.keyboardModifiers.isCtrlPressed
                        val addLane = lanesNow.getOrNull(laneAt(p0.y))
                        if (addLane?.onAdd != null && p0.y >= rulerH) {
                            val end = xOf(addLane.items.maxOfOrNull { it.start + it.length } ?: 0.0)
                            if (p0.x > end + addGap && p0.x < end + addGap + addTile) { addLane.onAdd.invoke(p0); ch.consume(); continue }
                        }
                        if (p0.x < labelW && p0.y >= rulerH) { addLane?.onHead?.let { it(); ch.consume() }; continue }
                        if (p0.x < labelW) continue
                        // a join's tile selects the join (a bigger target for a finger)
                        val joinR = (if (ch.type == PointerType.Touch) 22 else 11).dp.toPx()
                        val jl = laneAt(p0.y)
                        val joinHit = lanesNow.getOrNull(jl)?.joins?.firstOrNull { abs(xOf(it.at) - p0.x) <= joinR && abs(laneTop(jl) + laneHsNow[jl] / 2 - p0.y) <= joinR }
                        if (joinHit != null) { onSelect(joinHit.id, false); ch.consume(); continue }
                        // a keyframe: pick its block and go to it, so the panel edits that key
                        val keyLane = laneAt(p0.y)
                        val keyHit = lanesNow.getOrNull(keyLane)?.items
                            ?.firstNotNullOfOrNull { item -> item.marks.firstOrNull { m -> abs(keyX(xOf(item.start), (item.length * pps).toFloat(), m) - p0.x) <= keyR && abs(keyY(laneTop(keyLane) + 3f, laneHsNow[keyLane] - 6f, item, m) - p0.y) <= keyR + 2f }?.let { item to it } }
                        if (keyHit != null) { onSelect(keyHit.first.id, additive); onSeek(keyHit.first.start + keyHit.second); ch.consume(); continue }
                        // the playhead line itself can be taken and dragged, over the blocks too (wider for a finger)
                        val onHead = abs(p0.x - xOf(playNow)) <= (if (ch.type == PointerType.Touch) 16 else 5).dp.toPx()
                        if (onHead || p0.y < rulerH) {
                            action = ACT_SEEK
                        } else {
                            lane0 = laneAt(p0.y)
                            val lane = lanesNow.getOrNull(lane0)
                            // where blocks overlap (a transition), the end of the one going out lies inside the next: it can still be pulled
                            target = lane?.items?.firstOrNull { a -> val e = a.start + a.length; abs(p0.x - xOf(e)) <= edge && lane.items.any { b -> b.start > a.start && b.start < e - 1e-6 } }
                                ?: lane?.items?.lastOrNull { p0.x >= xOf(it.start) && p0.x <= xOf(it.start + it.length) }
                                // just past an end still grabs that edge
                                ?: lane?.items?.lastOrNull { p0.x > xOf(it.start + it.length) && p0.x <= xOf(it.start + it.length) + edge }
                                ?: lane?.items?.firstOrNull { p0.x < xOf(it.start) && p0.x >= xOf(it.start) - edge }
                            if (target == null) {
                                if (!additive) onSelect(null, false)
                                // a finger on empty space scrolls; a mouse scrubs
                                action = if (ch.type == PointerType.Touch) ACT_PAN else ACT_SEEK
                            } else {
                                onSelect(target.id, additive)
                                val l = xOf(target.start)
                                val r = xOf(target.start + target.length)
                                val wide = r - l > edge * 3
                                action = if (p0.x < l || (wide && p0.x - l < edge)) ACT_TRIM_L
                                else if (p0.x > r || (wide && r - p0.x < edge)) ACT_TRIM_R
                                else if (lane!!.magnetic) ACT_REORDER
                                else ACT_MOVE
                            }
                        }
                        if (action == ACT_SEEK && !onHead) onSeek(tOf(p0.x))
                        if (action == ACT_SEEK) scrubbing = true
                        ch.consume()
                        val t = target
                        // drags count in timeline seconds, so they stay under the pointer while the view scrolls by itself
                        val t0 = tRaw(p0.x)
                        var pos = p0
                        var tick = TimeSource.Monotonic.markNow()
                        // snap targets: the playhead and every other block's edges
                        val snaps = mutableListOf(playNow, 0.0)
                        lanesNow.forEach { ln -> ln.items.forEach { if (it.id != t?.id) { snaps += it.start; snaps += it.start + it.length } } }
                        fun snap(v: Double): Double {
                            val near = snaps.minByOrNull { abs(it - v) } ?: return v
                            return if (abs(near - v) * pps < 8.dp.toPx()) near else v
                        }
                        var moved = false
                        var lastStart = t?.start ?: 0.0
                        var lastLane = lane0
                        var dl = 0.0
                        var dr = 0.0
                        while (true) {
                            // a tick every 16 ms even when the pointer rests, so the view keeps scrolling at an edge
                            val e = withTimeoutOrNull(16) { awaitPointerEvent() }
                            if (e != null) {
                                val c = e.changes.firstOrNull { it.id == ch.id } ?: break
                                if (!c.pressed) break
                                val down = e.changes.filter { it.pressed }
                                // two fingers on empty space or the ruler: spread to zoom, slide to scroll
                                if (down.size >= 2 && (action == ACT_SEEK || action == ACT_PAN)) {
                                    moved = true
                                    val a = down[0]
                                    val b = down[1]
                                    val span = abs(a.position.x - b.position.x)
                                    val span0 = abs(a.previousPosition.x - b.previousPosition.x)
                                    val mid = (a.position.x + b.position.x) / 2
                                    val at = tOf((a.previousPosition.x + b.previousPosition.x) / 2)
                                    if (span0 > 10f) pps = v.limit(pps * span / span0)
                                    scrollX = max(0f, (at * pps).toFloat() - (mid - labelW))
                                    down.forEach { it.consume() }
                                    continue
                                }
                                c.consume()
                                if (!moved && abs(c.position.x - p0.x) < 3.dp.toPx() && abs(c.position.y - p0.y) < 3.dp.toPx()) continue
                                moved = true
                                if (action == ACT_PAN) {
                                    val d = c.position - c.previousPosition
                                    scrollX = max(0f, scrollX - d.x)
                                    scrollY = (scrollY - d.y).coerceIn(0f, max(0f, laneHsNow.sum() - (size.height - rulerH)))
                                    continue
                                }
                                pos = c.position
                            } else if (!moved || action == ACT_PAN) continue
                            // near either side the view scrolls by itself, faster the closer the pointer is to the edge,
                            // and not much past the last block
                            val zone = 40.dp.toPx()
                            val secs = min(.05f, tick.elapsedNow().inWholeMicroseconds / 1e6f)
                            tick = TimeSource.Monotonic.markNow()
                            val push = if (pos.x < labelW + zone) -min(1f, (labelW + zone - pos.x) / zone)
                                else if (pos.x > size.width - zone) min(1f, (pos.x - (size.width - zone)) / zone)
                                else 0f
                            if (push != 0f) {
                                val far = lanesNow.maxOfOrNull { ln -> ln.items.maxOfOrNull { it.start + it.length } ?: 0.0 } ?: 0.0
                                val limit = max(scrollX, (far * pps).toFloat() + zone * 2 - (size.width - labelW))
                                scrollX = (scrollX + push * 900.dp.toPx() * secs).coerceIn(0f, max(0f, limit))
                            } else if (e == null) continue
                            val dt = tRaw(pos.x) - t0
                            if (action == ACT_SEEK) {
                                onSeek(tOf(pos.x))
                            } else if (t != null && action == ACT_MOVE) {
                                var s = max(0.0, t.start + dt)
                                val sStart = snap(s)
                                val sEnd = snap(s + t.length) - t.length
                                s = if (abs(sStart - s) <= abs(sEnd - s)) sStart else sEnd
                                val over = laneAt(pos.y)
                                if (over >= 0 && lanesNow[over].kind == lanesNow[lane0].kind && !lanesNow[over].magnetic) lastLane = over
                                lastStart = max(0.0, s)
                                onMove(t.id, lastStart, lastLane, false)
                            } else if (t != null && action == ACT_TRIM_L) {
                                dl = snap(t.start + dt) - t.start
                                dl = dl.coerceIn(-min(t.leftRoom, t.start), t.length - 0.1)
                                onTrim(t.id, dl, 0.0, false)
                            } else if (t != null && action == ACT_TRIM_R) {
                                dr = snap(t.start + t.length + dt) - (t.start + t.length)
                                dr = dr.coerceIn(-(t.length - 0.1), t.rightRoom)
                                onTrim(t.id, 0.0, dr, false)
                            } else if (t != null && action == ACT_REORDER) {
                                ghost = t.id to tRaw(pos.x)
                            }
                        }
                        scrubbing = false
                        if (moved && t != null) {
                            if (action == ACT_MOVE) onMove(t.id, lastStart, lastLane, true)
                            else if (action == ACT_TRIM_L || action == ACT_TRIM_R) onTrim(t.id, dl, dr, true)
                            else if (action == ACT_REORDER) {
                                val g = ghost
                                ghost = null
                                if (g != null) {
                                    val others = lanesNow[lane0].items.filter { it.id != t.id }
                                    onReorder(t.id, others.count { it.start + it.length / 2 < g.second })
                                }
                            }
                        }
                        // a tap on empty space, without a drag, puts the playhead there
                        if (!moved && action == ACT_PAN) onSeek(tOf(p0.x))
                        ghost = null
                    }
                }
            },
        ) {
            val textStyle = TextStyle(color = Palette.textDim, fontSize = 11.sp)
            // ruler
            drawRect(Palette.ground, Offset(0f, 0f), Size(size.width, rulerH))
            val step = steps.firstOrNull { it * pps >= 70.dp.toPx() } ?: steps.last()
            val minor = step / 5
            var tick = floor(tOf(labelW) / minor) * minor
            while (xOf(tick) < size.width) {
                val x = xOf(tick)
                val major = abs(tick / step - (tick / step).roundToInt()) < 1e-6
                if (x >= labelW) {
                    drawLine(if (major) Palette.textFaint else Palette.line, Offset(x, rulerH - (if (major) 10 else 5).dp.toPx()), Offset(x, rulerH), 1f)
                    // a fixed box: without one the text gets only the room left to the right edge, which can be none and throws
                    if (major) drawText(measurer, fmtTime(tick).removeSuffix(".0"), Offset(x + 4.dp.toPx(), 2.dp.toPx()), textStyle, maxLines = 1, size = Size(64.dp.toPx(), rulerH - 2.dp.toPx()))
                }
                tick += minor
            }
            // lanes
            lanes.forEachIndexed { i, lane ->
                val top = laneTop(i)
                val h = laneHs[i]
                if (top > size.height || top + h < rulerH) return@forEachIndexed
                clipRect(0f, rulerH, size.width, size.height) {
                    drawRect(if (i % 2 == 0) Palette.panel else Palette.raised.copy(alpha = .35f), Offset(0f, top), Size(size.width, h))
                    drawLine(Palette.line, Offset(0f, top + h), Offset(size.width, top + h), 1f)
                }
                clipRect(labelW, max(rulerH, top), size.width, min(size.height, top + h)) {
                    for (it in lane.items) {
                        val x = xOf(it.start)
                        val w = max(2f, (it.length * pps).toFloat())
                        if (x > size.width || x + w < labelW) continue
                        val y = top + 3f
                        val ih = h - 6f
                        val sel = it.id in selected
                        val ghostT = ghost?.takeIf { g -> g.first == it.id }?.second
                        val bx = if (ghostT != null) xOf(ghostT) - w / 2 else x
                        drawRoundRect(it.color.copy(alpha = if (it.muted) .25f else .55f), Offset(bx, y), Size(w, ih), CornerRadius(6f))
                        clipRect(bx, y, bx + w, y + ih) {
                            val th = it.strip?.frames?.first() ?: it.thumb
                            if (th != null) {
                                val tw = ih * th.width / th.height
                                var tx = bx
                                while (tx < bx + w) {
                                    // along a video, each tile shows the moment under its middle
                                    val pic = if (tx + tw < labelW || tx > size.width) null else it.strip?.at(it.src(((tx + tw / 2 - bx) / pps).toDouble())) ?: th
                                    if (pic != null) drawImage(pic, IntOffset.Zero, IntSize(pic.width, pic.height), IntOffset(tx.roundToInt(), y.roundToInt()), IntSize(tw.roundToInt(), ih.roundToInt()), alpha = .8f)
                                    tx += tw
                                }
                            }
                            val pk = it.peaks
                            if (pk != null && it.peaksPerSec > 0) {
                                val mid = y + ih * if (th != null) .78f else .55f
                                val amp = ih * if (th != null) .2f else .4f
                                var px = max(bx, labelW)
                                var i0 = (it.src(((px - bx) / pps).toDouble()) * it.peaksPerSec).toInt()
                                while (px < min(bx + w, size.width)) {
                                    // the loudest value under these two pixels: zoomed out, picking one would miss the peaks
                                    val i1 = max(i0 + 1, (it.src(((px + 2f - bx) / pps).toDouble()) * it.peaksPerSec).toInt())
                                    var v = 0f
                                    for (i in max(0, i0) until min(pk.size, i1)) if (pk[i] > v) v = pk[i]
                                    drawLine(Color.White.copy(alpha = .75f), Offset(px, mid - v * amp), Offset(px, mid + v * amp), 1f)
                                    px += 2f
                                    i0 = i1
                                }
                            }
                            drawText(
                                measurer, it.label, Offset(bx + 6f + (if (sel) grip else 0f), y + 3f),
                                TextStyle(color = Color.White, fontSize = 11.sp), overflow = TextOverflow.Ellipsis, maxLines = 1,
                                size = Size(max(1f, w - 12f), 16.sp.toPx()),
                            )
                            // volume line: 100% across the middle, 200% at the top, silence at the bottom
                            if (it.gain.isNotEmpty()) {
                                fun gy(v: Float) = y + ih - (v / 2f).coerceIn(0f, 1f) * ih // same as [keyY]
                                val line = Path().apply {
                                    moveTo(bx, gy(it.gain.first().second))
                                    for ((t, v) in it.gain) lineTo(keyX(bx, w, t), gy(v))
                                    lineTo(bx + w, gy(it.gain.last().second))
                                }
                                drawPath(line, KeyColor, style = Stroke(2f))
                            }
                        }
                        if (sel) {
                            drawRoundRect(Color.White, Offset(bx, y), Size(w, ih), CornerRadius(6f), style = Stroke(2f))
                            // grips to pull the edges
                            for (gx in listOf(bx, bx + w - grip)) {
                                drawRoundRect(Color.White, Offset(gx, y), Size(grip, ih), CornerRadius(4f))
                                drawLine(Palette.ground, Offset(gx + grip / 2, y + ih * .35f), Offset(gx + grip / 2, y + ih * .65f), 2f)
                            }
                        }
                        // keyframes on top of everything, the one under the playhead lit up
                        for (m in it.marks) {
                            val mx = keyX(bx, w, m)
                            val my = keyY(y, ih, it, m)
                            val on = abs(it.start + m - playhead) < 1 / 60.0
                            val d = Path().apply { moveTo(mx, my - keyR); lineTo(mx + keyR, my); lineTo(mx, my + keyR); lineTo(mx - keyR, my); close() }
                            drawPath(d, if (on) Palette.accent else KeyColor)
                            drawPath(d, Palette.ground, style = Stroke(2f))
                        }
                    }
                    // a tile on each join: + while it is a plain cut, the transition sign once one is set
                    val js = 10.dp.toPx()
                    for (j in lane.joins) {
                        val c = Offset(xOf(j.at), top + h / 2)
                        if (c.x < labelW - js || c.x > size.width + js) continue
                        val picked = j.id in selected
                        drawRoundRect(if (j.on || picked) Palette.accent else Color.White, Offset(c.x - js, c.y - js), Size(js * 2, js * 2), CornerRadius(4.dp.toPx()))
                        if (picked) drawRoundRect(Color.White, Offset(c.x - js, c.y - js), Size(js * 2, js * 2), CornerRadius(4.dp.toPx()), style = Stroke(2f))
                        val r = js * .5f
                        if (j.on) {
                            val bow = Path().apply {
                                moveTo(c.x - r, c.y - r); lineTo(c.x, c.y); lineTo(c.x - r, c.y + r); close()
                                moveTo(c.x + r, c.y - r); lineTo(c.x, c.y); lineTo(c.x + r, c.y + r); close()
                            }
                            drawPath(bow, Palette.ground)
                        } else drawPlus(c, r, Palette.ground)
                    }
                    if (lane.onAdd != null) {
                        val ex = xOf(lane.items.maxOfOrNull { it.start + it.length } ?: 0.0) + addGap
                        val y = top + 3f
                        val ih = h - 6f
                        drawRoundRect(Palette.raised, Offset(ex, y), Size(addTile, ih), CornerRadius(6f))
                        drawPlus(Offset(ex + addTile / 2, y + ih / 2), 8f, Palette.text)
                    }
                }
                clipRect(0f, max(rulerH, top), labelW, min(size.height, top + h)) {
                    drawRect(Palette.panel, Offset(0f, top), Size(labelW, h))
                    if (lane.onHead != null) {
                        // the cover tile: the picture, darkened at the foot under its name
                        val tile = Size(labelW - 12f, h - 8f)
                        val at = Offset(6f, top + 4f)
                        val r = CornerRadius(6f)
                        val shape = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(at.x, at.y, at.x + tile.width, at.y + tile.height, r)) }
                        clipPath(shape) {
                            drawRect(Palette.raised, at, tile)
                            lane.head?.let { img ->
                                val s = max(tile.width / img.width, tile.height / img.height)
                                val sw = (tile.width / s).toInt()
                                val sh = (tile.height / s).toInt()
                                drawImage(
                                    img, IntOffset((img.width - sw) / 2, (img.height - sh) / 2), IntSize(sw, sh),
                                    IntOffset(at.x.toInt(), at.y.toInt()), IntSize(tile.width.toInt(), tile.height.toInt()),
                                )
                            }
                            drawRect(Color.Black.copy(alpha = .55f), Offset(at.x, at.y + tile.height - 16.sp.toPx()), Size(tile.width, 16.sp.toPx()))
                        }
                        drawPath(shape, Palette.line, style = Stroke(1f))
                        val name = measurer.measure(lane.label, textStyle.copy(color = Color.White, fontSize = 11.sp))
                        drawText(name, topLeft = Offset(at.x + (tile.width - name.size.width) / 2, at.y + tile.height - 16.sp.toPx() + (16.sp.toPx() - name.size.height) / 2))
                    } else {
                        drawText(measurer, lane.label, Offset(10f, top + h / 2 - 8f), textStyle, maxLines = 1, size = Size(labelW - 14f, 16.sp.toPx()))
                    }
                }
            }
            drawLine(Palette.line, Offset(labelW, 0f), Offset(labelW, size.height), 1f)
            // playhead
            val px = xOf(playhead)
            if (px >= labelW) {
                drawLine(Palette.accent, Offset(px, 0f), Offset(px, size.height), 2f)
                val head = Path().apply { moveTo(px - 6f, 0f); lineTo(px + 6f, 0f); lineTo(px + 6f, 10f); lineTo(px, 16f); lineTo(px - 6f, 10f); close() }
                drawPath(head, Palette.accent)
                // its time, while it is dragged or the mouse rests on it, beside the head and inside the view
                if (tip || scrubbing) {
                    val label = measurer.measure(fmtTime(playhead), TextStyle(color = Palette.ground, fontSize = 11.sp))
                    val padH = 6.dp.toPx()
                    val bw = label.size.width + padH * 2
                    val bh = label.size.height + 4.dp.toPx()
                    val right = px + 10.dp.toPx()
                    val bx = (if (right + bw > size.width) px - 10.dp.toPx() - bw else right).coerceAtLeast(labelW)
                    val by = (rulerH - bh) / 2
                    drawRoundRect(Palette.accent, Offset(bx, by), Size(bw, bh), CornerRadius(4.dp.toPx()))
                    drawText(label, topLeft = Offset(bx + padH, by + 2.dp.toPx()))
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPlus(c: Offset, r: Float, color: Color) {
    drawLine(color, Offset(c.x - r, c.y), Offset(c.x + r, c.y), 2f)
    drawLine(color, Offset(c.x, c.y - r), Offset(c.x, c.y + r), 2f)
}
