package com.spatiumapps.exo.audiobooks.feature.player.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.spatiumapps.exo.audiobooks.core.model.Chapter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class Media3PlayerEngine
    @Inject
    constructor(
        @param:ApplicationContext private val appContext: Context,
        private val player: ExoPlayer,
    ) : PlayerEngine {
        private val _snapshot = MutableStateFlow(PlayerSnapshot())
        override val snapshot: StateFlow<PlayerSnapshot> = _snapshot.asStateFlow()
        private val playerHandler = Handler(player.applicationLooper)
        private val positionUpdateIntervalMs = 250L
        private var isPositionTickerRunning = false
        private var isReleased = false
        private var mediaController: MediaController? = null

        private val positionTicker =
            object : Runnable {
                override fun run() {
                    if (isReleased) return
                    emitSnapshot()
                    if (player.isPlaying) {
                        playerHandler.postDelayed(this, positionUpdateIntervalMs)
                    } else {
                        isPositionTickerRunning = false
                    }
                }
            }
        private val playerListener =
            object : Player.Listener {
                override fun onEvents(
                    player: Player,
                    events: Player.Events,
                ) {
                    ensurePlaybackServiceStartedIfNeeded()
                    if (
                        events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED) ||
                        events.contains(Player.EVENT_IS_PLAYING_CHANGED) ||
                        events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)
                    ) {
                        syncPositionTicker()
                    }
                    emitSnapshot()
                }

                override fun onPlayerError(error: PlaybackException) {
                    emitSnapshot(
                        error = error.message?.takeIf { it.isNotBlank() } ?: "Playback failed",
                    )
                }
            }

        private var loadedChapters: List<Chapter> = emptyList()
        private var loadedChapterIds: List<String> = emptyList()
        private var loadedAudiobookTitle: String = ""
        private var loadedAudiobookAuthor: String? = null
        private var loadedCoverArtUri: String? = null
        private var lastSyncedChapterId: String? = null
        private var playbackMode: PlaybackMode = PlaybackMode.Playlist

        init {
            player.addListener(playerListener)
        }

        override fun load(
            audiobookTitle: String,
            audiobookAuthor: String?,
            coverArtUri: String?,
            chapters: List<Chapter>,
            startChapterId: String?,
            startPositionMs: Long,
        ) {
            runOnPlayerThread {
                if (chapters.isEmpty()) return@runOnPlayerThread

                loadedChapters = chapters.sortedBy { it.startPositionMs }
                loadedAudiobookTitle = audiobookTitle
                loadedAudiobookAuthor = audiobookAuthor
                loadedCoverArtUri = coverArtUri
                lastSyncedChapterId = null
                playbackMode =
                    if (loadedChapters.map { it.sourceUri }.distinct().size == 1) {
                        PlaybackMode.SingleSource
                    } else {
                        PlaybackMode.Playlist
                    }

                when (playbackMode) {
                    PlaybackMode.SingleSource -> {
                        val sourceUri = loadedChapters.first().sourceUri.toUri()
                        val currentSource =
                            player.currentMediaItem
                                ?.localConfiguration
                                ?.uri
                                ?.toString()
                        if (currentSource != loadedChapters.first().sourceUri) {
                            player.setMediaItem(
                                MediaItem
                                    .Builder()
                                    .setMediaId(loadedChapters.first().sourceUri)
                                    .setUri(sourceUri)
                                    .setMediaMetadata(
                                        buildMediaMetadata(
                                            audiobookTitle = audiobookTitle,
                                            audiobookAuthor = audiobookAuthor,
                                            coverArtUri = coverArtUri,
                                            chapterTitle =
                                                startChapterId
                                                    ?.let { chapterId ->
                                                        loadedChapters.firstOrNull { it.id == chapterId }?.title
                                                    }
                                                    ?: loadedChapters.firstOrNull()?.title,
                                        ),
                                    ).build(),
                                true,
                            )
                            loadedChapterIds = loadedChapters.map { it.id }
                        }
                        val startChapter =
                            loadedChapters.firstOrNull { it.id == startChapterId }
                                ?: loadedChapters.first()
                        val absoluteStart =
                            startChapter.startPositionMs + startPositionMs.coerceAtLeast(0L)
                        player.seekTo(0, absoluteStart)
                    }

                    PlaybackMode.Playlist -> {
                        val chapterIds = loadedChapters.map { it.id }
                        if (chapterIds != loadedChapterIds) {
                            val mediaItems =
                                loadedChapters.map { chapter ->
                                    MediaItem
                                        .Builder()
                                        .setMediaId(chapter.id)
                                        .setUri(chapter.sourceUri.toUri())
                                        .setMediaMetadata(
                                            buildMediaMetadata(
                                                audiobookTitle = audiobookTitle,
                                                audiobookAuthor = audiobookAuthor,
                                                coverArtUri = coverArtUri,
                                                chapterTitle = chapter.title,
                                            ),
                                        ).build()
                                }
                            player.setMediaItems(mediaItems, true)
                            loadedChapterIds = chapterIds
                        }
                        val startIndex =
                            loadedChapters.indexOfFirst { it.id == startChapterId }.takeIf { it >= 0 }
                                ?: 0
                        player.seekTo(startIndex, startPositionMs.coerceAtLeast(0L))
                    }
                }
                player.prepare()
                emitSnapshot(error = null)
                syncPositionTicker()
            }
        }

        override fun play() {
            runOnPlayerThread {
                player.playWhenReady = true
                ensurePlaybackServiceStartedIfNeeded()
                connectMediaControllerIfNeeded()
                player.play()
                emitSnapshot()
                syncPositionTicker()
            }
        }

        override fun pause() {
            runOnPlayerThread {
                player.pause()
                emitSnapshot()
                syncPositionTicker()
            }
        }

        override fun setPlaybackSpeed(speed: Float) {
            runOnPlayerThread {
                player.setPlaybackSpeed(speed)
                emitSnapshot()
            }
        }

        override fun seekBy(deltaMs: Long) {
            runOnPlayerThread {
                val shouldResumePlayback = player.isPlaying || player.playWhenReady
                when (playbackMode) {
                    PlaybackMode.SingleSource -> {
                        val durationMs =
                            player.duration.takeIf { rawDuration ->
                                rawDuration != C.TIME_UNSET && rawDuration >= 0L
                            } ?: 0L
                        val targetPositionMs =
                            computeSingleSourceSeekPosition(
                                currentPositionMs = player.currentPosition,
                                deltaMs = deltaMs,
                                durationMs = durationMs,
                            )
                        player.seekTo(0, targetPositionMs)
                        if (durationMs in 1..targetPositionMs) {
                            player.pause()
                        }
                    }

                    PlaybackMode.Playlist -> {
                        val duration = player.duration
                        val target = (player.currentPosition + deltaMs).coerceAtLeast(0L)
                        if (duration != C.TIME_UNSET && target >= duration) {
                            if (player.hasNextMediaItem()) {
                                player.seekToNextMediaItem()
                            } else {
                                player.pause()
                            }
                        } else {
                            player.seekTo(target)
                        }
                    }
                }
                if (shouldResumePlayback && !player.isPlaying) {
                    player.playWhenReady = true
                    player.play()
                }
                emitSnapshot()
                syncPositionTicker()
            }
        }

        override fun seekToChapter(
            chapterId: String,
            positionMs: Long,
        ) {
            runOnPlayerThread {
                val targetChapter = loadedChapters.firstOrNull { it.id == chapterId } ?: return@runOnPlayerThread
                val shouldResumePlayback = player.isPlaying || player.playWhenReady

                when (playbackMode) {
                    PlaybackMode.SingleSource -> {
                        val targetPositionMs =
                            (targetChapter.startPositionMs + positionMs.coerceAtLeast(0L))
                                .coerceAtLeast(0L)
                        player.seekTo(0, targetPositionMs)
                    }

                    PlaybackMode.Playlist -> {
                        val targetIndex = loadedChapters.indexOfFirst { it.id == chapterId }
                        if (targetIndex >= 0) {
                            player.seekTo(targetIndex, positionMs.coerceAtLeast(0L))
                        }
                    }
                }

                if (shouldResumePlayback && !player.isPlaying) {
                    player.playWhenReady = true
                    player.play()
                }
                emitSnapshot()
                syncPositionTicker()
            }
        }

        override fun seekToPreviousChapter() {
            runOnPlayerThread {
                val shouldResumePlayback = player.isPlaying || player.playWhenReady
                when (playbackMode) {
                    PlaybackMode.SingleSource -> {
                        val currentChapter = currentChapterForPosition(player.currentPosition)
                        val currentChapterStartMs = currentChapter?.startPositionMs ?: 0L
                        val currentIndex = loadedChapters.indexOfFirst { it.id == currentChapter?.id }
                        val positionWithinChapterMs =
                            (player.currentPosition - currentChapterStartMs).coerceAtLeast(0L)
                        val shouldGoToPreviousChapter =
                            shouldSeekToPreviousChapter(
                                positionWithinChapterMs = positionWithinChapterMs,
                                thresholdMs = PREVIOUS_CHAPTER_THRESHOLD_MS,
                            )
                        val previousChapter = loadedChapters.getOrNull(currentIndex - 1)

                        if (shouldGoToPreviousChapter && previousChapter != null) {
                            player.seekTo(0, previousChapter.startPositionMs)
                        } else {
                            player.seekTo(0, currentChapterStartMs)
                        }
                    }

                    PlaybackMode.Playlist -> {
                        val shouldGoToPreviousChapter =
                            shouldSeekToPreviousChapter(
                                positionWithinChapterMs = player.currentPosition.coerceAtLeast(0L),
                                thresholdMs = PREVIOUS_CHAPTER_THRESHOLD_MS,
                            )

                        if (shouldGoToPreviousChapter && player.hasPreviousMediaItem()) {
                            player.seekToPreviousMediaItem()
                        } else {
                            player.seekTo(player.currentMediaItemIndex.coerceAtLeast(0), 0L)
                        }
                    }
                }
                if (shouldResumePlayback && !player.isPlaying) {
                    player.playWhenReady = true
                    player.play()
                }
                emitSnapshot()
                syncPositionTicker()
            }
        }

        override fun seekToNextChapter() {
            runOnPlayerThread {
                val currentChapter = currentChapterForPosition(player.currentPosition)
                val currentIndex = loadedChapters.indexOfFirst { it.id == currentChapter?.id }
                val nextChapter = loadedChapters.getOrNull(currentIndex + 1)

                if (nextChapter != null) {
                    seekToChapter(nextChapter.id)
                } else {
                    player.pause()
                    emitSnapshot()
                    syncPositionTicker()
                }
            }
        }

        override fun release() {
            runOnPlayerThread {
                isReleased = true
                mediaController?.release()
                mediaController = null
                player.removeListener(playerListener)
                playerHandler.removeCallbacks(positionTicker)
                isPositionTickerRunning = false
                if (isPlaybackServiceRunning()) {
                    stopPlaybackService()
                } else {
                    player.release()
                }
            }
        }

        private fun emitSnapshot(error: String? = _snapshot.value.error) {
            val currentChapter =
                when (playbackMode) {
                    PlaybackMode.SingleSource -> {
                        currentChapterForPosition(player.currentPosition)
                    }

                    PlaybackMode.Playlist -> {
                        loadedChapters.firstOrNull { it.id == player.currentMediaItem?.mediaId }
                            ?: currentChapterForPosition(player.currentPosition)
                    }
                }
            syncCurrentMediaMetadata(currentChapter)
            val durationMs =
                when (playbackMode) {
                    PlaybackMode.SingleSource -> {
                        currentChapter
                            ?.durationMs
                            ?.takeIf { it > 0L }
                            ?: player.duration
                                .takeUnless { it == C.TIME_UNSET }
                                ?.let { fileDurationMs ->
                                    (fileDurationMs - (currentChapter?.startPositionMs ?: 0L)).coerceAtLeast(0L)
                                }
                            ?: 0L
                    }

                    PlaybackMode.Playlist -> {
                        currentChapter?.durationMs
                            ?: when (val rawDuration = player.duration) {
                                C.TIME_UNSET -> 0L
                                else -> rawDuration.coerceAtLeast(0L)
                            }
                    }
                }
            val positionMs =
                when (playbackMode) {
                    PlaybackMode.SingleSource -> {
                        val chapterStartMs = currentChapter?.startPositionMs ?: 0L
                        (player.currentPosition - chapterStartMs)
                            .coerceAtLeast(0L)
                            .let { pos ->
                                if (durationMs > 0) pos.coerceAtMost(durationMs) else pos
                            }
                    }

                    PlaybackMode.Playlist -> {
                        player.currentPosition
                            .coerceAtLeast(0L)
                            .coerceAtMost(durationMs.coerceAtLeast(0L))
                    }
                }
            _snapshot.value =
                PlayerSnapshot(
                    isPlaying = player.isPlaying,
                    isEnded = player.playbackState == Player.STATE_ENDED,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    currentChapterId = currentChapter?.id ?: player.currentMediaItem?.mediaId,
                    error = error,
                )
        }

        private inline fun runOnPlayerThread(crossinline block: () -> Unit) {
            if (isReleased) return
            if (Looper.myLooper() == player.applicationLooper) {
                block()
            } else {
                playerHandler.post { block() }
            }
        }

        private fun startPlaybackService() {
            val serviceIntent =
                Intent().setClassName(
                    appContext.packageName,
                    PLAYBACK_SERVICE_CLASS_NAME,
                )
            ContextCompat.startForegroundService(
                appContext,
                serviceIntent,
            )
        }

        private fun stopPlaybackService() {
            val serviceIntent =
                Intent().setClassName(
                    appContext.packageName,
                    PLAYBACK_SERVICE_CLASS_NAME,
                )
            appContext.stopService(serviceIntent)
        }

        private fun ensurePlaybackServiceStartedIfNeeded() {
            val hasQueuedPlayback = player.mediaItemCount > 0
            val isWorkingState =
                player.isPlaying ||
                    player.playWhenReady ||
                    (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING)
            if (hasQueuedPlayback && isWorkingState) {
                startPlaybackService()
            }
        }

        private fun isPlaybackServiceRunning(): Boolean =
            runCatching {
                val serviceClass = Class.forName(PLAYBACK_SERVICE_CLASS_NAME)
                val runningField = serviceClass.getDeclaredField("isRunning")
                runningField.isAccessible = true
                runningField.getBoolean(null)
            }.getOrDefault(false)

        private fun connectMediaControllerIfNeeded() {
            if (mediaController != null) return
            val sessionToken =
                SessionToken(
                    appContext,
                    ComponentName(appContext.packageName, PLAYBACK_SERVICE_CLASS_NAME),
                )
            val controllerFuture =
                MediaController.Builder(appContext, sessionToken).buildAsync()
            controllerFuture.addListener(
                {
                    runCatching {
                        mediaController = controllerFuture.get()
                    }
                },
                ContextCompat.getMainExecutor(appContext),
            )
        }

        private fun syncPositionTicker() {
            if (isReleased) return
            if (player.isPlaying) {
                if (!isPositionTickerRunning) {
                    isPositionTickerRunning = true
                    playerHandler.post(positionTicker)
                }
            } else {
                playerHandler.removeCallbacks(positionTicker)
                isPositionTickerRunning = false
            }
        }

        private fun currentChapterForPosition(positionMs: Long): Chapter? {
            if (loadedChapters.isEmpty()) return null
            return when (playbackMode) {
                PlaybackMode.SingleSource -> {
                    resolveSingleSourceChapter(loadedChapters, positionMs)
                }

                PlaybackMode.Playlist -> {
                    val currentMediaId = player.currentMediaItem?.mediaId
                    loadedChapters.lastOrNull { chapter ->
                        chapter.sourceUri == currentMediaId && player.currentPosition >= chapter.startPositionMs
                    } ?: loadedChapters.firstOrNull { it.id == currentMediaId }
                }
            }
        }

        private fun syncCurrentMediaMetadata(currentChapter: Chapter?) {
            if (playbackMode != PlaybackMode.SingleSource) return
            if (currentChapter?.id == lastSyncedChapterId) return

            val currentMediaItem = player.currentMediaItem ?: return
            val currentMediaItemIndex = player.currentMediaItemIndex.coerceAtLeast(0)
            val updatedMetadata =
                buildMediaMetadata(
                    audiobookTitle = loadedAudiobookTitle,
                    audiobookAuthor = loadedAudiobookAuthor,
                    coverArtUri = loadedCoverArtUri,
                    chapterTitle = currentChapter?.title,
                )
            val currentMetadata = currentMediaItem.mediaMetadata
            if (
                currentMetadata.title == updatedMetadata.title &&
                currentMetadata.artist == updatedMetadata.artist &&
                currentMetadata.albumTitle == updatedMetadata.albumTitle &&
                currentMetadata.artworkUri == updatedMetadata.artworkUri
            ) {
                lastSyncedChapterId = currentChapter?.id
                return
            }
            player.replaceMediaItem(
                currentMediaItemIndex,
                currentMediaItem.buildUpon().setMediaMetadata(updatedMetadata).build(),
            )
            lastSyncedChapterId = currentChapter?.id
        }
    }

