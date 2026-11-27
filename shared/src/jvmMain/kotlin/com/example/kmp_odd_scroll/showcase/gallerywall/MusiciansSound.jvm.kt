package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import java.net.URI
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext

@Composable
internal actual fun rememberPlatformMusiciansSound(): MusiciansSound {
    val sound = remember { DesktopMusiciansSound() }
    LaunchedEffect(sound) { sound.prepare() }
    return sound
}

private class DesktopMusiciansSound : MusiciansSound {
    private var clip: Clip? = null
    private var requested = false

    suspend fun prepare() {
        withContext<Unit>(Dispatchers.IO) {
            val playback = runCatching { AudioSystem.getClip() }.getOrNull() ?: return@withContext
            try {
                val opened = runCatching {
                    AudioSystem.getAudioInputStream(URI(musiciansSoundUri()).toURL()).use(playback::open)
                }.isSuccess
                if (opened) withContext(Dispatchers.Main) {
                    clip = playback
                    try {
                        if (requested) play()
                        awaitCancellation()
                    } finally {
                        clip = null
                    }
                }
            } finally {
                playback.close()
            }
        }
    }

    override fun play() {
        requested = true
        clip?.loop(Clip.LOOP_CONTINUOUSLY)
    }

    override fun stop() {
        requested = false
        clip?.let {
            it.stop()
            it.framePosition = 0
        }
    }

    override fun positionSeconds(): Double? {
        val playback = clip?.takeIf { requested && it.isRunning } ?: return null
        val length = playback.microsecondLength
        return if (length > 0) (playback.microsecondPosition % length) / 1_000_000.0 else null
    }

    override fun close() {
        stop()
        clip = null
    }
}
