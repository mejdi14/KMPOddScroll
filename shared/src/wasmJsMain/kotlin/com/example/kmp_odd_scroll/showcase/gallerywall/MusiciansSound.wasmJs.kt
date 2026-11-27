@file:OptIn(ExperimentalWasmJsInterop::class)

package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlin.js.JsAny

@Composable
internal actual fun rememberPlatformMusiciansSound(): MusiciansSound = remember {
    BrowserMusiciansSound()
}

private class BrowserMusiciansSound : MusiciansSound {
    private var audio = runCatching { createAudio(musiciansSoundUri()) }.getOrNull()

    override fun play() {
        audio?.let(::playAudio)
    }

    override fun stop() {
        audio?.let(::stopAudio)
    }

    override fun positionSeconds(): Double? =
        audio?.let(::audioPosition)?.takeIf { it.isFinite() }

    override fun close() {
        stop()
        audio?.let(::unloadAudio)
        audio = null
    }
}

@JsFun(
    """(src) => {
        const audio = new Audio(src);
        audio.loop = true;
        audio.preload = 'auto';
        return audio;
    }"""
)
private external fun createAudio(src: String): JsAny

@JsFun("(audio) => { audio.play().catch(() => {}); }")
private external fun playAudio(audio: JsAny)

@JsFun("(audio) => { audio.pause(); if (audio.readyState > 0) audio.currentTime = 0; }")
private external fun stopAudio(audio: JsAny)

@JsFun("(audio) => !audio.paused && audio.readyState >= 3 ? audio.currentTime : NaN")
private external fun audioPosition(audio: JsAny): Double

@JsFun("(audio) => { audio.removeAttribute('src'); audio.load(); }")
private external fun unloadAudio(audio: JsAny)
