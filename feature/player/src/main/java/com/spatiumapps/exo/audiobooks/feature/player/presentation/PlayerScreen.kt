package com.spatiumapps.exo.audiobooks.feature.player.presentation

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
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
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val screenState =
        when {
            uiState.isLoading -> PlayerScreenState.Loading
            uiState.error != null -> PlayerScreenState.Empty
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

                        Button(onClick = onPreviousChapter) {
                            Text("Restart Chapter")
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
