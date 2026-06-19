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
import androidx.compose.ui.unit.dp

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
            TopAppBar(title = { Text("Player") })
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
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier =
                            Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp)
                                .fillMaxSize(),
                    ) {
                        Text("Title: ${uiState.title}")
                        Text("Author: ${uiState.author}")
                        Text("Chapter: ${uiState.chapterTitle}")
                        Text("Chapters: ${uiState.chapterCount}")
                        Text("Position: ${uiState.positionMs} ms")
                        Text("Duration: ${uiState.durationMs} ms")
                        Text("State: ${if (uiState.isPlaying) "Playing" else "Paused"}")
                        Text("Speed: ${uiState.playbackSpeed}x")
                        Text(
                            if (uiState.isPlaybackSpeedOverriddenForBook) {
                                "Using book speed override"
                            } else {
                                "Using global speed ${uiState.globalPlaybackSpeed}x"
                            },
                        )
                        Text("Back skip: ${uiState.seekBackIncrementMs / 1000}s")
                        Text("Forward skip: ${uiState.seekForwardIncrementMs / 1000}s")

                        Button(onClick = onPreviousChapter) {
                            Text("Prev Chapter")
                        }
                        Button(onClick = onNextChapter) {
                            Text("Next Chapter")
                        }
                        Button(onClick = onSeekBackward) {
                            Text("-30s")
                        }
                        Button(onClick = onSeekForward) {
                            Text("+30s")
                        }
                        Button(onClick = onTogglePlayPause) {
                            Text(if (uiState.isPlaying) "Pause" else "Play")
                        }
                        Button(onClick = { onSetBookPlaybackSpeed(1f) }) {
                            Text("Book speed 1.0x")
                        }
                        Button(onClick = { onSetBookPlaybackSpeed(1.25f) }) {
                            Text("Book speed 1.25x")
                        }
                        Button(onClick = { onSetBookPlaybackSpeed(1.5f) }) {
                            Text("Book speed 1.5x")
                        }
                        if (uiState.isPlaybackSpeedOverriddenForBook) {
                            Button(onClick = onClearBookPlaybackSpeedOverride) {
                                Text("Use Global Speed")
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
