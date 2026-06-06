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

        private var loadedChapterIds: List<String> = emptyList()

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

                val chapterIds = chapters.map { it.id }
                if (chapterIds != loadedChapterIds) {
                    val mediaItems =
                        chapters.map { chapter ->
                            MediaItem
                                .Builder()
                                .setMediaId(chapter.id)
                                .setUri(chapter.sourceUri.toUri())
                                .build()
                        }
                    player.setMediaItems(mediaItems, true)
                    loadedChapterIds = chapterIds
                }

                val startIndex = chapters.indexOfFirst { it.id == startChapterId }.takeIf { it >= 0 } ?: 0
                player.seekTo(startIndex, startPositionMs.coerceAtLeast(0L))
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
                emitSnapshot()
                syncPositionTicker()
            }
        }

        override fun seekToPreviousChapter() {
            runOnPlayerThread {
                if (player.hasPreviousMediaItem()) {
                    player.seekToPreviousMediaItem()
                } else if (player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS)) {
                    player.seekToPrevious()
                } else {
                    player.seekTo(0L)
                }
                emitSnapshot()
                syncPositionTicker()
            }
        }

        override fun seekToNextChapter() {
            runOnPlayerThread {
                if (player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                } else if (player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT)) {
                    player.seekToNext()
                } else {
                    player.pause()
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
            val durationMs =
                when (val rawDuration = player.duration) {
                    C.TIME_UNSET -> 0L
                    else -> rawDuration.coerceAtLeast(0L)
                }
            _snapshot.value =
                PlayerSnapshot(
                    isPlaying = player.isPlaying,
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    durationMs = durationMs,
                    currentChapterId = player.currentMediaItem?.mediaId,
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
    }
