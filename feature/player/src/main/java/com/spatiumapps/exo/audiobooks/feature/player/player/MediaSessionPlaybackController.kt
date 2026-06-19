package com.spatiumapps.exo.audiobooks.feature.player.player

import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executor
import java.util.concurrent.Future
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaSessionPlaybackController
    @Inject
    constructor(
        @param:ApplicationContext private val appContext: Context,
    ) : PlaybackController {
        private val _state = MutableStateFlow(PlaybackControllerState())
        override val state: StateFlow<PlaybackControllerState> = _state.asStateFlow()

        private val appHandler = Handler(Looper.getMainLooper())
        private val directExecutor = Executor { runnable -> runnable.run() }
        private var controller: MediaController? = null
        private var controllerFuture: Future<out MediaController>? = null
        private var isTickerRunning = false
        private val positionTicker =
            object : Runnable {
                override fun run() {
                    emitState()
                    if (controller?.isPlaying == true) {
                        appHandler.postDelayed(this, POSITION_UPDATE_INTERVAL_MS)
                    } else {
                        isTickerRunning = false
                    }
                }
            }
        private val playerListener =
            object : Player.Listener {
                override fun onEvents(
                    player: Player,
                    events: Player.Events,
                ) {
                    syncTicker()
                    emitState()
                }
            }

        init {
            connectIfNeeded()
        }

        override fun play() {
            withController {
                play()
                emitState()
                syncTicker()
            }
        }

        override fun pause() {
            controller?.pause()
            emitState()
            syncTicker()
        }

        override fun setPlaybackSpeed(speed: Float) {
            withController {
                playbackParameters = PlaybackParameters(speed)
                emitState()
            }
        }

        override fun seekTo(positionMs: Long) {
            withController {
                seekTo(positionMs.coerceAtLeast(0L))
                emitState()
            }
        }

        override fun seekBy(deltaMs: Long) {
            withController {
                seekTo((currentPosition + deltaMs).coerceAtLeast(0L))
                emitState()
            }
        }

        override fun seekToNextMediaItem() {
            withController {
                if (hasNextMediaItem()) {
                    seekToNextMediaItem()
                } else if (isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)) {
                    seekToNext()
                }
                emitState()
            }
        }

        override fun seekToPreviousMediaItem() {
            withController {
                if (hasPreviousMediaItem()) {
                    seekToPreviousMediaItem()
                } else {
                    seekTo(currentMediaItemIndex.coerceAtLeast(0), 0L)
                }
                emitState()
            }
        }

        private fun connectIfNeeded() {
            if (controller != null || controllerFuture != null) return
            val sessionToken =
                SessionToken(
                    appContext,
                    ComponentName(appContext.packageName, PLAYBACK_SERVICE_CLASS_NAME),
                )
            controllerFuture =
                MediaController
                    .Builder(appContext, sessionToken)
                    .setApplicationLooper(Looper.getMainLooper())
                    .buildAsync()
                    .also { future ->
                        future.addListener(
                            {
                                runCatching {
                                    future.get().also { connectedController ->
                                        controller = connectedController
                                        connectedController.addListener(playerListener)
                                        emitState()
                                        syncTicker()
                                    }
                                }.onFailure { throwable ->
                                    _state.value =
                                        _state.value.copy(
                                            isConnected = false,
                                            error = throwable.message ?: "Unable to connect to playback session",
                                        )
                                }
                                controllerFuture = null
                            },
                            directExecutor,
                        )
                    }
        }

        private fun emitState() {
            val currentController = controller
            if (currentController == null) {
                _state.value = _state.value.copy(isConnected = false)
                return
            }
            val durationMs =
                currentController.duration
                    .takeIf { duration -> duration != C.TIME_UNSET && duration >= 0L }
                    ?: 0L
            _state.value =
                PlaybackControllerState(
                    isConnected = currentController.isConnected,
                    isPlaying = currentController.isPlaying,
                    positionMs = currentController.currentPosition.coerceAtLeast(0L),
                    durationMs = durationMs,
                    currentMediaId = currentController.currentMediaItem?.mediaId,
                    playbackSpeed = currentController.playbackParameters.speed,
                    error = currentController.playerError?.message?.takeIf { it.isNotBlank() },
                )
        }

        private fun syncTicker() {
            val currentController = controller
            if (currentController?.isPlaying == true) {
                if (!isTickerRunning) {
                    isTickerRunning = true
                    appHandler.post(positionTicker)
                }
            } else {
                appHandler.removeCallbacks(positionTicker)
                isTickerRunning = false
            }
        }

        private inline fun withController(action: MediaController.() -> Unit) {
            val currentController = controller
            if (currentController?.isConnected == true) {
                currentController.action()
            } else {
                connectIfNeeded()
            }
        }
    }

private const val PLAYBACK_SERVICE_CLASS_NAME = "com.spatiumapps.exo.audiobooks.PlaybackService"
private const val POSITION_UPDATE_INTERVAL_MS = 250L
