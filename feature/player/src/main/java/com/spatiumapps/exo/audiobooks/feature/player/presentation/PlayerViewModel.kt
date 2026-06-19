package com.spatiumapps.exo.audiobooks.feature.player.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spatiumapps.exo.audiobooks.core.library.data.repository.LibraryRepository
import com.spatiumapps.exo.audiobooks.core.model.Audiobook
import com.spatiumapps.exo.audiobooks.core.model.AudiobookPlaybackPreferences
import com.spatiumapps.exo.audiobooks.core.model.Chapter
import com.spatiumapps.exo.audiobooks.core.model.ListeningProgress
import com.spatiumapps.exo.audiobooks.core.preferences.model.UserPreferences
import com.spatiumapps.exo.audiobooks.core.preferences.repository.UserPreferencesRepository
import com.spatiumapps.exo.audiobooks.feature.player.player.PlaybackController
import com.spatiumapps.exo.audiobooks.feature.player.player.PlayerEngine
import com.spatiumapps.exo.audiobooks.feature.player.player.shouldSeekToPreviousChapter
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
        private val userPreferencesRepository: UserPreferencesRepository,
        private val playbackController: PlaybackController,
        private val playerEngine: PlayerEngine,
    ) : ViewModel() {
        private var loadedAudiobookId: String? = null
        private var loadedChapters: List<Chapter> = emptyList()
        private val selectedAudiobookId = MutableStateFlow<String?>(null)
        private val userPreferences: StateFlow<UserPreferences> =
            userPreferencesRepository
                .observePreferences()
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5_000),
                    initialValue = UserPreferences(),
                )

        private val fallbackRecentAudiobookId: StateFlow<String?> =
            libraryRepository
                .observeRecentLibrary()
                .map { library -> library.firstOrNull()?.id }
                .distinctUntilChanged()
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5_000),
                    initialValue = null,
                )

        private val preferredSavedAudiobookId: StateFlow<String?> =
            userPreferences
                .map { preferences ->
                    if (preferences.rememberLastPlayedBook) {
                        preferences.lastPlayedAudiobookId ?: preferences.lastSelectedAudiobookId
                    } else {
                        null
                    }
                }.distinctUntilChanged()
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
                    .combine(preferredSavedAudiobookId) { selected, saved ->
                        selected to saved
                    }.combine(fallbackRecentAudiobookId) { (selected, saved), recent ->
                        resolvePreferredAudiobookId(
                            selectedAudiobookId = selected,
                            savedAudiobookId = saved,
                            recentAudiobookId = recent,
                        )
                    }.distinctUntilChanged()
                    .flatMapLatest { audiobookId ->
                        if (audiobookId == null) {
                            kotlinx.coroutines.flow.flowOf(BookSessionState())
                        } else {
                            combine(
                                libraryRepository.observeAudiobookDetails(audiobookId),
                                libraryRepository.observeProgress(audiobookId),
                                libraryRepository.observeAudiobookPlaybackPreferences(audiobookId),
                                userPreferences,
                            ) { book, progress, audiobookPlaybackPreferences, globalPreferences ->
                                BookSessionState(
                                    book = book,
                                    progress = progress,
                                    audiobookPlaybackPreferences = audiobookPlaybackPreferences,
                                    globalPreferences = globalPreferences,
                                )
                            }
                        }
                    }.collect { sessionState ->
                        val book = sessionState.book
                        val progress = sessionState.progress
                        if (book == null) {
                            loadedAudiobookId = null
                            loadedChapters = emptyList()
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

                        val effectivePlaybackPreferences =
                            resolveEffectivePlaybackPreferences(
                                globalPreferences = sessionState.globalPreferences,
                                audiobookPlaybackPreferences = sessionState.audiobookPlaybackPreferences,
                            )

                        val didChangeBook = loadedAudiobookId != book.id
                        val shouldReloadPlayer =
                            didChangeBook || loadedChapters != book.chapters
                        val resumeAbsolutePositionMs =
                            if (loadedAudiobookId == book.id && loadedChapters != book.chapters) {
                                currentAbsolutePositionMs()
                            } else {
                                progress?.positionMs ?: 0L
                            }
                        val resumeChapter =
                            resolveResumeChapter(
                                chapters = book.chapters,
                                progressChapterId = progress?.chapterId,
                                absolutePositionMs = resumeAbsolutePositionMs,
                            )
                        val restoredChapterPositionMs =
                            (
                                resumeAbsolutePositionMs - (
                                    resumeChapter?.startPositionMs
                                        ?: 0L
                                )
                            ).coerceAtLeast(0L)
                        if (shouldReloadPlayer) {
                            playerEngine.load(
                                audiobookTitle = book.title,
                                audiobookAuthor = book.author,
                                coverArtUri = book.coverUri,
                                chapters = book.chapters,
                                startChapterId = resumeChapter?.id,
                                startPositionMs = restoredChapterPositionMs,
                            )
                            loadedAudiobookId = book.id
                            loadedChapters = book.chapters
                        }
                        if (didChangeBook) {
                            if (userPreferences.value.rememberLastPlayedBook) {
                                userPreferencesRepository.updateLastPlayedAudiobookId(book.id)
                            }
                        }
                        if (_uiState.value.playbackSpeed != effectivePlaybackPreferences.playbackSpeed) {
                            playbackController.setPlaybackSpeed(effectivePlaybackPreferences.playbackSpeed)
                        }
                        _uiState.update {
                            it.copy(
                                audiobookId = book.id,
                                title = book.title,
                                author = book.author.orEmpty(),
                                coverArtUri = book.coverUri,
                                currentChapterId = resumeChapter?.id,
                                chapterTitle = resumeChapter?.title.orEmpty(),
                                chapterCount = book.chapters.size,
                                // While actively playing, trust the live engine snapshot to avoid UI snapping.
                                positionMs = if (it.isPlaying) it.positionMs else restoredChapterPositionMs,
                                // Player UI seekbar is chapter-based, so keep duration chapter-scoped.
                                durationMs = resumeChapter?.durationMs ?: 0L,
                                globalPlaybackSpeed = sessionState.globalPreferences.playbackSpeed,
                                seekBackIncrementMs = effectivePlaybackPreferences.seekBackIncrementMs,
                                seekForwardIncrementMs = effectivePlaybackPreferences.seekForwardIncrementMs,
                                previousChapterThresholdMs = effectivePlaybackPreferences.previousChapterThresholdMs,
                                isPlaybackSpeedOverriddenForBook = sessionState.audiobookPlaybackPreferences?.playbackSpeed != null,
                                isLoading = false,
                                error = null,
                            )
                        }
                    }
            }

            viewModelScope.launch {
                var wasPlaying = false
                combine(
                    playbackController.state,
                    playerEngine.snapshot,
                ) { controllerState, engineSnapshot ->
                    controllerState to engineSnapshot
                }.collect { (controllerState, engineSnapshot) ->
                    if (!controllerState.isConnected && controllerState.error == null) {
                        return@collect
                    }
                    val currentChapter =
                        loadedChapters.firstOrNull { it.id == engineSnapshot.currentChapterId }
                    val isNowPlaying = controllerState.isPlaying
                    _uiState.update {
                        it.copy(
                            currentChapterId = engineSnapshot.currentChapterId ?: it.currentChapterId,
                            chapterTitle = currentChapter?.title ?: it.chapterTitle,
                            positionMs = engineSnapshot.positionMs,
                            durationMs =
                                engineSnapshot.durationMs.takeIf { value -> value > 0L }
                                    ?: it.durationMs,
                            isPlaying = isNowPlaying,
                            playbackSpeed = controllerState.playbackSpeed,
                            isLoading = if (controllerState.error != null) false else it.isLoading,
                            error = controllerState.error,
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

        fun onSeekBack() {
            playerEngine.seekBy(-_uiState.value.seekBackIncrementMs)
        }

        fun onSeekForward() {
            playerEngine.seekBy(_uiState.value.seekForwardIncrementMs)
        }

        fun onPreviousChapter() {
            val currentIndex = loadedChapters.indexOfFirst { it.id == _uiState.value.currentChapterId }
            if (currentIndex < 0) return

            val shouldGoToPreviousChapter =
                shouldSeekToPreviousChapter(
                    positionWithinChapterMs = _uiState.value.positionMs,
                    thresholdMs = _uiState.value.previousChapterThresholdMs,
                )
            val targetChapter =
                if (shouldGoToPreviousChapter) {
                    loadedChapters.getOrNull(currentIndex - 1)
                } else {
                    loadedChapters.getOrNull(currentIndex)
                } ?: loadedChapters.getOrNull(currentIndex)

            targetChapter?.let { chapter ->
                playerEngine.seekToChapter(chapter.id)
            }
        }

        fun onNextChapter() {
            val currentIndex = loadedChapters.indexOfFirst { it.id == _uiState.value.currentChapterId }
            if (currentIndex < 0) return

            loadedChapters.getOrNull(currentIndex + 1)?.let { nextChapter ->
                playerEngine.seekToChapter(nextChapter.id)
            }
        }

        fun onTogglePlayPause() {
            if (_uiState.value.isPlaying) {
                playbackController.pause()
            } else {
                playbackController.play()
            }
        }

        fun selectAudiobook(audiobookId: String) {
            selectedAudiobookId.value = audiobookId
            viewModelScope.launch {
                userPreferencesRepository.updateLastSelectedAudiobookId(audiobookId)
            }
        }

        fun onSetBookPlaybackSpeed(playbackSpeed: Float) {
            val audiobookId = _uiState.value.audiobookId ?: return
            viewModelScope.launch {
                libraryRepository.saveAudiobookPlaybackPreferences(
                    AudiobookPlaybackPreferences(
                        audiobookId = audiobookId,
                        playbackSpeed = playbackSpeed,
                    ),
                )
            }
        }

        fun onClearBookPlaybackSpeedOverride() {
            val audiobookId = _uiState.value.audiobookId ?: return
            viewModelScope.launch {
                libraryRepository.clearAudiobookPlaybackPreferences(audiobookId)
            }
        }

        private fun persistCurrentProgress() {
            val state = _uiState.value
            val audiobookId = state.audiobookId ?: return
            val chapterStartPositionMs =
                loadedChapters.firstOrNull { it.id == state.currentChapterId }?.startPositionMs ?: 0L
            viewModelScope.launch {
                libraryRepository.saveProgress(
                    progress =
                        ListeningProgress(
                            audiobookId = audiobookId,
                            chapterId = state.currentChapterId,
                            positionMs = chapterStartPositionMs + state.positionMs,
                            updatedAtEpochMs = System.currentTimeMillis(),
                        ),
                    playbackSpeed = state.playbackSpeed,
                )
            }
        }

        private fun currentAbsolutePositionMs(): Long {
            val state = _uiState.value
            val chapterStartPositionMs =
                loadedChapters.firstOrNull { it.id == state.currentChapterId }?.startPositionMs ?: 0L
            return chapterStartPositionMs + state.positionMs
        }
    }

internal fun resolveChapterForPosition(
    chapters: List<Chapter>,
    absolutePositionMs: Long,
): Chapter? {
    val sortedChapters = chapters.sortedBy { it.startPositionMs }
    val distinctOffsets = sortedChapters.map { it.startPositionMs }.distinct()

    if (distinctOffsets.size <= 1) {
        return sortedChapters.firstOrNull()
    }

    return sortedChapters.lastOrNull { chapter -> absolutePositionMs >= chapter.startPositionMs }
        ?: sortedChapters.firstOrNull()
}

internal fun resolveResumeChapter(
    chapters: List<Chapter>,
    progressChapterId: String?,
    absolutePositionMs: Long,
): Chapter? =
    progressChapterId
        ?.let { chapterId -> chapters.firstOrNull { it.id == chapterId } }
        ?: resolveChapterForPosition(
            chapters = chapters,
            absolutePositionMs = absolutePositionMs,
        )
        ?: chapters.firstOrNull()

internal fun resolvePreferredAudiobookId(
    selectedAudiobookId: String?,
    savedAudiobookId: String?,
    recentAudiobookId: String?,
): String? = selectedAudiobookId ?: savedAudiobookId ?: recentAudiobookId

internal fun resolveEffectivePlaybackPreferences(
    globalPreferences: UserPreferences,
    audiobookPlaybackPreferences: AudiobookPlaybackPreferences?,
): EffectivePlaybackPreferences =
    EffectivePlaybackPreferences(
        playbackSpeed = audiobookPlaybackPreferences?.playbackSpeed ?: globalPreferences.playbackSpeed,
        seekBackIncrementMs = audiobookPlaybackPreferences?.seekBackIncrementMs ?: globalPreferences.seekBackIncrementMs,
        seekForwardIncrementMs = audiobookPlaybackPreferences?.seekForwardIncrementMs ?: globalPreferences.seekForwardIncrementMs,
        previousChapterThresholdMs =
            audiobookPlaybackPreferences?.previousChapterThresholdMs ?: globalPreferences.previousChapterThresholdMs,
    )

private data class BookSessionState(
    val book: Audiobook? = null,
    val progress: ListeningProgress? = null,
    val audiobookPlaybackPreferences: AudiobookPlaybackPreferences? = null,
    val globalPreferences: UserPreferences = UserPreferences(),
)

internal data class EffectivePlaybackPreferences(
    val playbackSpeed: Float,
    val seekBackIncrementMs: Long,
    val seekForwardIncrementMs: Long,
    val previousChapterThresholdMs: Long,
)

private const val PROGRESS_SAVE_INTERVAL_MS = 5_000L
