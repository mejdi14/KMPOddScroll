package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.AVAudioPlayer
import platform.Foundation.NSURL

@Composable
internal actual fun rememberPlatformMusiciansSound(): MusiciansSound = remember {
    IosMusiciansSound()
}

@OptIn(ExperimentalForeignApi::class)
private class IosMusiciansSound : MusiciansSound {
    private var player = runCatching {
        val url = NSURL.URLWithString(musiciansSoundUri()) ?: return@runCatching null
        AVAudioPlayer(contentsOfURL = url, error = null).apply {
            numberOfLoops = -1
            prepareToPlay()
        }
    }.getOrNull()

    override fun play() {
        player?.play()
    }

    override fun stop() {
        player?.let {
            it.pause()
            it.currentTime = 0.0
        }
    }

    override fun positionSeconds(): Double? = player?.takeIf { it.playing }?.currentTime

    override fun close() {
        player?.stop()
        player = null
    }
}
