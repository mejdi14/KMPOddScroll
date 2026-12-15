package com.example.kmp_odd_scroll

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.window

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    ComposeViewport {
        // A link can open on a demo: .../#hanger_rail
        App(startRoute = window.location.hash.removePrefix("#"))
    }
}