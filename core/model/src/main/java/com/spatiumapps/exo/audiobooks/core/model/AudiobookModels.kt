package com.spatiumapps.exo.audiobooks.core.model

/**
 * Core book identity and display metadata used across features.
 */
data class Audiobook(
    val id: String,
    val title: String,
    val author: String? = null,
    val narrator: String? = null,
    val series: String? = null,
    val genre: String? = null,
    val coverUri: String? = null,
    val totalDurationMs: Long = 0L,
    val chapters: List<Chapter> = emptyList(),
)

data class Chapter(
    val id: String,
    val title: String,
    val sourceUri: String,
    val startPositionMs: Long = 0L,
    val durationMs: Long,
    val trackNumber: Int? = null,
)

data class ListeningProgress(
    val audiobookId: String,
    val chapterId: String? = null,
    val positionMs: Long,
    val updatedAtEpochMs: Long,
    val positionFormat: PlaybackPositionFormat = PlaybackPositionFormat.BOOK_RELATIVE,
)

enum class PlaybackPositionFormat {
    CHAPTER_RELATIVE,
    BOOK_RELATIVE,
}

data class AudiobookPlaybackPreferences(
    val audiobookId: String,
    val playbackSpeed: Float? = null,
    val seekBackIncrementMs: Long? = null,
    val seekForwardIncrementMs: Long? = null,
    val previousChapterThresholdMs: Long? = null,
)
