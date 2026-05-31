package com.spatiumapps.exo.audiobooks.feature.player.presentation

data class PlayerUiState(
    val audiobookId: String? = null,
    val title: String = "",
    val author: String = "",
    val coverArtUri: String? = null,
    val currentChapterId: String? = null,
    val chapterTitle: String = "",
    val chapterCount: Int = 0,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isPlaying: Boolean = false,
    val playbackSpeed: Float = 1f,
    val isLoading: Boolean = false,
    val error: String? = null,
)
