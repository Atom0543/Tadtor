package app.tadtor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.Color
import java.awt.GraphicsEnvironment
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FullscreenTest {
    /**
     * The frameless window maximizes up to the taskbar, goes full screen over the whole monitor (an ordinary
     * window, not Java's exclusive mode) and comes back maximized.
     */
    @Test
    fun frameless() {
        if (GraphicsEnvironment.isHeadless()) return
        lateinit var w: ComposeWindow
        SwingUtilities.invokeAndWait {
            w = ComposeWindow()
            w.isUndecorated = true
            w.setSize(1000, 700)
            w.setContent {
                Column(Modifier.fillMaxSize()) {
                    if (!WindowMode.full) TitleBar(w) {}
                    Box(Modifier.weight(1f).fillMaxSize().background(Color(0xFF2EC4B0)))
                }
            }
            w.isVisible = true
            WindowMode.prepare(w)
            WindowMode.maximize(w)
        }
        Thread.sleep(800)
        val screen = w.graphicsConfiguration.bounds
        SwingUtilities.invokeAndWait {
            assertTrue(WindowMode.maximized)
            assertEquals(WindowMode.workArea(w), w.bounds)
        }
        SwingUtilities.invokeAndWait { WindowMode.setFull(w, true) }
        Thread.sleep(800)
        SwingUtilities.invokeAndWait {
            assertTrue(WindowMode.full)
            assertEquals(screen, w.bounds)
            assertTrue(w.graphicsConfiguration.device.fullScreenWindow == null)
        }
        SwingUtilities.invokeAndWait { WindowMode.setFull(w, false) }
        Thread.sleep(800)
        SwingUtilities.invokeAndWait {
            assertTrue(!WindowMode.full)
            assertTrue(WindowMode.maximized)
            assertEquals(WindowMode.workArea(w), w.bounds)
            w.dispose()
        }
    }
}

/** The title bar over the home screen, drawn off-screen into build/screens/titlebar.png. */
class TitleBarRender {
    @Test
    fun render() {
        if (GraphicsEnvironment.isHeadless()) return
        lateinit var w: ComposeWindow
        SwingUtilities.invokeAndWait { w = ComposeWindow() }
        renderScreen("titlebar") {
            Column(Modifier.fillMaxSize()) {
                TitleBar(w) {}
                Box(Modifier.weight(1f)) { App() }
            }
        }
        SwingUtilities.invokeAndWait { w.dispose() }
    }
}
