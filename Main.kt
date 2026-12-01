package com.nexterm

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

/** Windows entry point (replaces MainActivity). */
fun main(args: Array<String>) {
    val ctx = Context.create()
    Dbg.install(ctx)
    val term = Term()
    term.noAutoElevate = "--no-auto-elevate" in args
    term.init(ctx)
    UiSync.init(ctx)

    application {
        val state = rememberWindowState(size = DpSize(1280.dp, 760.dp), position = WindowPosition(Alignment.Center))
        LaunchedEffect(term.fullscreen) { state.placement = if (term.fullscreen) WindowPlacement.Fullscreen else WindowPlacement.Floating }
        Window(
            onCloseRequest = { term.save(); term.onCleared(); PrefsIO.drain(); exitApplication() },
            state = state,
            title = "NexTerm",
            icon = painterResource("icon.png"),
            onPreviewKeyEvent = { e ->
                when {
                    e.type == KeyEventType.KeyDown && e.key == Key.F11 -> { term.fullscreen = !term.fullscreen; true }
                    e.type == KeyEventType.KeyDown && e.key == Key.Escape -> BackStack.fire()
                    else -> false
                }
            }
        ) {
            // losing the window focus counts as "leaving" for the login-PIN lock (same rule as the Android app)
            DisposableEffect(window) {
                val l = object : java.awt.event.WindowAdapter() {
                    override fun windowLostFocus(e: java.awt.event.WindowEvent?) { term.onBlur() }
                    override fun windowGainedFocus(e: java.awt.event.WindowEvent?) { term.onFocus() }
                }
                window.addWindowFocusListener(l)
                onDispose { window.removeWindowFocusListener(l) }
            }
            CompositionLocalProvider(LocalContext provides ctx) { App(term) }
        }
    }
}
