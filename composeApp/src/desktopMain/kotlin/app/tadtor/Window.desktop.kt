package app.tadtor

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.FilterNone
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.awt.ComposeWindow
import org.lwjgl.system.windows.User32
import java.awt.Cursor
import java.awt.Frame
import java.awt.MouseInfo
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import kotlin.math.abs
import kotlin.math.max

/**
 * The frameless window's modes. Full screen works like a browser's F11: the window covers the whole monitor,
 * taskbar included, but stays an ordinary window, so the Windows key, Alt+Tab and clicks on other apps all work.
 */
internal object WindowMode {
    var full by mutableStateOf(false)
        private set
    /** Maximized: mirrored here so the title bar's button redraws. */
    var maximized by mutableStateOf(false)
        private set
    private var wasMaximized = false
    private var back = Rectangle()

    /** Once per window: taskbar clicks minimize it, and [maximized] follows it. */
    fun prepare(w: ComposeWindow) {
        val h = w.windowHandle
        User32.SetWindowLongPtr(null, h, User32.GWL_STYLE, User32.GetWindowLongPtr(h, User32.GWL_STYLE) or (User32.WS_MINIMIZEBOX or User32.WS_SYSMENU).toLong())
        w.addWindowStateListener(object : WindowAdapter() {
            override fun windowStateChanged(e: WindowEvent) { maximized = isMaximized(w) }
        })
    }

    /** The screen the window is on, minus the taskbar. */
    fun workArea(w: Frame): Rectangle {
        val gc = w.graphicsConfiguration
        val b = gc.bounds
        val i = Toolkit.getDefaultToolkit().getScreenInsets(gc)
        return Rectangle(b.x + i.left, b.y + i.top, b.width - i.left - i.right, b.height - i.top - i.bottom)
    }

    fun isMaximized(w: Frame) = (w.extendedState and Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH

    // a frameless window would otherwise maximize over the taskbar
    fun maximize(w: Frame) {
        w.maximizedBounds = workArea(w)
        w.extendedState = Frame.MAXIMIZED_BOTH
        maximized = true
    }

    fun restore(w: Frame) {
        w.extendedState = Frame.NORMAL
        maximized = false
    }

    fun toggleMaximize(w: Frame) {
        if (isMaximized(w)) restore(w) else maximize(w)
    }

    fun setFull(w: Frame, on: Boolean) {
        if (on == full) return
        if (on) {
            wasMaximized = isMaximized(w)
            if (wasMaximized) restore(w)
            back = w.bounds
            w.bounds = w.graphicsConfiguration.bounds
            w.toFront()
        } else {
            w.bounds = back
            if (wasMaximized) maximize(w)
        }
        full = on
    }
}

actual fun setFullScreen(on: Boolean) {
    appWindow?.let { WindowMode.setFull(it, on) }
}

actual fun isFullScreen() = WindowMode.full

private val barText = Color(0xFFA3A6B0)

/** A thin bar in place of Windows' title bar: drag to move, double-click to maximize, and the three window buttons. */
@Composable
internal fun TitleBar(w: ComposeWindow, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(30.dp).background(Color(0xFF0C0D10)), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).fillMaxHeight().moveWindow(w).padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(TadtorIcon, null, Modifier.size(14.dp))
            Spacer(Modifier.width(7.dp))
            Text("Tadtor", style = TextStyle(color = barText, fontSize = 12.sp))
        }
        BarButton(Icons.Outlined.Remove, tr("ย่อ", "Minimize"), Color(0x22FFFFFF)) { w.isMinimized = true }
        BarButton(
            if (WindowMode.maximized) Icons.Outlined.FilterNone else Icons.Outlined.CropSquare,
            if (WindowMode.maximized) tr("คืนขนาด", "Restore") else tr("ขยายเต็ม", "Maximize"), Color(0x22FFFFFF),
        ) { WindowMode.toggleMaximize(w) }
        BarButton(Icons.Outlined.Close, tr("ปิด", "Close"), Color(0xFFE5484D), onClose)
    }
}

