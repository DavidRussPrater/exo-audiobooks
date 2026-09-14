package com.spatiumapps.exo.audiobooks.feature.library.presentation

import android.content.res.Resources
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.spatiumapps.exo.audiobooks.core.library.data.model.LibraryItem
import com.spatiumapps.exo.audiobooks.core.model.LibrarySortMode
import com.spatiumapps.exo.audiobooks.feature.library.R
import com.spatiumapps.exo.audiobooks.feature.library.presentation.model.AudiobookStatus
import com.spatiumapps.exo.audiobooks.feature.library.presentation.model.AudiobookUiModel
import com.spatiumapps.exo.audiobooks.ui.theme.ExoAudiobooksTheme

@Composable
fun LibraryRoute(
    onPersistReadPermission: (Uri) -> Unit,
    onOpenBook: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val folderPicker =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
        ) { uri ->
            uri?.let {
                onPersistReadPermission(it)
                viewModel.scanLibrary(it.toString())
            }
        }

    LibraryScreen(
        uiState = uiState,
        modifier = modifier,
        onOpenBook = onOpenBook,
        onSortModeChange = viewModel::updateSortMode,
        onFilterStatusChange = viewModel::updateFilterStatus,
        onSearchQueryChange = viewModel::updateSearchQuery,
        onToggleSearchActive = viewModel::toggleSearchActive,
        onRefreshClick = viewModel::scanSavedRoots,
        onSelectFolderClick = { folderPicker.launch(null) },
    )
}

