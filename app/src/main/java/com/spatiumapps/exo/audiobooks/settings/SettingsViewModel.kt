package com.spatiumapps.exo.audiobooks.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spatiumapps.exo.audiobooks.core.library.data.repository.LibraryRepository
import com.spatiumapps.exo.audiobooks.core.preferences.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val userPreferencesRepository: UserPreferencesRepository,
        libraryRepository: LibraryRepository,
    ) : ViewModel() {
        val uiState: StateFlow<SettingsUiState> =
            combine(
                userPreferencesRepository.observePreferences(),
                libraryRepository.observeLibrary(),
            ) { preferences, library ->
                val lastPlayedTitle =
                    preferences.lastPlayedAudiobookId?.let { audiobookId ->
                        library.firstOrNull { it.id == audiobookId }?.title
                    }
                SettingsUiState(
                    rememberLastPlayedBook = preferences.rememberLastPlayedBook,
                    playbackSpeed = preferences.playbackSpeed,
                    seekBackIncrementMs = preferences.seekBackIncrementMs,
                    seekForwardIncrementMs = preferences.seekForwardIncrementMs,
                    previousChapterThresholdMs = preferences.previousChapterThresholdMs,
                    lastPlayedTitle = lastPlayedTitle,
                    hasRememberedBook = preferences.lastPlayedAudiobookId != null,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = SettingsUiState(),
            )

        fun updateRememberLastPlayedBook(rememberLastPlayedBook: Boolean) {
            viewModelScope.launch {
                userPreferencesRepository.updateRememberLastPlayedBook(rememberLastPlayedBook)
                if (!rememberLastPlayedBook) {
                    userPreferencesRepository.updateLastPlayedAudiobookId(null)
                }
            }
        }

        fun updatePlaybackSpeed(playbackSpeed: Float) {
            viewModelScope.launch {
                userPreferencesRepository.updatePlaybackSpeed(playbackSpeed)
            }
        }

        fun updateSeekBackIncrementMs(seekBackIncrementMs: Long) {
            viewModelScope.launch {
                userPreferencesRepository.updateSeekBackIncrementMs(seekBackIncrementMs)
            }
        }

        fun updateSeekForwardIncrementMs(seekForwardIncrementMs: Long) {
            viewModelScope.launch {
                userPreferencesRepository.updateSeekForwardIncrementMs(seekForwardIncrementMs)
            }
        }

        fun updatePreviousChapterThresholdMs(previousChapterThresholdMs: Long) {
            viewModelScope.launch {
                userPreferencesRepository.updatePreviousChapterThresholdMs(previousChapterThresholdMs)
            }
        }

        fun clearRememberedBook() {
            viewModelScope.launch {
                userPreferencesRepository.updateLastPlayedAudiobookId(null)
                userPreferencesRepository.updateLastSelectedAudiobookId(null)
            }
        }
    }

data class SettingsUiState(
    val rememberLastPlayedBook: Boolean = true,
    val playbackSpeed: Float = 1f,
    val seekBackIncrementMs: Long = 10_000L,
    val seekForwardIncrementMs: Long = 30_000L,
    val previousChapterThresholdMs: Long = 5_000L,
    val lastPlayedTitle: String? = null,
    val hasRememberedBook: Boolean = false,
)
