package com.spatiumapps.exo.audiobooks

import android.os.Bundle
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.spatiumapps.exo.audiobooks.core.model.Audiobook
import com.spatiumapps.exo.audiobooks.presentation.MainUiState
import com.spatiumapps.exo.audiobooks.presentation.MainViewModel
import com.spatiumapps.exo.audiobooks.ui.theme.SkeletonAndroidProjectTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SkeletonAndroidProjectTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    val navBackStackEntry by navController.currentBackStackEntryAsState()
                    val currentDestination = navBackStackEntry?.destination

                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                    NavigationSuiteScaffold(
                        modifier = Modifier.fillMaxSize(),
                        navigationSuiteItems = {
                            AppDestinations.entries.forEach { destination ->
                                item(
                                    icon = {
                                        Icon(
                                            painter = painterResource(destination.icon),
                                            contentDescription = stringResource(destination.contentDescription)
                                        )
                                    },
                                    label = { Text(stringResource(destination.label)) },
                                    selected = currentDestination?.hierarchy?.any { it.route == destination.route } == true,
                                    onClick = {
                                        navController.navigate(destination.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                )
                            }
                        }
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = AppDestinations.ONE.route,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable(AppDestinations.ONE.route) {
                                LibraryImportScreen(
                                    uiState = uiState,
                                    onFolderSelected = { uri ->
                                        persistReadPermission(uri)
                                        viewModel.scanLibrary(uri.toString())
                                    },
                                    onScanSavedRoots = viewModel::scanSavedRoots,
                                    onRemoveSavedRoot = viewModel::removeSavedRoot
                                )
                            }
                            composable(AppDestinations.TWO.route) {
                                AppTabScreen(
                                    titleRes = AppDestinations.TWO.label,
                                    contentText = stringResource(AppDestinations.TWO.label)
                                )
                            }
                            composable(AppDestinations.THREE.route) {
                                AppTabScreen(
                                    titleRes = AppDestinations.THREE.label,
                                    contentText = stringResource(AppDestinations.THREE.label)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppTabScreen(
    @StringRes titleRes: Int,
    contentText: String,
    modifier: Modifier = Modifier
) {
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(titleRes)) })
        },
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .padding(16.dp)
                .fillMaxSize()
        ) {
            Text(
                text = stringResource(R.string.screen, contentText),
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

@Composable
private fun LibraryImportScreen(
    uiState: MainUiState,
    onFolderSelected: (Uri) -> Unit,
    onScanSavedRoots: () -> Unit,
    onRemoveSavedRoot: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let(onFolderSelected)
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.library)) }) },
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .padding(innerPadding)
                .padding(16.dp)
                .fillMaxSize()
        ) {
            Text(
                text = stringResource(R.string.import_description),
                style = MaterialTheme.typography.bodyMedium
            )
            Button(
                onClick = { folderPicker.launch(null) }
            ) {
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
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (uiState.isScanning) {
                CircularProgressIndicator()
            }
            SavedRootList(
                roots = uiState.savedRootUris,
                onRemoveSavedRoot = onRemoveSavedRoot
            )
            ScannedBookList(books = uiState.scannedBooks)
        }
    }
}

@Composable
private fun SavedRootList(
    roots: List<String>,
    onRemoveSavedRoot: (String) -> Unit
) {
    if (roots.isEmpty()) return

    Text(
        text = stringResource(R.string.saved_folders),
        style = MaterialTheme.typography.titleMedium
    )
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp)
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

@Composable
private fun ScannedBookList(books: List<Audiobook>) {
    if (books.isEmpty()) return

    Text(
        text = stringResource(R.string.detected_books),
        style = MaterialTheme.typography.titleMedium
    )
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(books.take(20), key = { it.id }) { book ->
            val author = book.author ?: stringResource(R.string.unknown_author)
            Text("${book.title} • $author • ${book.chapters.size} chapters")
        }
    }
}

private fun MainActivity.persistReadPermission(uri: Uri) {
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    runCatching {
        contentResolver.takePersistableUriPermission(uri, flags)
    }
}

@Preview(showBackground = true)
@Composable
fun TabOnePreview() {
    SkeletonAndroidProjectTheme {
        AppTabScreen(
            titleRes = R.string.one,
            contentText = "Preview Data"
        )
    }
}

enum class AppDestinations(
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
    @param:StringRes val contentDescription: Int,
    val route: String
) {
    ONE(R.string.one, R.drawable.water_loss_24, R.string.one, "one"),
    TWO(R.string.two, R.drawable.water_medium_24, R.string.two, "two"),
    THREE(R.string.three, R.drawable.water_full_24, R.string.three, "three")
}