@Composable
fun LibraryScreen(
    modifier: Modifier = Modifier,
    uiState: LibraryUiState = LibraryUiState(),
    onOpenBook: (String) -> Unit = {},
    onSortModeChange: (LibrarySortMode) -> Unit = {},
    onFilterStatusChange: (AudiobookStatus?) -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    onToggleSearchActive: (Boolean) -> Unit = {},
    onRefreshClick: () -> Unit = {},
    onSelectFolderClick: () -> Unit = {},
) {
    val selectedSortMode = uiState.sortMode
    val resources = LocalContext.current.resources

    val rawBooks = processLibraryItems(uiState.libraryItems, selectedSortMode, resources)

    val books = filterBooks(rawBooks, uiState.filterStatus, uiState.searchQuery)

    val (startLetter, endLetter) = getLetterRange(books)
    val audiobookCount = pluralStringResource(R.plurals.audiobook_count, books.size, books.size)
    val sortSummary =
        if (uiState.searchQuery.isNotBlank()) {
            stringResource(
                R.string.search_summary_format,
                uiState.searchQuery.trim(),
                audiobookCount,
            )
        } else if (uiState.filterStatus != null) {
            val statusLabel = statusLabel(uiState.filterStatus)
            stringResource(R.string.library_status_summary, statusLabel, audiobookCount)
        } else if (books.isNotEmpty()) {
            if (selectedSortMode == LibrarySortMode.BY_AUTHOR) {
                stringResource(R.string.library_author_summary, audiobookCount)
            } else {
                stringResource(R.string.library_range_summary, startLetter, endLetter, audiobookCount)
            }
        } else {
            stringResource(R.string.sort_range_summary)
        }

    Scaffold(
        modifier =
            modifier
                .fillMaxSize()
                .statusBarsPadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            LibraryTopAppBar(
                isSearchActive = uiState.isSearchActive,
                searchQuery = uiState.searchQuery,
                onSearchQueryChange = onSearchQueryChange,
                onToggleSearchActive = onToggleSearchActive,
                onRefreshClick = onRefreshClick,
            )
        },
    ) { innerPadding ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
            ) {
                AudiobooksTitleRow(
                    selectedSortMode = selectedSortMode,
                    onSortModeChange = onSortModeChange,
                )

                Spacer(modifier = Modifier.height(12.dp))

                SortSummaryRow(
                    summaryText = sortSummary,
                    activeFilterStatus = uiState.filterStatus,
                    onFilterStatusChange = onFilterStatusChange,
                )

                Spacer(modifier = Modifier.height(16.dp))

                if (uiState.isScanning) {
                    LinearProgressIndicator(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                uiState.error?.let { error ->
                    LibraryStatusMessage(
                        message = error,
                        isError = true,
                    )
                } ?: uiState.scanSummary?.let { summary ->
                    LibraryStatusMessage(
                        message = summary,
                        isError = false,
                    )
                }

                if (books.isEmpty() && uiState.searchQuery.isNotBlank()) {
                    EmptySearchResultState(
                        searchQuery = uiState.searchQuery,
                        onClearSearchClick = { onSearchQueryChange("") },
                        modifier = Modifier.weight(1f),
                    )
                } else if (books.isEmpty()) {
                    EmptyLibraryState(
                        onSelectFolderClick = onSelectFolderClick,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    AudiobooksList(
                        books = books,
                        isFullAuthorHeader = (selectedSortMode == LibrarySortMode.BY_AUTHOR),
                        onOpenBook = onOpenBook,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (books.isNotEmpty()) {
                val activeBook = books.firstOrNull { it.isPlaying } ?: books.first()
                FloatingMiniPlayer(
                    title = activeBook.title,
                    author = activeBook.author,
                    coverUri = activeBook.coverUri,
                    chapter = stringResource(R.string.chapter_number, 1),
                    onPlayPauseClick = {},
                    onReplayClick = {},
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun LibraryStatusMessage(
    message: String,
    isError: Boolean,
    modifier: Modifier = Modifier,
) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color =
            if (isError) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        modifier =
            modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
    )
}

@Composable
private fun statusLabel(status: AudiobookStatus): String =
    when (status) {
        AudiobookStatus.NEW -> stringResource(R.string.status_new)
        AudiobookStatus.STARTED -> stringResource(R.string.status_started)
        AudiobookStatus.FINISHED -> stringResource(R.string.status_finished)
    }

@Composable
private fun EmptySearchResultState(
    searchQuery: String,
    onClearSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = 48.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(64.dp),
        )
        Text(
            text = stringResource(R.string.no_search_results, searchQuery.trim()),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.clickable(onClick = onClearSearchClick),
        ) {
            Text(
                text = stringResource(R.string.clear_search),
                style =
                    MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun EmptyLibraryState(
    onSelectFolderClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = 48.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_book_open),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(64.dp),
        )
        Text(
            text = stringResource(R.string.import_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable(onClick = onSelectFolderClick),
        ) {
            Text(
                text = stringResource(R.string.select_folder),
                style =
                    MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun LibraryTopAppBar(
    isSearchActive: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onToggleSearchActive: (Boolean) -> Unit,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            if (isSearchActive) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle =
                            MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onBackground,
                            ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.weight(1f),
                        decorationBox = { innerTextField ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.search_placeholder),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                innerTextField()
                            }
                        },
                    )
                }

                IconButton(
                    onClick = {
                        if (searchQuery.isNotEmpty()) {
                            onSearchQueryChange("")
                        } else {
                            onToggleSearchActive(false)
                        }
                    },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.clear_search),
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else {
                IconButton(onClick = { onToggleSearchActive(true) }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = stringResource(R.string.search_description),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.exo_audiobooks),
                        style =
                            MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp,
                            ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.library),
                        style =
                            MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable(onClick = onRefreshClick),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.outline_refresh_24),
                        contentDescription = stringResource(R.string.scan_saved_folders),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AudiobooksTitleRow(
    selectedSortMode: LibrarySortMode,
    onSortModeChange: (LibrarySortMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SortOptionChip(
                label = stringResource(R.string.title_sort),
                iconRes = R.drawable.ic_sort_az,
                isSelected = selectedSortMode == LibrarySortMode.TITLE,
                onClick = { onSortModeChange(LibrarySortMode.TITLE) },
            )

            SortOptionChip(
                label = stringResource(R.string.author_sort),
                iconRes = R.drawable.ic_author_sort_az,
                isSelected = selectedSortMode == LibrarySortMode.AUTHOR_LETTER,
                onClick = { onSortModeChange(LibrarySortMode.AUTHOR_LETTER) },
            )

            SortOptionChip(
                label = stringResource(R.string.by_author_sort),
                iconRes = R.drawable.ic_author_grouped,
                isSelected = selectedSortMode == LibrarySortMode.BY_AUTHOR,
                onClick = { onSortModeChange(LibrarySortMode.BY_AUTHOR) },
            )
        }
    }
}

@Composable
private fun SortOptionChip(
    label: String,
    iconRes: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color =
            if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint =
                    if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style =
                    MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                color =
                    if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
    }
}

@Composable
private fun SortSummaryRow(
    summaryText: String,
    activeFilterStatus: AudiobookStatus?,
    onFilterStatusChange: (AudiobookStatus?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isFilterMenuExpanded by remember { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier.fillMaxWidth(),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface),
                )
                Text(
                    text = stringResource(R.string.sorted_alphabetically),
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        Box {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.clickable { isFilterMenuExpanded = true },
            ) {
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = CircleShape,
                    color =
                        if (activeFilterStatus != null) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_filter_list),
                        contentDescription = stringResource(R.string.filter_description),
                        tint =
                            if (activeFilterStatus != null) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onBackground
                            },
                        modifier =
                            Modifier
                                .padding(4.dp)
                                .size(20.dp),
                    )
                }
            }

            DropdownMenu(
                expanded = isFilterMenuExpanded,
                onDismissRequest = { isFilterMenuExpanded = false },
                modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                (listOf(null) + AudiobookStatus.entries).forEach { status ->
                    val isSelected = activeFilterStatus == status
                    val label =
                        when (status) {
                            null -> stringResource(R.string.all_statuses)
                            AudiobookStatus.NEW -> stringResource(R.string.status_new)
                            AudiobookStatus.STARTED -> stringResource(R.string.status_started)
                            AudiobookStatus.FINISHED -> stringResource(R.string.status_finished)
                        }
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = label,
                                style =
                                    MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    ),
                                color =
                                    if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                            )
                        },
                        onClick = {
                            onFilterStatusChange(status)
                            isFilterMenuExpanded = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AudiobooksList(
    books: List<AudiobookUiModel>,
    isFullAuthorHeader: Boolean,
    onOpenBook: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 140.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        var lastGroup = ""
        books.forEach { book ->
            if (book.groupLetter != lastGroup) {
                lastGroup = book.groupLetter
                item(key = "header_${book.groupLetter}") {
                    AlphabetGroupHeader(
                        letter = book.groupLetter,
                        titleCount = book.groupTitleCount,
                        isFullText = isFullAuthorHeader,
                    )
                }
            }
            item(key = book.id) {
                AudiobookCard(
                    book = book,
                    onClick = { onOpenBook(book.id) },
                )
            }
        }
    }
}

@Composable
private fun AlphabetGroupHeader(
    letter: String,
    titleCount: String,
    modifier: Modifier = Modifier,
    isFullText: Boolean = false,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
    ) {
        if (isFullText) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Text(
                    text = letter,
                    style =
                        MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                Text(
                    text = letter,
                    style =
                        MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.surfaceVariant,
            thickness = 1.dp,
        )

        Text(
            text = titleCount,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AudiobookCard(
    book: AudiobookUiModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp),
        ) {
            BookCover(
                title = book.title,
                coverUri = book.coverUri,
                progressPercentage = book.progressPercentage,
                modifier = Modifier.size(76.dp),
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = book.title,
                    style =
                        MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = stringResource(R.string.narrated_by, book.author, book.narrator),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_clock),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = book.duration,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    when (book.status) {
                        AudiobookStatus.FINISHED -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_check),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.status_finished),
                                        style =
                                            MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                            ),
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    )
                                }
                            }
                        }

                        AudiobookStatus.STARTED -> {
                            book.progressText?.let { progressText ->
                                Text(
                                    text = progressText,
                                    style =
                                        MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                    color = MaterialTheme.colorScheme.tertiary,
                                )
                            }
                        }

                        AudiobookStatus.NEW -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Text(
                                    text = stringResource(R.string.status_new),
                                    style =
                                        MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (book.isPlaying) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                        ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_play_arrow),
                    contentDescription = stringResource(R.string.play_description),
                    tint =
                        if (book.isPlaying) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun BookCover(
    title: String,
    modifier: Modifier = Modifier,
    coverUri: String? = null,
    progressPercentage: Float? = null,
) {
    Box(
        modifier = modifier.clip(RoundedCornerShape(12.dp)),
    ) {
        if (!coverUri.isNullOrEmpty()) {
            SubcomposeAsyncImage(
                model = coverUri,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    FallbackCoverPlaceholder(title = title)
                },
                error = {
                    FallbackCoverPlaceholder(title = title)
                },
            )
        } else {
            FallbackCoverPlaceholder(title = title)
        }

        if (progressPercentage != null) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .align(Alignment.BottomStart)
                        .background(Color.Black.copy(alpha = 0.4f)),
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth(progressPercentage)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.tertiary),
                )
            }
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
                MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                ),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .padding(6.dp),
        )
    }
}

