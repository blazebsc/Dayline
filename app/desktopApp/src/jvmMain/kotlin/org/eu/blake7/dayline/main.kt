package org.eu.blake7.dayline

import androidx.compose.runtime.SideEffect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.Dimension

fun main() = application {
    val state = rememberWindowState(width = 1320.dp, height = 880.dp)
    Window(onCloseRequest = ::exitApplication, title = "Dayline", state = state) {
        // Below this the sidebar collapses back to the phone layout anyway.
        SideEffect { window.minimumSize = Dimension(860, 560) }
        App()
    }
}
