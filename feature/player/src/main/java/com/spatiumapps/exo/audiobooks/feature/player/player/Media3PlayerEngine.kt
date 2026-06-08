package com.spatiumapps.exo.audiobooks.feature.player.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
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
        @ApplicationContext context: Context,
    ) : PlayerEngine {
        private val player =
            ExoPlayer
                .Builder(context)
                .build()
        private val _snapshot = MutableStateFlow(PlayerSnapshot())
        override val snapshot: StateFlow<PlayerSnapshot> = _snapshot.asStateFlow()
        private val playerHandler = Handler(player.applicationLooper)
        private val positionUpdateIntervalMs = 250L
        private var isPositionTickerRunning = false
        private val positionTicker =
            object : Runnable {
                override fun run() {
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
                    if (
                        events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED) ||
                        events.contains(Player.EVENT_IS_PLAYING_CHANGED)
                    ) {
                        syncPositionTicker()
                    }
                    emitSnapshot()
                }
            }

        private var loadedChapters: List<Chapter> = emptyList()
        private var loadedChapterIds: List<String> = emptyList()
        private var playbackMode: PlaybackMode = PlaybackMode.Playlist

        init {
            player.addListener(playerListener)
        }

        override fun load(
            chapters: List<Chapter>,
            startChapterId: String?,
            startPositionMs: Long,
        ) {
            runOnPlayerThread {
                if (chapters.isEmpty()) return@runOnPlayerThread

                loadedChapters = chapters.sortedBy { it.startPositionMs }
                playbackMode =
                    if (loadedChapters.map { it.sourceUri }.distinct().size == 1) {
                        PlaybackMode.SingleSource
                    } else {
                        PlaybackMode.Playlist
                    }

                when (playbackMode) {
                    PlaybackMode.SingleSource -> {
                        val sourceUri = loadedChapters.first().sourceUri.toUri()
                        val currentSource = player.currentMediaItem?.localConfiguration?.uri?.toString()
                        if (currentSource != loadedChapters.first().sourceUri) {
                            player.setMediaItem(
                                MediaItem
                                    .Builder()
                                    .setMediaId(loadedChapters.first().sourceUri)
                                    .setUri(sourceUri)
                                    .build(),
                                true,
                            )
                            loadedChapterIds = loadedChapters.map { it.id }
                        }
                        val startChapter = loadedChapters.firstOrNull { it.id == startChapterId } ?: loadedChapters.first()
                        val absoluteStart = startChapter.startPositionMs + startPositionMs.coerceAtLeast(0L)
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
                                        .build()
                                }
                            player.setMediaItems(mediaItems, true)
                            loadedChapterIds = chapterIds
                        }
                        val startIndex = loadedChapters.indexOfFirst { it.id == startChapterId }.takeIf { it >= 0 } ?: 0
                        player.seekTo(startIndex, startPositionMs.coerceAtLeast(0L))
                    }
                }
                player.prepare()
                emitSnapshot()
                syncPositionTicker()
            }
        }

        override fun play() {
            runOnPlayerThread {
                player.playWhenReady = true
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

        override fun seekBy(deltaMs: Long) {
            runOnPlayerThread {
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
                        if (durationMs > 0L && targetPositionMs >= durationMs) {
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
                emitSnapshot()
                syncPositionTicker()
            }
        }

        override fun seekToPreviousChapter() {
            runOnPlayerThread {
                when (playbackMode) {
                    PlaybackMode.SingleSource -> {
                        val currentChapter = currentChapterForPosition(player.currentPosition)
                        val currentIndex = loadedChapters.indexOfFirst { it.id == currentChapter?.id }
                        val previous = loadedChapters.getOrNull(currentIndex - 1)
                        if (previous != null) {
                            player.seekTo(0, previous.startPositionMs)
                        } else {
                            player.seekTo(0L)
                        }
                    }

                    PlaybackMode.Playlist -> {
                        if (player.hasPreviousMediaItem()) {
                            player.seekToPreviousMediaItem()
                        } else if (player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS)) {
                            player.seekToPrevious()
                        } else {
                            player.seekTo(0L)
                        }
                    }
                }
                emitSnapshot()
                syncPositionTicker()
            }
        }

        override fun seekToNextChapter() {
            runOnPlayerThread {
                when (playbackMode) {
                    PlaybackMode.SingleSource -> {
                        val currentChapter = currentChapterForPosition(player.currentPosition)
                        val currentIndex = loadedChapters.indexOfFirst { it.id == currentChapter?.id }
                        val next = loadedChapters.getOrNull(currentIndex + 1)
                        if (next != null) {
                            player.seekTo(0, next.startPositionMs)
                        } else {
                            player.pause()
                        }
                    }

                    PlaybackMode.Playlist -> {
                        if (player.hasNextMediaItem()) {
                            player.seekToNextMediaItem()
                        } else if (player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT)) {
                            player.seekToNext()
                        } else {
                            player.pause()
                        }
                    }
                }
                emitSnapshot()
                syncPositionTicker()
            }
        }

        override fun release() {
            runOnPlayerThread {
                playerHandler.removeCallbacks(positionTicker)
                isPositionTickerRunning = false
                player.removeListener(playerListener)
                player.release()
            }
        }

        private fun emitSnapshot() {
            val currentChapter = currentChapterForPosition(player.currentPosition)
            val durationMs =
                currentChapter?.durationMs
                    ?: when (val rawDuration = player.duration) {
                        C.TIME_UNSET -> 0L
                        else -> rawDuration.coerceAtLeast(0L)
                    }
            val chapterStartMs = currentChapter?.startPositionMs ?: 0L
            _snapshot.value =
                PlayerSnapshot(
                    isPlaying = player.isPlaying,
                    positionMs = (player.currentPosition - chapterStartMs).coerceAtLeast(0L),
                    durationMs = durationMs,
                    currentChapterId = currentChapter?.id ?: player.currentMediaItem?.mediaId,
                )
        }

        private inline fun runOnPlayerThread(crossinline block: () -> Unit) {
            if (Looper.myLooper() == player.applicationLooper) {
                block()
            } else {
                playerHandler.post { block() }
            }
        }

        private fun syncPositionTicker() {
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
                PlaybackMode.SingleSource ->
                    loadedChapters.lastOrNull { chapter ->
                        positionMs >= chapter.startPositionMs
                    } ?: loadedChapters.firstOrNull()

                PlaybackMode.Playlist ->
                    loadedChapters.firstOrNull { it.id == player.currentMediaItem?.mediaId }
            }
        }
    }

private enum class PlaybackMode {
    Playlist,
    SingleSource,
}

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
