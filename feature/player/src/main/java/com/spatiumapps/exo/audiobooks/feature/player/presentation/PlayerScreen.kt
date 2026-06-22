package com.spatiumapps.exo.audiobooks.feature.player.presentation

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.spatiumapps.exo.audiobooks.feature.player.R

@Composable
fun PlayerScreen(
    uiState: PlayerUiState,
    onSetBookPlaybackSpeed: (Float) -> Unit,
    onClearBookPlaybackSpeedOverride: () -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val screenState =
        when {
            uiState.error != null -> PlayerScreenState.Empty
            uiState.isLoading -> PlayerScreenState.Loading
            else -> PlayerScreenState.Ready
        }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.player_title)) })
        },
        modifier = modifier.fillMaxSize(),
    ) { innerPadding ->
        AnimatedContent(
            targetState = screenState,
            modifier =
                Modifier
                    .padding(innerPadding)
                    .fillMaxSize(),
            label = "PlayerContentState",
        ) { state ->
            when (state) {
                PlayerScreenState.Loading -> {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .wrapContentSize(),
                    ) {
                        CircularProgressIndicator()
                    }
                }

                PlayerScreenState.Empty -> {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                    ) {
                        Text(
                            text = uiState.error.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                PlayerScreenState.Ready -> {
                    val playbackStateLabel =
                        stringResource(
                            if (uiState.isPlaying) {
                                R.string.player_state_playing
                            } else {
                                R.string.player_state_paused
                            },
                        )

                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier =
                            Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp)
                                .fillMaxSize(),
                    ) {
                        Text(stringResource(R.string.player_label_title, uiState.title))
                        Text(stringResource(R.string.player_label_author, uiState.author))
                        Text(stringResource(R.string.player_label_chapter, uiState.chapterTitle))
                        Text(stringResource(R.string.player_label_chapter_count, uiState.chapterCount))
                        Text(stringResource(R.string.player_label_position_ms, uiState.positionMs))
                        Text(stringResource(R.string.player_label_duration_ms, uiState.durationMs))
                        Text(stringResource(R.string.player_label_state, playbackStateLabel))
                        Text(stringResource(R.string.player_label_speed, uiState.playbackSpeed))
                        Text(
                            if (uiState.isPlaybackSpeedOverriddenForBook) {
                                stringResource(R.string.player_book_speed_override)
                            } else {
                                stringResource(
                                    R.string.player_global_speed,
                                    uiState.globalPlaybackSpeed,
                                )
                            },
                        )
                        Text(
                            stringResource(
                                R.string.player_back_skip_seconds,
                                uiState.seekBackIncrementMs / 1000,
                            ),
                        )
                        Text(
                            stringResource(
                                R.string.player_forward_skip_seconds,
                                uiState.seekForwardIncrementMs / 1000,
                            ),
                        )

                        Button(onClick = onPreviousChapter) {
                            Text(stringResource(R.string.player_previous_chapter))
                        }
                        Button(onClick = onNextChapter) {
                            Text(stringResource(R.string.player_next_chapter))
                        }
                        Button(onClick = onSeekBackward) {
                            Text(stringResource(R.string.player_seek_backward))
                        }
                        Button(onClick = onSeekForward) {
                            Text(stringResource(R.string.player_seek_forward))
                        }
                        Button(onClick = onTogglePlayPause) {
                            Text(
                                stringResource(
                                    if (uiState.isPlaying) {
                                        R.string.player_pause
                                    } else {
                                        R.string.player_play
                                    },
                                ),
                            )
                        }
                        Button(onClick = { onSetBookPlaybackSpeed(1f) }) {
                            Text(stringResource(R.string.player_book_speed_1_0))
                        }
                        Button(onClick = { onSetBookPlaybackSpeed(1.25f) }) {
                            Text(stringResource(R.string.player_book_speed_1_25))
                        }
                        Button(onClick = { onSetBookPlaybackSpeed(1.5f) }) {
                            Text(stringResource(R.string.player_book_speed_1_5))
                        }
                        if (uiState.isPlaybackSpeedOverriddenForBook) {
                            Button(onClick = onClearBookPlaybackSpeedOverride) {
                                Text(stringResource(R.string.player_use_global_speed))
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class PlayerScreenState {
    Loading,
    Empty,
    Ready,
}