@Composable
private fun FloatingMiniPlayer(
    title: String,
    author: String,
    chapter: String,
    modifier: Modifier = Modifier,
    coverUri: String? = null,
    onPlayPauseClick: () -> Unit = {},
    onReplayClick: () -> Unit = {},
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(8.dp),
        ) {
            BookCover(
                title = title,
                coverUri = coverUri,
                progressPercentage = 0.74f,
                modifier = Modifier.size(44.dp),
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = stringResource(R.string.now_resuming),
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                            fontSize = 10.sp,
                        ),
                    color = MaterialTheme.colorScheme.tertiary,
                )
                Text(
                    text = title,
                    style =
                        MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$author • $chapter",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(onClick = onReplayClick) {
                Icon(
                    painter = painterResource(R.drawable.ic_replay_30),
                    contentDescription = stringResource(R.string.replay_30_description),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable(onClick = onPlayPauseClick),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_pause),
                    contentDescription = stringResource(R.string.pause_description),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

private fun filterBooks(
    books: List<AudiobookUiModel>,
    filterStatus: AudiobookStatus?,
    searchQuery: String,
): List<AudiobookUiModel> {
    var result = books

    result =
        filterStatus?.let { status -> result.filter { it.status == status } } ?: result

    if (searchQuery.isNotBlank()) {
        val query = searchQuery.trim().lowercase()
        result =
            result.filter { book ->
                book.title.lowercase().contains(query) || book.author.lowercase().contains(query)
            }
    }

    return result
}

private fun processLibraryItems(
    items: List<LibraryItem>,
    sortMode: LibrarySortMode,
    resources: Resources,
): List<AudiobookUiModel> {
    if (items.isEmpty()) return emptyList()
    val unknownAuthor = resources.getString(R.string.unknown_author)

    val sorted =
        when (sortMode) {
            LibrarySortMode.TITLE -> {
                items.sortedBy { it.title.lowercase() }
            }

            LibrarySortMode.AUTHOR_LETTER -> {
                items.sortedBy { (it.author ?: unknownAuthor).lowercase() }
            }

            LibrarySortMode.BY_AUTHOR -> {
                items.sortedWith(
                    compareBy<LibraryItem> { (it.author ?: unknownAuthor).lowercase() }
                        .thenBy { it.title.lowercase() },
                )
            }
        }

    val grouped =
        sorted.groupBy { item ->
            when (sortMode) {
                LibrarySortMode.TITLE -> {
                    item.title
                        .trimStart()
                        .firstOrNull()
                        ?.uppercaseChar()
                        ?.toString()
                        ?: "#"
                }

                LibrarySortMode.AUTHOR_LETTER -> {
                    (item.author ?: unknownAuthor)
                        .trimStart()
                        .firstOrNull()
                        ?.uppercaseChar()
                        ?.toString()
                        ?: "U"
                }

                LibrarySortMode.BY_AUTHOR -> {
                    item.author ?: unknownAuthor
                }
            }
        }

    return sorted.map { item ->
        val groupHeader =
            when (sortMode) {
                LibrarySortMode.TITLE -> {
                    item.title
                        .trimStart()
                        .firstOrNull()
                        ?.uppercaseChar()
                        ?.toString()
                        ?: "#"
                }

                LibrarySortMode.AUTHOR_LETTER -> {
                    (item.author ?: unknownAuthor)
                        .trimStart()
                        .firstOrNull()
                        ?.uppercaseChar()
                        ?.toString()
                        ?: "U"
                }

                LibrarySortMode.BY_AUTHOR -> {
                    item.author ?: unknownAuthor
                }
            }
        val count = grouped[groupHeader]?.size ?: 1
        val groupTitleCount = resources.getQuantityString(R.plurals.title_count, count, count)

        val status: AudiobookStatus
        val progressText: String
        val progressPercentage: Float?

        if (item.isCompleted) {
            status = AudiobookStatus.FINISHED
            progressText = resources.getString(R.string.status_finished)
            progressPercentage = 1f
        } else if (item.hasProgress) {
            status = AudiobookStatus.STARTED
            val pct = calculateProgressPercentage(item.positionMs, item.totalDurationMs)
            val pctInt = pct?.let { (it * 100).toInt() }
            progressText =
                if (pctInt != null && pctInt > 0) {
                    resources.getString(R.string.percent_completed, pctInt)
                } else {
                    resources.getString(R.string.status_started)
                }
            progressPercentage = pct
        } else {
            status = AudiobookStatus.NEW
            progressText = resources.getString(R.string.status_new)
            progressPercentage = null
        }

        AudiobookUiModel(
            id = item.id,
            groupLetter = groupHeader,
            groupTitleCount = groupTitleCount,
            title = item.title,
            author = item.author ?: unknownAuthor,
            narrator = item.narrator ?: resources.getString(R.string.unknown_narrator),
            duration =
                if (status == AudiobookStatus.STARTED) {
                    formatPlaybackTimeSummary(
                        positionMs = item.positionMs,
                        durationMs = item.totalDurationMs,
                        resources = resources,
                    )
                } else {
                    formatDuration(item.totalDurationMs, resources)
                },
            coverUri = item.coverUri,
            status = status,
            progressText = progressText,
            progressPercentage = progressPercentage,
            isPlaying = false,
        )
    }
}

internal fun calculateProgressPercentage(
    positionMs: Long,
    durationMs: Long,
): Float? {
    if (durationMs <= 0L) return null
    return (positionMs.coerceAtLeast(0L).toFloat() / durationMs).coerceIn(0f, 1f)
}

private fun formatPlaybackTimeSummary(
    positionMs: Long,
    durationMs: Long,
    resources: Resources,
): String {
    val elapsed = formatCompactTimestamp(positionMs)
    return if (durationMs > 0L) {
        resources.getString(R.string.playback_time_summary, elapsed, formatCompactTimestamp(durationMs))
    } else {
        resources.getString(R.string.playback_time_unknown_total, elapsed)
    }
}

private fun formatCompactTimestamp(positionMs: Long): String {
    val totalMinutes = positionMs.coerceAtLeast(0L) / (1000L * 60L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (hours > 0L) {
        "$hours:${minutes.toString().padStart(2, '0')}"
    } else {
        "${minutes}m"
    }
}

private fun getLetterRange(books: List<AudiobookUiModel>): Pair<String, String> {
    if (books.isEmpty()) return Pair("A", "Z")
    val start = books.first().groupLetter
    val end = books.last().groupLetter
    return Pair(start, end)
}

private fun formatDuration(
    durationMs: Long,
    resources: Resources,
): String {
    if (durationMs <= 0L) return resources.getString(R.string.duration_minutes, 0L)
    val totalMinutes = durationMs / (1000 * 60)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) {
        resources.getString(R.string.duration_hours_minutes, hours, minutes)
    } else {
        resources.getString(R.string.duration_minutes, minutes)
    }
}

@PreviewLightDark
@Composable
private fun LibraryScreenPreview() {
    ExoAudiobooksTheme {
        LibraryScreen(uiState = libraryPreviewUiState)
    }
}
