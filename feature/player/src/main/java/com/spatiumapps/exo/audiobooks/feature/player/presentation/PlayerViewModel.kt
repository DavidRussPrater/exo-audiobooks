package com.spatiumapps.exo.audiobooks.feature.player.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spatiumapps.exo.audiobooks.core.library.data.repository.LibraryRepository
import com.spatiumapps.exo.audiobooks.core.model.ListeningProgress
import com.spatiumapps.exo.audiobooks.feature.player.player.PlayerEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModel
    @Inject
    constructor(
        private val libraryRepository: LibraryRepository,
        private val playerEngine: PlayerEngine,
    ) : ViewModel() {
        private var loadedAudiobookId: String? = null
        private val selectedAudiobookId = MutableStateFlow<String?>(null)

        private val fallbackAudiobookId: StateFlow<String?> =
            libraryRepository
                .observeLibrary()
                .map { library -> library.firstOrNull()?.id }
                .distinctUntilChanged()
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5_000),
                    initialValue = null,
                )

        private val _uiState = MutableStateFlow(PlayerUiState(isLoading = true))
        val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

        init {
            viewModelScope.launch {
                selectedAudiobookId
                    .combine(fallbackAudiobookId) { selected, fallback -> selected ?: fallback }
                    .distinctUntilChanged()
                    .flatMapLatest { audiobookId ->
                        if (audiobookId == null) {
                            kotlinx.coroutines.flow.flowOf(null to null)
                        } else {
                            combine(
                                libraryRepository.observeAudiobookDetails(audiobookId),
                                libraryRepository.observeProgress(audiobookId),
                            ) { book, progress ->
                                book to progress
                            }
                        }
                    }.collect { (book, progress) ->
                        if (book == null) {
                            loadedAudiobookId = null
                            _uiState.update {
                                it.copy(
                                    audiobookId = null,
                                    title = "",
                                    author = "",
                                    coverArtUri = null,
                                    currentChapterId = null,
                                    chapterTitle = "",
                                    chapterCount = 0,
                                    positionMs = 0L,
                                    durationMs = 0L,
                                    isPlaying = false,
                                    isLoading = false,
                                    error = "No audiobooks yet. Import one from Library.",
                                )
                            }
                            return@collect
                        }

                        val currentChapter =
                            progress
                                ?.chapterId
                                ?.let { chapterId -> book.chapters.firstOrNull { it.id == chapterId } }
                                ?: book.chapters.firstOrNull()
                        if (loadedAudiobookId != book.id) {
                            playerEngine.load(
                                chapters = book.chapters,
                                startChapterId = currentChapter?.id,
                                startPositionMs = progress?.positionMs ?: 0L,
                            )
                            loadedAudiobookId = book.id
                        }
                        _uiState.update {
                            val dbPositionMs = progress?.positionMs ?: 0L
                            it.copy(
                                audiobookId = book.id,
                                title = book.title,
                                author = book.author.orEmpty(),
                                coverArtUri = book.coverUri,
                                currentChapterId = currentChapter?.id,
                                chapterTitle = currentChapter?.title.orEmpty(),
                                chapterCount = book.chapters.size,
                                // While actively playing, trust the live engine snapshot to avoid UI snapping.
                                positionMs = if (it.isPlaying) it.positionMs else dbPositionMs,
                                // Player UI seekbar is chapter-based, so keep duration chapter-scoped.
                                durationMs = currentChapter?.durationMs ?: 0L,
                                isLoading = false,
                                error = null,
                            )
                        }
                    }
            }

            viewModelScope.launch {
                var wasPlaying = false
                playerEngine.snapshot.collect { snapshot ->
                    val isNowPlaying = snapshot.isPlaying
                    _uiState.update {
                        it.copy(
                            currentChapterId = snapshot.currentChapterId ?: it.currentChapterId,
                            positionMs = snapshot.positionMs,
                            durationMs =
                                snapshot.durationMs.takeIf { value -> value > 0L }
                                    ?: it.durationMs,
                            isPlaying = isNowPlaying,
                        )
                    }
                    if (wasPlaying && !isNowPlaying) {
                        persistCurrentProgress()
                    }
                    wasPlaying = isNowPlaying
                }
            }

            viewModelScope.launch {
                while (isActive) {
                    val state = _uiState.value
                    val audiobookId = state.audiobookId
                    if (audiobookId != null && state.isPlaying) {
                        persistCurrentProgress()
                    }
                    delay(PROGRESS_SAVE_INTERVAL_MS)
                }
            }
        }

        fun saveProgress(positionMs: Long) {
            val state = _uiState.value
            val audiobookId = state.audiobookId ?: return

            viewModelScope.launch {
                libraryRepository.saveProgress(
                    progress =
                        ListeningProgress(
                            audiobookId = audiobookId,
                            chapterId = state.currentChapterId,
                            positionMs = positionMs,
                            updatedAtEpochMs = System.currentTimeMillis(),
                        ),
                    playbackSpeed = state.playbackSpeed,
                )
            }
        }

        fun onSeekBack() {
            playerEngine.seekBy(-SEEK_FORWARD_MS)
        }

        fun onSeekForward() {
            playerEngine.seekBy(SEEK_FORWARD_MS)
        }

        fun onTogglePlayPause() {
            if (_uiState.value.isPlaying) {
                playerEngine.pause()
            } else {
                playerEngine.play()
            }
        }

        private fun persistCurrentProgress() {
            val state = _uiState.value
            val audiobookId = state.audiobookId ?: return
            viewModelScope.launch {
                libraryRepository.saveProgress(
                    progress =
                        ListeningProgress(
                            audiobookId = audiobookId,
                            chapterId = state.currentChapterId,
                            positionMs = state.positionMs,
                            updatedAtEpochMs = System.currentTimeMillis(),
                        ),
                    playbackSpeed = state.playbackSpeed,
                )
            }
        }
    }

private const val SEEK_FORWARD_MS = 30_000L
private const val PROGRESS_SAVE_INTERVAL_MS = 5_000L
