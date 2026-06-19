package com.spatiumapps.exo.audiobooks.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spatiumapps.exo.audiobooks.R
import com.spatiumapps.exo.audiobooks.ui.theme.ExoAudiobooksTheme

@Composable
fun SettingsRoute(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsScreen(
        uiState = uiState,
        onRememberLastPlayedBookChange = viewModel::updateRememberLastPlayedBook,
        onPlaybackSpeedChange = viewModel::updatePlaybackSpeed,
        onSeekBackIncrementChange = viewModel::updateSeekBackIncrementMs,
        onSeekForwardIncrementChange = viewModel::updateSeekForwardIncrementMs,
        onPreviousChapterThresholdChange = viewModel::updatePreviousChapterThresholdMs,
        onClearRememberedBook = viewModel::clearRememberedBook,
        modifier = modifier,
    )
}

@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onRememberLastPlayedBookChange: (Boolean) -> Unit,
    onPlaybackSpeedChange: (Float) -> Unit,
    onSeekBackIncrementChange: (Long) -> Unit,
    onSeekForwardIncrementChange: (Long) -> Unit,
    onPreviousChapterThresholdChange: (Long) -> Unit,
    onClearRememberedBook: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.settings)) })
        },
        modifier = modifier.fillMaxSize(),
    ) { innerPadding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(24.dp),
            modifier =
                Modifier
                    .padding(innerPadding)
                    .padding(16.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
        ) {
            SettingToggleRow(
                title = stringResource(R.string.remember_last_played_title),
                subtitle = stringResource(R.string.remember_last_played_summary),
                checked = uiState.rememberLastPlayedBook,
                onCheckedChange = onRememberLastPlayedBookChange,
            )

            SettingSummaryBlock(
                title = stringResource(R.string.last_played_title),
                summary =
                    uiState.lastPlayedTitle
                        ?: stringResource(R.string.none_saved),
            )

            if (uiState.hasRememberedBook) {
                OutlinedButton(onClick = onClearRememberedBook) {
                    Text(stringResource(R.string.clear_remembered_book))
                }
            }

            SettingOptionGroup(
                title = stringResource(R.string.playback_speed_title),
                options = playbackSpeedOptions,
                selectedValue = uiState.playbackSpeed,
                optionLabel = { speed -> stringResource(R.string.playback_speed_value, speed) },
                onOptionSelect = onPlaybackSpeedChange,
            )

            SettingOptionGroup(
                title = stringResource(R.string.seek_back_title),
                options = seekBackOptionsMs,
                selectedValue = uiState.seekBackIncrementMs,
                optionLabel = { value -> stringResource(R.string.seconds_value, value / 1000) },
                onOptionSelect = onSeekBackIncrementChange,
            )

            SettingOptionGroup(
                title = stringResource(R.string.seek_forward_title),
                options = seekForwardOptionsMs,
                selectedValue = uiState.seekForwardIncrementMs,
                optionLabel = { value -> stringResource(R.string.seconds_value, value / 1000) },
                onOptionSelect = onSeekForwardIncrementChange,
            )

            SettingOptionGroup(
                title = stringResource(R.string.previous_chapter_threshold_title),
                options = previousChapterThresholdOptionsMs,
                selectedValue = uiState.previousChapterThresholdMs,
                optionLabel = { value -> stringResource(R.string.seconds_value, value / 1000) },
                onOptionSelect = onPreviousChapterThresholdChange,
            )
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.weight(1f),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun SettingSummaryBlock(
    title: String,
    summary: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Text(text = summary, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun <T> SettingOptionGroup(
    title: String,
    options: List<T>,
    selectedValue: T,
    optionLabel: @Composable (T) -> String,
    onOptionSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        options.forEach { option ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = option == selectedValue,
                            onClick = { onOptionSelect(option) },
                        ).padding(vertical = 4.dp),
            ) {
                RadioButton(
                    selected = option == selectedValue,
                    onClick = { onOptionSelect(option) },
                )
                Text(
                    text = optionLabel(option),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

private val playbackSpeedOptions = listOf(1f, 1.1f, 1.25f, 1.5f, 1.75f, 2f)
private val seekBackOptionsMs = listOf(5_000L, 10_000L, 15_000L, 30_000L)
private val seekForwardOptionsMs = listOf(10_000L, 15_000L, 30_000L, 45_000L, 60_000L)
private val previousChapterThresholdOptionsMs = listOf(0L, 3_000L, 5_000L, 10_000L)

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    ExoAudiobooksTheme {
        SettingsScreen(
            uiState =
                SettingsUiState(
                    rememberLastPlayedBook = true,
                    playbackSpeed = 1.25f,
                    seekBackIncrementMs = 10_000L,
                    seekForwardIncrementMs = 30_000L,
                    previousChapterThresholdMs = 5_000L,
                    lastPlayedTitle = "Project Hail Mary",
                    hasRememberedBook = true,
                ),
            onRememberLastPlayedBookChange = {},
            onPlaybackSpeedChange = {},
            onSeekBackIncrementChange = {},
            onSeekForwardIncrementChange = {},
            onPreviousChapterThresholdChange = {},
            onClearRememberedBook = {},
        )
    }
}