@Composable
private fun BarButton(icon: ImageVector, label: String, hoverColor: Color, onClick: () -> Unit) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Box(
        Modifier.width(44.dp).fillMaxHeight().hoverable(hover).background(if (hovered) hoverColor else Color.Transparent).clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(15.dp), tint = if (hovered) Color.White else barText) }
}

/** Drags the window by this area; a drag on a maximized window brings it back to normal under the pointer, as Windows does. */
private fun Modifier.moveWindow(w: ComposeWindow): Modifier = pointerInput(w) {
    var lastTap = 0L
    awaitEachGesture {
        awaitFirstDown()
        val start = MouseInfo.getPointerInfo().location
        var originX = w.x
        var originY = w.y
        var moved = false
        while (true) {
            val e = awaitPointerEvent()
            if (e.changes.none { it.pressed }) break
            val p = MouseInfo.getPointerInfo().location
            if (!moved && abs(p.x - start.x) + abs(p.y - start.y) < 4) continue
            if (!moved && WindowMode.isMaximized(w)) {
                val across = (start.x - w.x).toDouble() / w.width
                WindowMode.restore(w)
                originX = start.x - (w.width * across).toInt()
            }
            moved = true
            w.setLocation(originX + p.x - start.x, originY + p.y - start.y)
            e.changes.forEach { it.consume() }
        }
        val now = System.currentTimeMillis()
        if (moved) lastTap = 0L
        else if (now - lastTap < 400) { WindowMode.toggleMaximize(w); lastTap = 0L }
        else lastTap = now
    }
}

/** Grips along the edges and corners of a normal-size window, since a frameless one has none of its own. */
@Composable
internal fun BoxScope.ResizeEdges(w: ComposeWindow) {
    if (WindowMode.maximized) return
    val g = 5.dp
    Grip(w, Modifier.align(Alignment.TopCenter).fillMaxWidth().height(g), 0, -1, Cursor.N_RESIZE_CURSOR)
    Grip(w, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(g), 0, 1, Cursor.S_RESIZE_CURSOR)
    Grip(w, Modifier.align(Alignment.CenterStart).fillMaxHeight().width(g), -1, 0, Cursor.W_RESIZE_CURSOR)
    Grip(w, Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(g), 1, 0, Cursor.E_RESIZE_CURSOR)
    Grip(w, Modifier.align(Alignment.TopStart).size(g * 2), -1, -1, Cursor.NW_RESIZE_CURSOR)
    Grip(w, Modifier.align(Alignment.TopEnd).size(g * 2), 1, -1, Cursor.NE_RESIZE_CURSOR)
    Grip(w, Modifier.align(Alignment.BottomStart).size(g * 2), -1, 1, Cursor.SW_RESIZE_CURSOR)
    Grip(w, Modifier.align(Alignment.BottomEnd).size(g * 2), 1, 1, Cursor.SE_RESIZE_CURSOR)
}

/** One grip: [dx]/[dy] say which sides it moves (-1 left or top, 1 right or bottom, 0 neither). */
@Composable
private fun Grip(w: ComposeWindow, modifier: Modifier, dx: Int, dy: Int, cursor: Int) {
    Box(
        modifier.pointerHoverIcon(PointerIcon(Cursor(cursor))).pointerInput(w) {
            awaitEachGesture {
                awaitFirstDown()
                val start = MouseInfo.getPointerInfo().location
                val b = w.bounds
                val min = w.minimumSize
                while (true) {
                    val e = awaitPointerEvent()
                    if (e.changes.none { it.pressed }) break
                    val p = MouseInfo.getPointerInfo().location
                    var x = b.x
                    var y = b.y
                    var width = b.width
                    var height = b.height
                    if (dx == 1) width = max(min.width, b.width + p.x - start.x)
                    else if (dx == -1) { width = max(min.width, b.width - (p.x - start.x)); x = b.x + b.width - width }
                    if (dy == 1) height = max(min.height, b.height + p.y - start.y)
                    else if (dy == -1) { height = max(min.height, b.height - (p.y - start.y)); y = b.y + b.height - height }
                    w.setBounds(x, y, width, height)
                    e.changes.forEach { it.consume() }
                }
            }
        },
    )
}
