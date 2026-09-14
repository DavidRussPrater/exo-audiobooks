package com.spatiumapps.exo.audiobooks.core.library.data.model

data class LibraryItem(
    val id: String,
    val title: String,
    val author: String?,
    val narrator: String?,
    val series: String?,
    val genre: String?,
    val coverUri: String?,
    val totalDurationMs: Long,
    val lastScannedAtEpochMs: Long,
    val hasProgress: Boolean = false,
    val positionMs: Long = 0L,
    val isCompleted: Boolean = false,
)