private enum class PlaybackMode {
    Playlist,
    SingleSource,
}

internal fun resolveSingleSourceChapter(
    chapters: List<Chapter>,
    positionMs: Long,
): Chapter? {
    if (chapters.isEmpty()) return null
    if (chapters.none { it.startPositionMs > 0L }) return chapters.first()

    return chapters.lastOrNull { chapter -> positionMs >= chapter.startPositionMs }
        ?: chapters.first()
}

internal fun shouldSeekToPreviousChapter(
    positionWithinChapterMs: Long,
    thresholdMs: Long,
): Boolean = positionWithinChapterMs <= thresholdMs.coerceAtLeast(0L)

internal fun computeSingleSourceSeekPosition(
    currentPositionMs: Long,
    deltaMs: Long,
    durationMs: Long,
): Long {
    val targetPositionMs = (currentPositionMs + deltaMs).coerceAtLeast(0L)
    return if (durationMs > 0L) {
        targetPositionMs.coerceAtMost(durationMs)
    } else {
        targetPositionMs
    }
}

private fun buildMediaMetadata(
    audiobookTitle: String,
    audiobookAuthor: String?,
    coverArtUri: String?,
    chapterTitle: String?,
): MediaMetadata =
    MediaMetadata
        .Builder()
        .setTitle(chapterTitle ?: audiobookTitle)
        .setArtist(audiobookAuthor)
        .setAlbumTitle(audiobookTitle)
        .setArtworkUri(coverArtUri?.toUri())
        .build()

private const val PREVIOUS_CHAPTER_THRESHOLD_MS = 5_000L
private const val PLAYBACK_SERVICE_CLASS_NAME = "com.spatiumapps.exo.audiobooks.PlaybackService"
