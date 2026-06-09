package com.spatiumapps.exo.audiobooks.feature.library.presentation

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spatiumapps.exo.audiobooks.core.library.data.model.LibraryItem
import com.spatiumapps.exo.audiobooks.core.model.Audiobook
import com.spatiumapps.exo.audiobooks.feature.library.R

@Composable
fun LibraryRoute(
    onPersistReadPermission: (Uri) -> Unit,
    onOpenBook: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LibraryScreen(
        uiState = uiState,
        onFolderSelect = { uri ->
            onPersistReadPermission(uri)
            viewModel.scanLibrary(uri.toString())
        },
        onScanSavedRoots = viewModel::scanSavedRoots,
        onRemoveSavedRoot = viewModel::removeSavedRoot,
        onOpenBook = onOpenBook,
        modifier = modifier,
    )
}

@Composable
fun LibraryScreen(
    uiState: LibraryUiState,
    onFolderSelect: (Uri) -> Unit,
    onScanSavedRoots: () -> Unit,
    onRemoveSavedRoot: (String) -> Unit,
    onOpenBook: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val folderPicker =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
        ) { uri ->
            uri?.let(onFolderSelect)
        }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.library)) }) },
        modifier = modifier.fillMaxSize(),
    ) { innerPadding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .padding(innerPadding)
                    .padding(16.dp)
                    .fillMaxSize(),
        ) {
            Text(
                text = stringResource(R.string.import_description),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = { folderPicker.launch(null) }) {
                Text(stringResource(R.string.select_folder))
            }
            if (uiState.savedRootUris.isNotEmpty()) {
                Button(onClick = onScanSavedRoots) {
                    Text(stringResource(R.string.scan_saved_folders))
                }
            }
            Text(uiState.scanSummary)
            uiState.error?.let { error ->
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (uiState.isScanning) {
                CircularProgressIndicator()
            }
            SavedRootList(
                roots = uiState.savedRootUris,
                onRemoveSavedRoot = onRemoveSavedRoot,
            )
            LibraryBookList(
                books = uiState.libraryItems,
                onOpenBook = onOpenBook,
            )
            ScannedBookList(books = uiState.scannedBooks)
        }
    }
}

@Composable
private fun SavedRootList(
    roots: List<String>,
    onRemoveSavedRoot: (String) -> Unit,
) {
    if (roots.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.saved_folders),
                style = MaterialTheme.typography.titleMedium,
            )
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(roots, key = { it }) { root ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(root, style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = { onRemoveSavedRoot(root) }) {
                            Text(stringResource(R.string.remove_folder))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannedBookList(books: List<Audiobook>) {
    if (books.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.detected_books),
                style = MaterialTheme.typography.titleMedium,
            )
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(books.take(20), key = { it.id }) { book ->
                    val author = book.author ?: stringResource(R.string.unknown_author)
                    Text("${book.title} • $author • ${book.chapters.size} chapters")
                }
            }
        }
    }
}

@Composable
private fun LibraryBookList(
    books: List<LibraryItem>,
    onOpenBook: (String) -> Unit,
) {
    if (books.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.library),
                style = MaterialTheme.typography.titleMedium,
            )
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(books.take(50), key = { it.id }) { book ->
                    val author = book.author ?: stringResource(R.string.unknown_author)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${book.title} • $author")
                        TextButton(onClick = { onOpenBook(book.id) }) {
                            Text("Open in Player")
                        }
                    }
                }
            }
        }
    }
}
