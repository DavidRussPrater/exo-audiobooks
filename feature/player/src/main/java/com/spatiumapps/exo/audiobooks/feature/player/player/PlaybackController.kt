package com.spatiumapps.exo.audiobooks.feature.player.player

import kotlinx.coroutines.flow.StateFlow

interface PlaybackController {
    val state: StateFlow<PlaybackControllerState>

    fun play()

    fun pause()

    fun setPlaybackSpeed(speed: Float)

    fun seekTo(positionMs: Long)

    fun seekBy(deltaMs: Long)

    fun seekToNextMediaItem()

    fun seekToPreviousMediaItem()
}

data class PlaybackControllerState(
    val isConnected: Boolean = false,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val currentMediaId: String? = null,
    val playbackSpeed: Float = 1f,
    val error: String? = null,
)
