package com.spatiumapps.exo.audiobooks.core.library.data.repository

import com.spatiumapps.exo.audiobooks.core.library.data.model.LibraryItem
import com.spatiumapps.exo.audiobooks.core.model.Audiobook
import com.spatiumapps.exo.audiobooks.core.model.AudiobookPlaybackPreferences
import com.spatiumapps.exo.audiobooks.core.model.ListeningProgress
import com.spatiumapps.exo.audiobooks.core.storage.ScanResult
import kotlinx.coroutines.flow.Flow

interface LibraryRepository {
    suspend fun scanAndPersist(
        roots: List<String>,
        preferConventionalFolders: Boolean = true,
    ): ScanResult

    suspend fun scanSavedRoots(preferConventionalFolders: Boolean = true): ScanResult

    fun observeLibrary(): Flow<List<LibraryItem>>

    fun observeRecentLibrary(): Flow<List<LibraryItem>>

    fun observeAudiobookDetails(audiobookId: String): Flow<Audiobook?>

    fun observeAudiobookPlaybackPreferences(audiobookId: String): Flow<AudiobookPlaybackPreferences?>

    fun observeProgress(audiobookId: String): Flow<ListeningProgress?>

    suspend fun saveProgress(
        progress: ListeningProgress,
        isCompleted: Boolean = false,
        playbackSpeed: Float = 1f,
    )

    suspend fun getProgress(audiobookId: String): ListeningProgress?

    suspend fun saveAudiobookPlaybackPreferences(preferences: AudiobookPlaybackPreferences)

    suspend fun clearAudiobookPlaybackPreferences(audiobookId: String)

    suspend fun saveLibraryRoot(
        rootUri: String,
        displayName: String? = null,
    )

    fun observeLibraryRoots(): Flow<List<String>>

    suspend fun removeLibraryRoot(rootUri: String)
}
