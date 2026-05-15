package com.spatiumapps.exo.audiobooks.presentation

import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import com.spatiumapps.exo.audiobooks.core.database.dao.LibraryRootDao
import com.spatiumapps.exo.audiobooks.core.database.entity.LibraryRootEntity
import com.spatiumapps.exo.audiobooks.core.model.Audiobook
import com.spatiumapps.exo.audiobooks.core.storage.LibraryScanner
import com.spatiumapps.exo.audiobooks.core.storage.ScanInput
import com.spatiumapps.exo.audiobooks.domain.use_case.GetDataUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    getDataUseCase: GetDataUseCase,
    private val libraryScanner: LibraryScanner,
    private val libraryRootDao: LibraryRootDao
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        _uiState.value = _uiState.value.copy(headerText = getDataUseCase())
        observeSavedRoots()
    }

    fun scanLibrary(rootUri: String) {
        viewModelScope.launch {
            saveRoot(rootUri)
            _uiState.update { it.copy(isScanning = true, selectedRootUri = rootUri, error = null) }
            runCatching {
                libraryScanner.scan(ScanInput(roots = listOf(rootUri)))
            }.onSuccess { result ->
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        scannedBooks = result.books,
                        scanSummary = "Books: ${result.books.size}, audio files: ${result.scannedFileCount}, skipped: ${result.skippedFileCount}, errors: ${result.errors.size}",
                        error = null
                    )
                }
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        error = throwable.message ?: "Failed to scan folder"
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
                libraryScanner.scan(ScanInput(roots = roots))
            }.onSuccess { result ->
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        scanSummary = "Books: ${result.books.size}, audio files: ${result.scannedFileCount}, skipped: ${result.skippedFileCount}, errors: ${result.errors.size}",
                        scannedBooks = result.books
                    )
                }
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        error = throwable.message ?: "Failed to scan saved roots"
                    )
                }
            }
        }
    }

    fun removeSavedRoot(rootUri: String) {
        viewModelScope.launch {
            libraryRootDao.deleteByRootUri(rootUri)
        }
    }

    private fun observeSavedRoots() {
        viewModelScope.launch {
            libraryRootDao.observeAll().collect { roots ->
                _uiState.update {
                    it.copy(savedRootUris = roots.map { root -> root.rootUri })
                }
            }
        }
    }

    private suspend fun saveRoot(rootUri: String) {
        val now = System.currentTimeMillis()
        libraryRootDao.upsert(
            LibraryRootEntity(
                rootUri = rootUri,
                displayName = rootUri.substringAfterLast('/').ifBlank { null },
                addedAtEpochMs = now,
                lastScannedAtEpochMs = now
            )
        )
    }
}

data class MainUiState(
    val headerText: String = "",
    val isScanning: Boolean = false,
    val selectedRootUri: String? = null,
    val scanSummary: String = "No folder selected",
    val scannedBooks: List<Audiobook> = emptyList(),
    val savedRootUris: List<String> = emptyList(),
    val error: String? = null
)
