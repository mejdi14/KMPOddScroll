package com.example.kmp_odd_scroll.showcase.gallerywall

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun rememberPlatformMusiciansSound(): MusiciansSound {
    val context = LocalContext.current
    val sound = remember(context) { AndroidMusiciansSound() }
    LaunchedEffect(sound) { sound.prepare(context) }
    return sound
}

private class AndroidMusiciansSound : MusiciansSound {
    private var player: MediaPlayer? = null
    private var prepared = false
    private var requested = false

    fun prepare(context: Context) {
        runCatching {
            val assetPath = musiciansSoundUri().removePrefix("file:///android_asset/")
            val media = MediaPlayer()
            player = media
            media.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            context.assets.openFd(assetPath).use { asset ->
                media.setDataSource(asset.fileDescriptor, asset.startOffset, asset.length)
            }
            media.setOnErrorListener { _, _, _ ->
                close()
                true
            }
            media.setOnPreparedListener {
                prepared = true
                it.isLooping = true
                if (requested) it.start()
            }
            media.prepareAsync()
        }.onFailure { close() }
    }

    override fun play() {
        requested = true
        if (prepared) player?.start()
    }

    override fun stop() {
        requested = false
        if (!prepared) return
        player?.let {
            it.pause()
            it.seekTo(0)
        }
    }

    override fun positionSeconds(): Double? {
        if (!requested || !prepared) return null
        return player?.takeIf { it.isPlaying }?.currentPosition?.div(1_000.0)
    }

    override fun close() {
        requested = false
        prepared = false
        player?.release()
        player = null
    }
}
