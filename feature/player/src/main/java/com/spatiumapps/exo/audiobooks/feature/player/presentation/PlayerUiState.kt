package com.spatiumapps.exo.audiobooks.feature.player.presentation

data class PlayerUiState(
    val audiobookId: String? = null,
    val title: String = "",
    val author: String = "",
    val coverArtUri: String? = null,
    val currentChapterId: String? = null,
    val chapterTitle: String = "",
    val chapterCount: Int = 0,
    val chapters: List<PlayerChapterUiModel> = emptyList(),
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isPlaying: Boolean = false,
    val playbackSpeed: Float = 1f,
    val globalPlaybackSpeed: Float = 1f,
    val seekBackIncrementMs: Long = 10_000L,
    val seekForwardIncrementMs: Long = 30_000L,
    val previousChapterThresholdMs: Long = 5_000L,
    val isPlaybackSpeedOverriddenForBook: Boolean = false,
    val sleepTimerRemainingMs: Long? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
)

data class PlayerChapterUiModel(
    val id: String,
    val number: Int,
    val title: String,
    val durationMs: Long,
)
