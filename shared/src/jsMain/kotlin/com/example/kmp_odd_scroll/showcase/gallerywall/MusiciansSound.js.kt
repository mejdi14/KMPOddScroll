package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlin.js.Promise

@Composable
internal actual fun rememberPlatformMusiciansSound(): MusiciansSound = remember {
    BrowserMusiciansSound()
}

private class BrowserMusiciansSound : MusiciansSound {
    private var audio = runCatching {
        Audio(musiciansSoundUri()).apply {
            loop = true
            preload = "auto"
        }
    }.getOrNull()

    override fun play() {
        audio?.play()?.catch { Unit }
    }

    override fun stop() {
        audio?.let {
            it.pause()
            if (it.readyState > 0) it.currentTime = 0.0
        }
    }

    override fun positionSeconds(): Double? =
        audio?.takeIf { !it.paused && it.readyState >= 3 }?.currentTime

    override fun close() {
        stop()
        audio?.let {
            it.removeAttribute("src")
            it.load()
        }
        audio = null
    }
}

private external class Audio(src: String) {
    var loop: Boolean
    var preload: String
    var currentTime: Double
    val paused: Boolean
    val readyState: Int

    fun play(): Promise<Unit>
    fun pause()
    fun removeAttribute(name: String)
    fun load()
}
