package app.tadtor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.tadtor.bridge.runMcpBridge

fun main(args: Array<String>) {
    // started by an AI app as its MCP program: only pass messages to the open window
    if ("--mcp" in args) return runMcpBridge()
    // AI helpers (MCP) can reach the editor from this computer while the app is open
    McpServer.start()
    mainWindow()
}

private fun mainWindow() = application {
    // starts normal and maximizes once the window knows its screen, so it stops at the taskbar
    val state = rememberWindowState(size = DpSize(1280.dp, 800.dp), position = WindowPosition.Aligned(androidx.compose.ui.Alignment.Center))
    Window(
        onCloseRequest = ::exitApplication,
        title = "Tadtor",
        icon = TadtorIcon,
        state = state,
        undecorated = true,
        onPreviewKeyEvent = { e ->
            if (e.type == KeyEventType.KeyDown && e.key == Key.F11) {
                appWindow?.let { WindowMode.setFull(it, !WindowMode.full) }
                true
            } else false
        },
    ) {
        window.minimumSize = java.awt.Dimension(960, 640)
        appWindow = window
        LaunchedEffect(Unit) {
            WindowMode.prepare(window)
            WindowMode.maximize(window)
        }
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                if (!WindowMode.full) TitleBar(window, ::exitApplication)
                Box(Modifier.weight(1f)) { App() }
            }
            if (!WindowMode.full) ResizeEdges(window)
        }
    }
}
