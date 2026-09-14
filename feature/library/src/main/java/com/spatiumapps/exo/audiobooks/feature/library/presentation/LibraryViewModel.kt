package com.spatiumapps.exo.audiobooks.feature.library.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spatiumapps.exo.audiobooks.core.library.data.model.LibraryItem
import com.spatiumapps.exo.audiobooks.core.library.data.repository.LibraryRepository
import com.spatiumapps.exo.audiobooks.core.model.Audiobook
import com.spatiumapps.exo.audiobooks.core.model.LibrarySortMode
import com.spatiumapps.exo.audiobooks.core.preferences.repository.UserPreferencesRepository
import com.spatiumapps.exo.audiobooks.feature.library.presentation.model.AudiobookStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LibraryViewModel
    @Inject
    constructor(
        private val libraryRepository: LibraryRepository,
        private val userPreferencesRepository: UserPreferencesRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(LibraryUiState())
        val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

        init {
            observeSavedRoots()
            observeLibrary()
            observeUserPreferences()
        }

        private fun scanSummary(
            bookCount: Int,
            scannedFileCount: Int,
            skippedFileCount: Int,
            errorCount: Int,
        ): String =
            "Books: $bookCount, audio files: $scannedFileCount, " +
                "skipped: $skippedFileCount, errors: $errorCount"

        fun scanLibrary(rootUri: String) {
            viewModelScope.launch {
                _uiState.update { it.copy(isScanning = true, selectedRootUri = rootUri, error = null) }
                runCatching {
                    libraryRepository.saveLibraryRoot(rootUri)
                    libraryRepository.scanAndPersist(roots = listOf(rootUri))
                }.onSuccess { result ->
                    _uiState.update {
                        it.copy(
                            isScanning = false,
                            scannedBooks = result.books,
                            scanSummary =
                                scanSummary(
                                    bookCount = result.books.size,
                                    scannedFileCount = result.scannedFileCount,
                                    skippedFileCount = result.skippedFileCount,
                                    errorCount = result.errors.size,
                                ),
                            error = null,
                        )
                    }
                }.onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            isScanning = false,
                            error = throwable.message ?: "Failed to scan folder",
                        )
                    }
                }
            }
        }

        fun scanSavedRoots() {
            val roots = uiState.value.savedRootUris
            if (roots.isEmpty()) return

            viewModelScope.launch {
                _uiState.update { it.copy(isScanning = true, error = null) }
                runCatching {
                    libraryRepository.scanSavedRoots()
                }.onSuccess { result ->
                    _uiState.update {
                        it.copy(
                            isScanning = false,
                            scanSummary =
                                scanSummary(
                                    bookCount = result.books.size,
                                    scannedFileCount = result.scannedFileCount,
                                    skippedFileCount = result.skippedFileCount,
                                    errorCount = result.errors.size,
                                ),
                            scannedBooks = result.books,
                        )
                    }
                }.onFailure { throwable ->
                    _uiState.update {
                        it.copy(
                            isScanning = false,
                            error = throwable.message ?: "Failed to scan saved roots",
                        )
                    }
                }
            }
        }

        fun removeSavedRoot(rootUri: String) {
            viewModelScope.launch {
                libraryRepository.removeLibraryRoot(rootUri)
            }
        }

        fun updateSortMode(sortMode: LibrarySortMode) {
            viewModelScope.launch {
                userPreferencesRepository.updateLibrarySortMode(sortMode)
            }
        }

        fun updateFilterStatus(filterStatus: AudiobookStatus?) {
            _uiState.update { it.copy(filterStatus = filterStatus) }
        }

        fun updateSearchQuery(query: String) {
            _uiState.update { it.copy(searchQuery = query) }
        }

        fun toggleSearchActive(active: Boolean) {
            _uiState.update {
                it.copy(
                    isSearchActive = active,
                    searchQuery = if (!active) "" else it.searchQuery,
                )
            }
        }

        private fun observeSavedRoots() {
            viewModelScope.launch {
                libraryRepository.observeLibraryRoots().collect { roots ->
                    _uiState.update {
                        it.copy(savedRootUris = roots)
                    }
                }
            }
        }

        private fun observeLibrary() {
            viewModelScope.launch {
                libraryRepository.observeLibrary().collect { library ->
                    _uiState.update {
                        it.copy(libraryItems = library)
                    }
                }
            }
        }

        private fun observeUserPreferences() {
            viewModelScope.launch {
                userPreferencesRepository.observePreferences().collect { prefs ->
                    _uiState.update {
                        it.copy(sortMode = prefs.librarySortMode)
                    }
                }
            }
        }
    }

data class LibraryUiState(
    val isScanning: Boolean = false,
    val selectedRootUri: String? = null,
    val scanSummary: String = "No folder selected",
    val scannedBooks: List<Audiobook> = emptyList(),
    val libraryItems: List<LibraryItem> = emptyList(),
    val savedRootUris: List<String> = emptyList(),
    val sortMode: LibrarySortMode = LibrarySortMode.TITLE,
    val filterStatus: AudiobookStatus? = null,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val error: String? = null,
)
