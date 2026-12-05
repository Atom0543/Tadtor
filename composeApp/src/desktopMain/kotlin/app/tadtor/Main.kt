package app.tadtor

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "Tadtor",
        icon = TadtorIcon,
        state = rememberWindowState(placement = WindowPlacement.Maximized),
    ) {
        window.minimumSize = java.awt.Dimension(960, 640)
        appWindow = window
        App()
    }
}
