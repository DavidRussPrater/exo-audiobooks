package com.spatiumapps.exo.audiobooks.feature.player.player

import com.spatiumapps.exo.audiobooks.core.model.Chapter
import kotlinx.coroutines.flow.StateFlow

interface PlayerEngine {
    val snapshot: StateFlow<PlayerSnapshot>

    fun load(
        audiobookTitle: String,
        audiobookAuthor: String?,
        coverArtUri: String?,
        chapters: List<Chapter>,
        startChapterId: String?,
        startPositionMs: Long,
    )

    fun play()

    fun pause()

    fun setPlaybackSpeed(speed: Float)

    fun seekBy(deltaMs: Long)

    fun seekToChapter(
        chapterId: String,
        positionMs: Long = 0L,
    )

    fun seekToPreviousChapter()

    fun seekToNextChapter()

    fun release()
}

data class PlayerSnapshot(
    val isPlaying: Boolean = false,
    val isEnded: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val currentChapterId: String? = null,
    val error: String? = null,
)
