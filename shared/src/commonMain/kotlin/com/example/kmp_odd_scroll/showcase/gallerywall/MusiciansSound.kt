package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import kmpoddscroll.shared.generated.resources.Res

internal const val MUSICIANS_SOUND_PATH = "files/musicians_duet.wav"

internal interface MusiciansSound {
    fun play()
    fun stop()

    /** Position in the current loop, or null while audio is unavailable. */
    fun positionSeconds(): Double?

    fun close()
}

@Composable
internal fun rememberMusiciansSound(): MusiciansSound {
    val sound = rememberPlatformMusiciansSound()
    DisposableEffect(sound) {
        onDispose { sound.close() }
    }
    return sound
}

@Composable
internal expect fun rememberPlatformMusiciansSound(): MusiciansSound

internal fun musiciansSoundUri() = Res.getUri(MUSICIANS_SOUND_PATH)
