package com.spatiumapps.exo.audiobooks.feature.player.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spatiumapps.exo.audiobooks.core.library.data.repository.LibraryRepository
import com.spatiumapps.exo.audiobooks.core.model.Audiobook
import com.spatiumapps.exo.audiobooks.core.model.AudiobookPlaybackPreferences
import com.spatiumapps.exo.audiobooks.core.model.Chapter
import com.spatiumapps.exo.audiobooks.core.model.ListeningProgress
import com.spatiumapps.exo.audiobooks.core.model.PlaybackPositionFormat
import com.spatiumapps.exo.audiobooks.core.preferences.model.UserPreferences
import com.spatiumapps.exo.audiobooks.core.preferences.repository.UserPreferencesRepository
import com.spatiumapps.exo.audiobooks.feature.player.player.PlayerEngine
import com.spatiumapps.exo.audiobooks.feature.player.player.PlayerSnapshot
import com.spatiumapps.exo.audiobooks.feature.player.player.shouldSeekToPreviousChapter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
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
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModel
    @Inject
    constructor(
        private val libraryRepository: LibraryRepository,
        private val userPreferencesRepository: UserPreferencesRepository,
        private val playerEngine: PlayerEngine,
    ) : ViewModel() {
        private var loadedAudiobookId: String? = null
        private var loadedChapters: List<Chapter> = emptyList()
        private var sleepTimerJob: Job? = null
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

        private val audiobookIdToPlay: Flow<String?> =
            combine(
                selectedAudiobookId,
                preferredSavedAudiobookId,
                fallbackRecentAudiobookId,
            ) { selected, saved, recent ->
                resolvePreferredAudiobookId(selected, saved, recent)
            }.distinctUntilChanged()

        private val sessionStateFlow: Flow<BookSessionState> =
            audiobookIdToPlay.flatMapLatest { audiobookId ->
                if (audiobookId == null) {
                    kotlinx.coroutines.flow.flowOf(BookSessionState())
                } else {
                    combine(
                        libraryRepository.observeAudiobookDetails(audiobookId),
                        libraryRepository.observeProgress(audiobookId),
                        libraryRepository.observeAudiobookPlaybackPreferences(audiobookId),
                        userPreferences,
                    ) { book, progress, preferences, global ->
                        BookSessionState(book, progress, preferences, global)
                    }
                }
            }

        init {
            observeAudiobookSession()
            observePlayerEngine()
            startAutoSaveProgress()
        }

        private fun observeAudiobookSession() {
            viewModelScope.launch {
                sessionStateFlow.collect { handleSessionStateChange(it) }
            }
        }

        private fun observePlayerEngine() {
            viewModelScope.launch {
                var wasPlaying = false
                var completedAudiobookId: String? = null
                playerEngine.snapshot.collect { engineSnapshot ->
                    updateUiStateFromEngine(engineSnapshot)
                    val audiobookId = _uiState.value.audiobookId
                    if (engineSnapshot.isEnded && completedAudiobookId != audiobookId) {
                        persistCurrentProgress(engineSnapshot, isCompleted = true)
                        completedAudiobookId = audiobookId
                    } else if (wasPlaying && !engineSnapshot.isPlaying) {
                        persistCurrentProgress(engineSnapshot)
                    }
                    if (engineSnapshot.isPlaying) {
                        completedAudiobookId = null
                    }
                    wasPlaying = engineSnapshot.isPlaying
                }
            }
        }

        private fun startAutoSaveProgress() {
            viewModelScope.launch {
                while (isActive) {
                    val engineSnapshot = playerEngine.snapshot.value
                    if (_uiState.value.audiobookId != null && engineSnapshot.isPlaying) {
                        persistCurrentProgress(engineSnapshot)
                    }
                    delay(PROGRESS_SAVE_INTERVAL_MS.milliseconds)
                }
            }
        }

        private fun handleSessionStateChange(sessionState: BookSessionState) {
            val book = sessionState.book
            val progress = sessionState.progress
            if (book == null) {
                handleEmptySession()
                return
            }

            val effectivePreferences =
                resolveEffectivePlaybackPreferences(
                    globalPreferences = sessionState.globalPreferences,
                    audiobookPlaybackPreferences = sessionState.audiobookPlaybackPreferences,
                )

            val didChangeBook = loadedAudiobookId != book.id
            val shouldReloadPlayer = didChangeBook || loadedChapters != book.chapters
            val resumePositionFormat =
                if (loadedAudiobookId == book.id && loadedChapters != book.chapters) {
                    PlaybackPositionFormat.BOOK_RELATIVE
                } else {
                    progress?.positionFormat ?: PlaybackPositionFormat.BOOK_RELATIVE
                }
            val resumeBookPositionMs =
                if (loadedAudiobookId == book.id && loadedChapters != book.chapters) {
                    currentBookPositionMs(playerEngine.snapshot.value)
                } else {
                    progress?.positionMs ?: 0L
                }
            val resumeChapter =
                resolveResumeChapter(
                    chapters = book.chapters,
                    progressChapterId = progress?.chapterId,
                    absolutePositionMs = resumeBookPositionMs,
                )
            val restoredChapterPositionMs =
                resolveRestoredChapterPosition(
                    chapters = book.chapters,
                    chapterId = resumeChapter?.id,
                    savedPositionMs = resumeBookPositionMs,
                    positionFormat = resumePositionFormat,
                )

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

            if (didChangeBook && userPreferences.value.rememberLastPlayedBook) {
                viewModelScope.launch {
                    userPreferencesRepository.updateLastPlayedAudiobookId(book.id)
                }
            }

            if (_uiState.value.playbackSpeed != effectivePreferences.playbackSpeed) {
                playerEngine.setPlaybackSpeed(effectivePreferences.playbackSpeed)
            }

            updateUiStateFromSession(book, resumeChapter, restoredChapterPositionMs, sessionState, effectivePreferences)
        }

        private fun handleEmptySession() {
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
                    chapters = emptyList(),
                    positionMs = 0L,
                    durationMs = 0L,
                    isPlaying = false,
                    isLoading = false,
                    error = "No audiobooks yet. Import one from Library.",
                )
            }
        }

        private fun updateUiStateFromEngine(engineSnapshot: PlayerSnapshot) {
            val currentChapter = loadedChapters.firstOrNull { it.id == engineSnapshot.currentChapterId }
            _uiState.update {
                it.copy(
                    currentChapterId = engineSnapshot.currentChapterId ?: it.currentChapterId,
                    chapterTitle = currentChapter?.title ?: it.chapterTitle,
                    positionMs = engineSnapshot.positionMs,
                    durationMs = engineSnapshot.durationMs.takeIf { d -> d > 0L } ?: it.durationMs,
                    isPlaying = engineSnapshot.isPlaying,
                    isLoading = if (engineSnapshot.error != null) false else it.isLoading,
                    error = engineSnapshot.error,
                )
            }
        }

        private fun updateUiStateFromSession(
            book: Audiobook,
            resumeChapter: Chapter?,
            restoredChapterPositionMs: Long,
            sessionState: BookSessionState,
            effectivePreferences: EffectivePlaybackPreferences,
        ) {
            _uiState.update {
                it.copy(
                    audiobookId = book.id,
                    title = book.title,
                    author = book.author.orEmpty(),
                    coverArtUri = book.coverUri,
                    currentChapterId = resumeChapter?.id,
                    chapterTitle = resumeChapter?.title.orEmpty(),
                    chapterCount = book.chapters.size,
                    chapters =
                        book.chapters.mapIndexed { index, chapter ->
                            PlayerChapterUiModel(
                                id = chapter.id,
                                number = index + 1,
                                title = chapter.title,
                                durationMs = chapter.durationMs,
                            )
                        },
                    positionMs = if (it.isPlaying) it.positionMs else restoredChapterPositionMs,
                    durationMs = resumeChapter?.durationMs ?: 0L,
                    globalPlaybackSpeed = sessionState.globalPreferences.playbackSpeed,
                    seekBackIncrementMs = effectivePreferences.seekBackIncrementMs,
                    seekForwardIncrementMs = effectivePreferences.seekForwardIncrementMs,
                    previousChapterThresholdMs = effectivePreferences.previousChapterThresholdMs,
                    isPlaybackSpeedOverriddenForBook = sessionState.audiobookPlaybackPreferences?.playbackSpeed != null,
                    isLoading = false,
                    error = null,
                )
            }
        }

        fun onSeekBack() {
            playerEngine.seekBy(-_uiState.value.seekBackIncrementMs)
        }

        fun onSeekForward() {
            playerEngine.seekBy(_uiState.value.seekForwardIncrementMs)
        }

        fun onSeekTo(positionMs: Long) {
            val state = _uiState.value
            val chapterId = state.currentChapterId ?: return
            val maximumPositionMs = state.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
            playerEngine.seekToChapter(
                chapterId = chapterId,
                positionMs = positionMs.coerceIn(0L, maximumPositionMs),
            )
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

        fun onSelectChapter(chapterId: String) {
            if (loadedChapters.any { it.id == chapterId }) {
                playerEngine.seekToChapter(chapterId)
            }
        }

        fun onTogglePlayPause() {
            if (_uiState.value.isPlaying) {
                playerEngine.pause()
            } else {
                playerEngine.play()
            }
        }

        fun onSetSleepTimer(durationMs: Long) {
            require(durationMs > 0L) { "Sleep timer duration must be positive." }
            sleepTimerJob?.cancel()
            _uiState.update { it.copy(sleepTimerRemainingMs = durationMs) }
            sleepTimerJob =
                viewModelScope.launch {
                    var remainingMs = durationMs
                    while (isActive && remainingMs > 0L) {
                        delay(SLEEP_TIMER_TICK_MS.milliseconds)
                        if (playerEngine.snapshot.value.isPlaying) {
                            remainingMs = (remainingMs - SLEEP_TIMER_TICK_MS).coerceAtLeast(0L)
                            _uiState.update { state ->
                                state.copy(sleepTimerRemainingMs = remainingMs.takeIf { it > 0L })
                            }
                        }
                    }
                    if (isActive) {
                        playerEngine.pause()
                        _uiState.update { it.copy(sleepTimerRemainingMs = null) }
                    }
                }
        }

        fun onClearSleepTimer() {
            sleepTimerJob?.cancel()
            sleepTimerJob = null
            _uiState.update { it.copy(sleepTimerRemainingMs = null) }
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

        override fun onCleared() {
            sleepTimerJob?.cancel()
            persistCurrentProgress(playerEngine.snapshot.value)
            super.onCleared()
        }

        private fun persistCurrentProgress(
            snapshot: PlayerSnapshot,
            isCompleted: Boolean = false,
        ) {
            val state = _uiState.value
            val audiobookId = state.audiobookId ?: return
            val chapterId = snapshot.currentChapterId ?: state.currentChapterId
            val bookPositionMs =
                calculateBookPosition(
                    chapters = loadedChapters,
                    chapterId = chapterId,
                    positionWithinChapterMs = snapshot.positionMs,
                )

            viewModelScope.launch {
                withContext(NonCancellable) {
                    libraryRepository.saveProgress(
                        progress =
                            ListeningProgress(
                                audiobookId = audiobookId,
                                chapterId = chapterId,
                                positionMs = bookPositionMs,
                                updatedAtEpochMs = System.currentTimeMillis(),
                                positionFormat = PlaybackPositionFormat.BOOK_RELATIVE,
                            ),
                        isCompleted = isCompleted,
                        playbackSpeed = state.playbackSpeed,
                    )
                }
            }
        }

        private fun currentBookPositionMs(snapshot: PlayerSnapshot): Long =
            calculateBookPosition(
                chapters = loadedChapters,
                chapterId = snapshot.currentChapterId ?: _uiState.value.currentChapterId,
                positionWithinChapterMs = snapshot.positionMs,
            )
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
): Chapter? {
    if (absolutePositionMs <= 0L && chapters.none { it.durationMs > 0L }) {
        return chapters.firstOrNull()
    }

    return progressChapterId
        ?.let { chapterId -> chapters.firstOrNull { it.id == chapterId } }
        ?: resolveChapterForBookPosition(chapters, absolutePositionMs)
        ?: chapters.firstOrNull()
}

internal fun calculateBookPosition(
    chapters: List<Chapter>,
    chapterId: String?,
    positionWithinChapterMs: Long,
): Long {
    val chapterIndex = chapters.indexOfFirst { it.id == chapterId }
    if (chapterIndex < 0) return positionWithinChapterMs.coerceAtLeast(0L)

    val completedChaptersDurationMs =
        chapters.take(chapterIndex).sumOf { chapter -> chapter.durationMs.coerceAtLeast(0L) }
    val currentChapterDurationMs = chapters[chapterIndex].durationMs.coerceAtLeast(0L)
    return completedChaptersDurationMs +
        positionWithinChapterMs.coerceIn(0L, currentChapterDurationMs.takeIf { it > 0L } ?: Long.MAX_VALUE)
}

internal fun resolveChapterForBookPosition(
    chapters: List<Chapter>,
    bookPositionMs: Long,
): Chapter? {
    if (chapters.isEmpty()) return null
    val targetPositionMs = bookPositionMs.coerceAtLeast(0L)
    if (targetPositionMs == 0L || chapters.none { it.durationMs > 0L }) {
        return chapters.first()
    }

    var chapterStartMs = 0L
    chapters.forEach { chapter ->
        val chapterEndMs = chapterStartMs + chapter.durationMs.coerceAtLeast(0L)
        if (targetPositionMs < chapterEndMs) return chapter
        chapterStartMs = chapterEndMs
    }
    return chapters.last()
}

internal fun resolvePositionWithinChapter(
    chapters: List<Chapter>,
    chapterId: String?,
    bookPositionMs: Long,
): Long {
    val chapterIndex = chapters.indexOfFirst { it.id == chapterId }
    if (chapterIndex < 0) return bookPositionMs.coerceAtLeast(0L)
    val chapterStartMs =
        chapters.take(chapterIndex).sumOf { chapter -> chapter.durationMs.coerceAtLeast(0L) }
    val positionWithinChapterMs = (bookPositionMs - chapterStartMs).coerceAtLeast(0L)
    val chapterDurationMs = chapters[chapterIndex].durationMs
    return if (chapterDurationMs > 0L) {
        positionWithinChapterMs.coerceAtMost(chapterDurationMs)
    } else {
        positionWithinChapterMs
    }
}

internal fun resolveRestoredChapterPosition(
    chapters: List<Chapter>,
    chapterId: String?,
    savedPositionMs: Long,
    positionFormat: PlaybackPositionFormat,
): Long =
    when (positionFormat) {
        PlaybackPositionFormat.CHAPTER_RELATIVE -> {
            savedPositionMs.coerceAtLeast(0L)
        }

        PlaybackPositionFormat.BOOK_RELATIVE -> {
            resolvePositionWithinChapter(
                chapters = chapters,
                chapterId = chapterId,
                bookPositionMs = savedPositionMs,
            )
        }
    }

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
private const val SLEEP_TIMER_TICK_MS = 1_000L
