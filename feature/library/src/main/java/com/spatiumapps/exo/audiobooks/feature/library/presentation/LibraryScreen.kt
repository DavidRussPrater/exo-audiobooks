package com.spatiumapps.exo.audiobooks.feature.library.presentation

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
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
import com.spatiumapps.exo.audiobooks.ui.theme.ExoAudiobooksTheme

data class AudiobookUiModel(
    val id: String,
    val groupLetter: String,
    val groupTitleCount: String,
    val title: String,
    val author: String,
    val narrator: String,
    val duration: String,
    val coverUri: String? = null,
    val progressText: String? = null,
    val progressPercentage: Float? = null,
    val isDownloaded: Boolean = false,
    val isPlaying: Boolean = false,
    val progressColor: Color = Color(0xFFE5C158),
)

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
    onSearchQueryChange: (String) -> Unit = {},
    onToggleSearchActive: (Boolean) -> Unit = {},
    onRefreshClick: () -> Unit = {},
    onSelectFolderClick: () -> Unit = {},
) {
    val selectedSortMode = uiState.sortMode

    val rawBooks =
        if (uiState.libraryItems.isNotEmpty()) {
            processLibraryItems(uiState.libraryItems, selectedSortMode)
        } else {
            processSampleBooks(selectedSortMode)
        }

    val books = filterBooks(rawBooks, uiState.searchQuery)

    val (startLetter, endLetter) = getLetterRange(books)
    val sortSummary =
        if (uiState.searchQuery.isNotBlank()) {
            stringResource(
                R.string.search_summary_format,
                uiState.searchQuery.trim(),
                books.size,
                if (books.size == 1) "Audiobook" else "Audiobooks",
            )
        } else if (books.isNotEmpty()) {
            if (selectedSortMode == LibrarySortMode.BY_AUTHOR) {
                "By Author Name • ${books.size} ${if (books.size == 1) "Audiobook" else "Audiobooks"}"
            } else {
                "$startLetter–$endLetter • ${books.size} ${if (books.size == 1) "Audiobook" else "Audiobooks"}"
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

                SortSummaryRow(summaryText = sortSummary)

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
                    chapter = "Ch. 1",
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
                iconRes = R.drawable.ic_person,
                isSelected = selectedSortMode == LibrarySortMode.AUTHOR_LETTER,
                onClick = { onSortModeChange(LibrarySortMode.AUTHOR_LETTER) },
            )

            SortOptionChip(
                label = stringResource(R.string.by_author_sort),
                iconRes = R.drawable.ic_person,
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
    modifier: Modifier = Modifier,
) {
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

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = summaryText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Icon(
                painter = painterResource(R.drawable.ic_filter_list),
                contentDescription = stringResource(R.string.filter_description),
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(20.dp),
            )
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
                progressColor = book.progressColor,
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
                    text = "${book.author} • Narrated by ${book.narrator}",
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

                    if (book.isDownloaded) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_check),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = stringResource(R.string.downloaded),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    } else {
                        book.progressText?.let { progressText ->
                            Text(
                                text = progressText,
                                style =
                                    MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                color = book.progressColor,
                            )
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
    progressColor: Color = Color(0xFFE5C158),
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
                            .background(progressColor),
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
    modifier: Modifier = Modifier,
    coverUri: String? = null,
    chapter: String = "Ch. 1",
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
                progressColor = Color(0xFFE5C158),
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
                    color = Color(0xFFE5C158),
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
    searchQuery: String,
): List<AudiobookUiModel> {
    if (searchQuery.isBlank()) return books
    val query = searchQuery.trim().lowercase()
    return books.filter { book ->
        book.title.lowercase().contains(query) || book.author.lowercase().contains(query)
    }
}

private fun processLibraryItems(
    items: List<LibraryItem>,
    sortMode: LibrarySortMode,
): List<AudiobookUiModel> {
    if (items.isEmpty()) return emptyList()

    val sorted =
        when (sortMode) {
            LibrarySortMode.TITLE -> items.sortedBy { it.title.lowercase() }
            LibrarySortMode.AUTHOR_LETTER -> items.sortedBy { (it.author ?: "Unknown Author").lowercase() }
            LibrarySortMode.BY_AUTHOR ->
                items.sortedWith(
                    compareBy<LibraryItem> { (it.author ?: "Unknown Author").lowercase() }
                        .thenBy { it.title.lowercase() },
                )
        }

    val grouped =
        sorted.groupBy { item ->
            when (sortMode) {
                LibrarySortMode.TITLE -> item.title.trimStart().firstOrNull()?.uppercaseChar()?.toString() ?: "#"
                LibrarySortMode.AUTHOR_LETTER -> (item.author ?: "Unknown Author").trimStart().firstOrNull()?.uppercaseChar()?.toString() ?: "U"
                LibrarySortMode.BY_AUTHOR -> item.author ?: "Unknown Author"
            }
        }

    return sorted.map { item ->
        val groupHeader =
            when (sortMode) {
                LibrarySortMode.TITLE -> item.title.trimStart().firstOrNull()?.uppercaseChar()?.toString() ?: "#"
                LibrarySortMode.AUTHOR_LETTER -> (item.author ?: "Unknown Author").trimStart().firstOrNull()?.uppercaseChar()?.toString() ?: "U"
                LibrarySortMode.BY_AUTHOR -> item.author ?: "Unknown Author"
            }
        val count = grouped[groupHeader]?.size ?: 1
        val groupTitleCount = if (count == 1) "1 title" else "$count titles"

        AudiobookUiModel(
            id = item.id,
            groupLetter = groupHeader,
            groupTitleCount = groupTitleCount,
            title = item.title,
            author = item.author ?: "Unknown Author",
            narrator = item.narrator ?: "Unknown Narrator",
            duration = formatDuration(item.totalDurationMs),
            coverUri = item.coverUri,
            progressText = null,
            progressPercentage = null,
            isDownloaded = true,
            isPlaying = false,
        )
    }
}

private fun processSampleBooks(sortMode: LibrarySortMode): List<AudiobookUiModel> {
    val sorted =
        when (sortMode) {
            LibrarySortMode.TITLE -> sampleAudiobooks.sortedBy { it.title.lowercase() }
            LibrarySortMode.AUTHOR_LETTER -> sampleAudiobooks.sortedBy { it.author.lowercase() }
            LibrarySortMode.BY_AUTHOR ->
                sampleAudiobooks.sortedWith(
                    compareBy<AudiobookUiModel> { it.author.lowercase() }
                        .thenBy { it.title.lowercase() },
                )
        }

    val grouped =
        sorted.groupBy { item ->
            when (sortMode) {
                LibrarySortMode.TITLE -> item.title.trimStart().firstOrNull()?.uppercaseChar()?.toString() ?: "#"
                LibrarySortMode.AUTHOR_LETTER -> item.author.trimStart().firstOrNull()?.uppercaseChar()?.toString() ?: "U"
                LibrarySortMode.BY_AUTHOR -> item.author
            }
        }

    return sorted.map { item ->
        val groupHeader =
            when (sortMode) {
                LibrarySortMode.TITLE -> item.title.trimStart().firstOrNull()?.uppercaseChar()?.toString() ?: "#"
                LibrarySortMode.AUTHOR_LETTER -> item.author.trimStart().firstOrNull()?.uppercaseChar()?.toString() ?: "U"
                LibrarySortMode.BY_AUTHOR -> item.author
            }
        val count = grouped[groupHeader]?.size ?: 1
        val groupTitleCount = if (count == 1) "1 title" else "$count titles"

        item.copy(
            groupLetter = groupHeader,
            groupTitleCount = groupTitleCount,
        )
    }
}

private fun getLetterRange(books: List<AudiobookUiModel>): Pair<String, String> {
    if (books.isEmpty()) return Pair("A", "Z")
    val start = books.first().groupLetter
    val end = books.last().groupLetter
    return Pair(start, end)
}

private fun formatDuration(durationMs: Long): String {
    if (durationMs <= 0L) return "0m"
    val totalMinutes = durationMs / (1000 * 60)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
}

private val sampleAudiobooks =
    listOf(
        AudiobookUiModel(
            id = "1",
            groupLetter = "P",
            groupTitleCount = "1 title",
            title = "Project Hail Mary",
            author = "Andy Weir",
            narrator = "Ray Porter",
            duration = "16h 10m",
            progressText = "74% completed",
            progressPercentage = 0.74f,
            isPlaying = true,
            progressColor = Color(0xFFE5C158),
        ),
        AudiobookUiModel(
            id = "2",
            groupLetter = "S",
            groupTitleCount = "1 title",
            title = "Shadows of Neon",
            author = "Eliza Reid",
            narrator = "Marcus Th...",
            duration = "11h 15m",
            isDownloaded = true,
        ),
        AudiobookUiModel(
            id = "3",
            groupLetter = "T",
            groupTitleCount = "3 titles",
            title = "The Aegis Pathfinder",
            author = "Eliza Reid",
            narrator = "A.J. Thorne",
            duration = "14h 20m",
            progressText = "42% completed",
            progressPercentage = 0.42f,
            progressColor = Color(0xFFE5C158),
        ),
        AudiobookUiModel(
            id = "4",
            groupLetter = "T",
            groupTitleCount = "3 titles",
            title = "The Martian",
            author = "Andy Weir",
            narrator = "R.C. Bray",
            duration = "10h 59m",
            progressText = "Not started",
            progressColor = Color(0xFFA6A0B2),
        ),
        AudiobookUiModel(
            id = "5",
            groupLetter = "T",
            groupTitleCount = "3 titles",
            title = "The Veiled Gate: Book One",
            author = "Katherine Shore",
            narrator = "Kat...",
            duration = "19h 45m",
            progressText = "88% completed",
            progressPercentage = 0.88f,
            progressColor = Color(0xFFD0BCFF),
        ),
        AudiobookUiModel(
            id = "6",
            groupLetter = "W",
            groupTitleCount = "1 title",
            title = "Whispers of Elyria",
            author = "Katherine Shore",
            narrator = "Kat...",
            duration = "15h 22m",
            progressText = "Queued next",
            progressColor = Color(0xFFA6A0B2),
        ),
        AudiobookUiModel(
            id = "7",
            groupLetter = "A",
            groupTitleCount = "1 title",
            title = "Artemis",
            author = "Andy Weir",
            narrator = "Rosario Dawson",
            duration = "8h 50m",
            isDownloaded = true,
        ),
    )

@PreviewLightDark
@Composable
private fun LibraryScreenPreview() {
    ExoAudiobooksTheme {
        LibraryScreen()
    }
}
