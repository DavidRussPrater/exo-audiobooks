package com.spatiumapps.exo.audiobooks.core.preferences.model

import com.spatiumapps.exo.audiobooks.core.model.LibrarySortMode

data class UserPreferences(
    val rememberLastPlayedBook: Boolean = true,
    val playbackSpeed: Float = 1f,
    val seekBackIncrementMs: Long = 10_000L,
    val seekForwardIncrementMs: Long = 30_000L,
    val previousChapterThresholdMs: Long = 5_000L,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val lastPlayedAudiobookId: String? = null,
    val lastSelectedAudiobookId: String? = null,
    val librarySortMode: LibrarySortMode = LibrarySortMode.TITLE,
)
