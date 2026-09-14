package com.spatiumapps.exo.audiobooks.core.preferences.repository

import com.spatiumapps.exo.audiobooks.core.model.LibrarySortMode
import com.spatiumapps.exo.audiobooks.core.preferences.model.ThemeMode
import com.spatiumapps.exo.audiobooks.core.preferences.model.UserPreferences
import kotlinx.coroutines.flow.Flow

interface UserPreferencesRepository {
    fun observePreferences(): Flow<UserPreferences>

    suspend fun updateRememberLastPlayedBook(rememberLastPlayedBook: Boolean)

    suspend fun updatePlaybackSpeed(playbackSpeed: Float)

    suspend fun updateSeekBackIncrementMs(seekBackIncrementMs: Long)

    suspend fun updateSeekForwardIncrementMs(seekForwardIncrementMs: Long)

    suspend fun updatePreviousChapterThresholdMs(previousChapterThresholdMs: Long)

    suspend fun updateThemeMode(themeMode: ThemeMode)

    suspend fun updateLastPlayedAudiobookId(audiobookId: String?)

    suspend fun updateLastSelectedAudiobookId(audiobookId: String?)

    suspend fun updateLibrarySortMode(sortMode: LibrarySortMode)
}
