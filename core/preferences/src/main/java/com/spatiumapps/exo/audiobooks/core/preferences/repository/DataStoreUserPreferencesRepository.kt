package com.spatiumapps.exo.audiobooks.core.preferences.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.spatiumapps.exo.audiobooks.core.preferences.model.ThemeMode
import com.spatiumapps.exo.audiobooks.core.preferences.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class DataStoreUserPreferencesRepository(
    private val dataStore: DataStore<Preferences>,
) : UserPreferencesRepository {
    override fun observePreferences(): Flow<UserPreferences> =
        dataStore.data.map { preferences ->
            UserPreferences(
                rememberLastPlayedBook = preferences[Keys.REMEMBER_LAST_PLAYED_BOOK] ?: DEFAULT_REMEMBER_LAST_PLAYED_BOOK,
                playbackSpeed = preferences[Keys.PLAYBACK_SPEED] ?: DEFAULT_PLAYBACK_SPEED,
                seekBackIncrementMs = preferences[Keys.SEEK_BACK_INCREMENT_MS] ?: DEFAULT_SEEK_BACK_INCREMENT_MS,
                seekForwardIncrementMs = preferences[Keys.SEEK_FORWARD_INCREMENT_MS] ?: DEFAULT_SEEK_FORWARD_INCREMENT_MS,
                previousChapterThresholdMs = preferences[Keys.PREVIOUS_CHAPTER_THRESHOLD_MS] ?: DEFAULT_PREVIOUS_CHAPTER_THRESHOLD_MS,
                themeMode = preferences[Keys.THEME_MODE]?.toThemeMode() ?: ThemeMode.SYSTEM,
                lastPlayedAudiobookId = preferences[Keys.LAST_PLAYED_AUDIOBOOK_ID],
                lastSelectedAudiobookId = preferences[Keys.LAST_SELECTED_AUDIOBOOK_ID],
            )
        }

    override suspend fun updateRememberLastPlayedBook(rememberLastPlayedBook: Boolean) {
        dataStore.edit { preferences ->
            preferences[Keys.REMEMBER_LAST_PLAYED_BOOK] = rememberLastPlayedBook
        }
    }

    override suspend fun updatePlaybackSpeed(playbackSpeed: Float) {
        dataStore.edit { preferences ->
            preferences[Keys.PLAYBACK_SPEED] = playbackSpeed
        }
    }

    override suspend fun updateSeekBackIncrementMs(seekBackIncrementMs: Long) {
        dataStore.edit { preferences ->
            preferences[Keys.SEEK_BACK_INCREMENT_MS] = seekBackIncrementMs
        }
    }

    override suspend fun updateSeekForwardIncrementMs(seekForwardIncrementMs: Long) {
        dataStore.edit { preferences ->
            preferences[Keys.SEEK_FORWARD_INCREMENT_MS] = seekForwardIncrementMs
        }
    }

    override suspend fun updatePreviousChapterThresholdMs(previousChapterThresholdMs: Long) {
        dataStore.edit { preferences ->
            preferences[Keys.PREVIOUS_CHAPTER_THRESHOLD_MS] = previousChapterThresholdMs
        }
    }

    override suspend fun updateThemeMode(themeMode: ThemeMode) {
        dataStore.edit { preferences ->
            preferences[Keys.THEME_MODE] = themeMode.name
        }
    }

    override suspend fun updateLastPlayedAudiobookId(audiobookId: String?) {
        dataStore.edit { preferences ->
            if (audiobookId == null) {
                preferences.remove(Keys.LAST_PLAYED_AUDIOBOOK_ID)
            } else {
                preferences[Keys.LAST_PLAYED_AUDIOBOOK_ID] = audiobookId
            }
        }
    }

    override suspend fun updateLastSelectedAudiobookId(audiobookId: String?) {
        dataStore.edit { preferences ->
            if (audiobookId == null) {
                preferences.remove(Keys.LAST_SELECTED_AUDIOBOOK_ID)
            } else {
                preferences[Keys.LAST_SELECTED_AUDIOBOOK_ID] = audiobookId
            }
        }
    }

    private fun String.toThemeMode(): ThemeMode = ThemeMode.entries.firstOrNull { it.name == this } ?: ThemeMode.SYSTEM

    private object Keys {
        val REMEMBER_LAST_PLAYED_BOOK = booleanPreferencesKey("remember_last_played_book")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val SEEK_BACK_INCREMENT_MS = longPreferencesKey("seek_back_increment_ms")
        val SEEK_FORWARD_INCREMENT_MS = longPreferencesKey("seek_forward_increment_ms")
        val PREVIOUS_CHAPTER_THRESHOLD_MS = longPreferencesKey("previous_chapter_threshold_ms")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LAST_PLAYED_AUDIOBOOK_ID = stringPreferencesKey("last_played_audiobook_id")
        val LAST_SELECTED_AUDIOBOOK_ID = stringPreferencesKey("last_selected_audiobook_id")
    }

    private companion object {
        const val DEFAULT_REMEMBER_LAST_PLAYED_BOOK = true
        const val DEFAULT_PLAYBACK_SPEED = 1f
        const val DEFAULT_SEEK_BACK_INCREMENT_MS = 10_000L
        const val DEFAULT_SEEK_FORWARD_INCREMENT_MS = 30_000L
        const val DEFAULT_PREVIOUS_CHAPTER_THRESHOLD_MS = 5_000L
    }
}
