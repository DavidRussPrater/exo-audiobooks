package com.spatiumapps.exo.audiobooks.presentation

import androidx.lifecycle.viewModelScope
import com.spatiumapps.exo.audiobooks.core.model.Audiobook
import com.spatiumapps.exo.audiobooks.core.storage.LibraryScanner
import com.spatiumapps.exo.audiobooks.core.storage.ScanInput
import androidx.lifecycle.ViewModel
import com.spatiumapps.exo.audiobooks.domain.use_case.GetDataUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    getDataUseCase: GetDataUseCase,
    private val libraryScanner: LibraryScanner
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        _uiState.value = _uiState.value.copy(headerText = getDataUseCase())
    }

    fun scanLibrary(rootUri: String) {
        viewModelScope.launch {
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
}

data class MainUiState(
    val headerText: String = "",
    val isScanning: Boolean = false,
    val selectedRootUri: String? = null,
    val scanSummary: String = "No folder selected",
    val scannedBooks: List<Audiobook> = emptyList(),
    val error: String? = null
)
