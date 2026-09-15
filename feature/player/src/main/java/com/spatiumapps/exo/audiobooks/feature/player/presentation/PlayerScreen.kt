package com.spatiumapps.exo.audiobooks.feature.player.presentation

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.spatiumapps.exo.audiobooks.feature.player.R
import com.spatiumapps.exo.audiobooks.ui.theme.ExoAudiobooksTheme
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    uiState: PlayerUiState,
    onSetBookPlaybackSpeed: (Float) -> Unit,
    onClearBookPlaybackSpeedOverride: () -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier,
    onBackClick: () -> Unit = {},
    onMoreClick: () -> Unit = {},
    onSelectChapter: (String) -> Unit = {},
) {
    var isQuickControlsSheetOpen by remember { mutableStateOf(false) }
    var isChapterSheetOpen by remember { mutableStateOf(false) }

    val screenState =
        when {
            uiState.error != null && uiState.title.isEmpty() -> PlayerScreenState.Empty
            uiState.isLoading -> PlayerScreenState.Loading
            else -> PlayerScreenState.Ready
        }

    Scaffold(
        modifier =
            modifier
                .fillMaxSize()
                .statusBarsPadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            PlayerTopBar(
                title = stringResource(R.string.now_playing),
                onBackClick = onBackClick,
                onMoreClick = onMoreClick,
            )
        },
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
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }

                PlayerScreenState.Empty -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                    ) {
                        Text(
                            text = uiState.error.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                PlayerScreenState.Ready -> {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(modifier = Modifier.height(4.dp))

                        // Scalable Cover Artwork - fills remaining flexible vertical space
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                        ) {
                            PlayerCoverArtwork(
                                title = uiState.title,
                                coverArtUri = uiState.coverArtUri,
                                modifier =
                                    Modifier
                                        .fillMaxHeight()
                                        .aspectRatio(1f, matchHeightConstraintsFirst = true),
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Metadata Header
                        Text(
                            text = uiState.title,
                            style =
                                MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        Text(
                            text = uiState.author,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Genre & Remaining Time Pills Row
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    text =
                                        uiState.chapterTitle.ifEmpty {
                                            if (uiState.chapterCount > 0) {
                                                stringResource(R.string.chapter_count, uiState.chapterCount)
                                            } else {
                                                stringResource(R.string.chapter_unavailable)
                                            }
                                        },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }

                            val remainingMs = (uiState.durationMs - uiState.positionMs).coerceAtLeast(0L)
                            val remainingText =
                                if (uiState.durationMs > 0L) {
                                    stringResource(
                                        R.string.remaining_format,
                                        formatDurationHoursMinutes(remainingMs = remainingMs),
                                    )
                                } else {
                                    stringResource(R.string.duration_unavailable)
                                }

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    text = remainingText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Scrubber Slider
                        PlayerScrubber(
                            positionMs = uiState.positionMs,
                            durationMs = uiState.durationMs,
                            onSeekTo = onSeekTo,
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        // Playback Controls Row
                        MainPlaybackControlsRow(
                            isPlaying = uiState.isPlaying,
                            seekBackwardSeconds = uiState.seekBackIncrementMs / 1_000L,
                            seekForwardSeconds = uiState.seekForwardIncrementMs / 1_000L,
                            onPreviousChapter = onPreviousChapter,
                            onSeekBackward = onSeekBackward,
                            onTogglePlayPause = onTogglePlayPause,
                            onSeekForward = onSeekForward,
                            onNextChapter = onNextChapter,
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        // Bottom Quick Controls Bar
                        QuickControlsBottomBar(
                            playbackSpeed = uiState.playbackSpeed,
                            onQuickControlsClick = { isQuickControlsSheetOpen = true },
                            onChaptersClick = { isChapterSheetOpen = true },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        if (isQuickControlsSheetOpen) {
            QuickControlsBottomSheet(
                playbackSpeed = uiState.playbackSpeed,
                onSetBookPlaybackSpeed = onSetBookPlaybackSpeed,
                onDismiss = { isQuickControlsSheetOpen = false },
            )
        }

        if (isChapterSheetOpen) {
            ChaptersBottomSheet(
                chapters = uiState.chapters,
                currentChapterId = uiState.currentChapterId,
                onSelectChapter = { chapterId ->
                    onSelectChapter(chapterId)
                    isChapterSheetOpen = false
                },
                onDismiss = { isChapterSheetOpen = false },
            )
        }
    }
}

@Composable
private fun PlayerTopBar(
    title: String,
    onBackClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        IconButton(onClick = onBackClick) {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_left),
                contentDescription = stringResource(R.string.back_description),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }

        Text(
            text = title,
            style =
                MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                ),
            color = MaterialTheme.colorScheme.onBackground,
        )

        IconButton(onClick = onMoreClick) {
            Icon(
                painter = painterResource(R.drawable.ic_more_vert),
                contentDescription = stringResource(R.string.more_options_description),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

@Composable
private fun PlayerCoverArtwork(
    title: String,
    coverArtUri: String?,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.clip(RoundedCornerShape(28.dp)),
    ) {
        if (!coverArtUri.isNullOrEmpty()) {
            AsyncImage(
                model = coverArtUri,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            FallbackCoverPlaceholder(title = title)
        }
    }
}

@Composable
private fun FallbackCoverPlaceholder(
    title: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(
                    brush =
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.tertiaryContainer,
                                ),
                        ),
                ),
    ) {
        Text(
            text = title,
            style =
                MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                ),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            textAlign = TextAlign.Center,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
        )
    }
}

@Composable
private fun PlayerScrubber(
    positionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragPositionMs by remember { mutableFloatStateOf(0f) }

    val currentPosition = if (isDragging) dragPositionMs.toLong() else positionMs
    val maxDuration = durationMs.coerceAtLeast(1L)
    val remainingMs = (maxDuration - currentPosition).coerceAtLeast(0L)

    Column(modifier = modifier.fillMaxWidth()) {
        Slider(
            value = currentPosition.toFloat().coerceIn(0f, maxDuration.toFloat()),
            onValueChange = {
                isDragging = true
                dragPositionMs = it
            },
            onValueChangeFinished = {
                isDragging = false
                onSeekTo(dragPositionMs.toLong())
            },
            valueRange = 0f..maxDuration.toFloat(),
            colors =
                SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = formatTimestamp(currentPosition),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "-${formatTimestamp(remainingMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MainPlaybackControlsRow(
    isPlaying: Boolean,
    seekBackwardSeconds: Long,
    seekForwardSeconds: Long,
    onPreviousChapter: () -> Unit,
    onSeekBackward: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekForward: () -> Unit,
    onNextChapter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
        modifier = modifier.fillMaxWidth(),
    ) {
        IconButton(onClick = onPreviousChapter) {
            Icon(
                painter = painterResource(R.drawable.ic_skip_previous),
                contentDescription = stringResource(R.string.previous_chapter_description),
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(24.dp),
            )
        }

        IconButton(onClick = onSeekBackward) {
            Icon(
                painter = painterResource(R.drawable.ic_replay_10),
                contentDescription = stringResource(R.string.seek_backward_description, seekBackwardSeconds),
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(28.dp),
            )
        }

        // Center Play / Pause Button
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier =
                Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onTogglePlayPause),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter =
                        painterResource(
                            if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                        ),
                    contentDescription =
                        stringResource(
                            if (isPlaying) R.string.pause_description else R.string.play_description,
                        ),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(36.dp),
                )
            }
        }

        IconButton(onClick = onSeekForward) {
            Icon(
                painter = painterResource(R.drawable.ic_forward_30),
                contentDescription = stringResource(R.string.seek_forward_description, seekForwardSeconds),
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(28.dp),
            )
        }

        IconButton(onClick = onNextChapter) {
            Icon(
                painter = painterResource(R.drawable.ic_skip_next),
                contentDescription = stringResource(R.string.next_chapter_description),
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun QuickControlsBottomBar(
    playbackSpeed: Float,
    onQuickControlsClick: () -> Unit,
    onChaptersClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.navigationBarsPadding(),
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp, horizontal = 16.dp),
        ) {
            QuickControlButton(
                iconRes = R.drawable.ic_sleep_timer,
                label = stringResource(R.string.sleep),
                isSelected = false,
                onClick = onQuickControlsClick,
            )

            QuickControlButton(
                iconRes = R.drawable.ic_speed,
                label = stringResource(R.string.playback_speed_short, playbackSpeed),
                isSelected = true,
                onClick = onQuickControlsClick,
            )

            QuickControlButton(
                iconRes = R.drawable.ic_chapters,
                label = stringResource(R.string.chapters),
                isSelected = false,
                onClick = onChaptersClick,
            )

            QuickControlButton(
                iconRes = R.drawable.ic_cast,
                label = stringResource(R.string.cast),
                isSelected = false,
                onClick = onQuickControlsClick,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChaptersBottomSheet(
    chapters: List<PlayerChapterUiModel>,
    currentChapterId: String?,
    onSelectChapter: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.chapters),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(vertical = 16.dp),
            )

            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(chapters, key = { it.id }) { chapter ->
                    ListItem(
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.chapter_number_title, chapter.number, chapter.title),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        supportingContent = {
                            Text(text = formatDurationHoursMinutes(chapter.durationMs))
                        },
                        trailingContent = {
                            if (chapter.id == currentChapterId) {
                                Text(
                                    text = stringResource(R.string.current),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                        modifier = Modifier.clickable { onSelectChapter(chapter.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickControlButton(
    iconRes: Int,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color =
            if (isSelected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                Color.Transparent
            },
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint =
                    if (isSelected) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style =
                    MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                    ),
                color =
                    if (isSelected) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickControlsBottomSheet(
    playbackSpeed: Float,
    onSetBookPlaybackSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.quick_controls),
                    style =
                        MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_edit),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.edit),
                            style =
                                MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 3x2 Quick Controls Grid
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    QuickControlCard(
                        iconRes = R.drawable.ic_bookmark,
                        title = stringResource(R.string.bookmarks),
                        modifier = Modifier.weight(1f),
                    )
                    QuickControlCard(
                        iconRes = R.drawable.ic_sleep_timer,
                        title = stringResource(R.string.sleep_timer),
                        modifier = Modifier.weight(1f),
                    )
                    QuickControlCard(
                        iconRes = R.drawable.ic_lock,
                        title = stringResource(R.string.screen_lock),
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    QuickControlCard(
                        iconRes = R.drawable.ic_volume,
                        title = stringResource(R.string.volume),
                        modifier = Modifier.weight(1f),
                    )
                    QuickControlCard(
                        iconRes = R.drawable.ic_cast,
                        title = stringResource(R.string.cast_guide),
                        modifier = Modifier.weight(1f),
                    )
                    QuickControlCard(
                        iconRes = R.drawable.ic_speed,
                        title = stringResource(R.string.playback_speed_label, playbackSpeed),
                        onClick = {
                            val nextSpeed =
                                when (playbackSpeed) {
                                    1.0f -> 1.25f
                                    1.25f -> 1.5f
                                    1.5f -> 2.0f
                                    else -> 1.0f
                                }
                            onSetBookPlaybackSpeed(nextSpeed)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = stringResource(R.string.quick_controls_footer_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun QuickControlCard(
    iconRes: Int,
    title: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier =
            modifier
                .aspectRatio(1f)
                .clickable(onClick = onClick),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = title,
                style =
                    MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                    ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun formatTimestamp(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

@Composable
private fun formatDurationHoursMinutes(remainingMs: Long): String {
    val totalMinutes = remainingMs.coerceAtLeast(0L) / (1000L * 60)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) {
        stringResource(R.string.duration_hours_minutes, hours, minutes)
    } else {
        stringResource(R.string.duration_minutes, minutes)
    }
}

private enum class PlayerScreenState {
    Loading,
    Empty,
    Ready,
}

@PreviewLightDark
@Composable
private fun PlayerScreenPreview() {
    ExoAudiobooksTheme {
        PlayerScreen(
            uiState =
                PlayerUiState(
                    title = "Stellar Cartography",
                    author = "Dr. Elara Vance",
                    chapterTitle = "Science Fiction",
                    chapterCount = 12,
                    positionMs = 5045000L, // 1:24:05
                    durationMs = 31367000L, // 8h 42m
                    isPlaying = false,
                    playbackSpeed = 1.25f,
                ),
            onSetBookPlaybackSpeed = {},
            onClearBookPlaybackSpeedOverride = {},
            onPreviousChapter = {},
            onNextChapter = {},
            onSeekBackward = {},
            onSeekForward = {},
            onSeekTo = {},
            onTogglePlayPause = {},
        )
    }
}
