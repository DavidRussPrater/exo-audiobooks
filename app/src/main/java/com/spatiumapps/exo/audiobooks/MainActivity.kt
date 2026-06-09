package com.spatiumapps.exo.audiobooks

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.spatiumapps.exo.audiobooks.feature.library.presentation.LibraryRoute
import com.spatiumapps.exo.audiobooks.feature.player.presentation.PlayerScreen
import com.spatiumapps.exo.audiobooks.feature.player.presentation.PlayerViewModel
import com.spatiumapps.exo.audiobooks.ui.theme.SkeletonAndroidProjectTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SkeletonAndroidProjectTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val navController = rememberNavController()
                    val navBackStackEntry by navController.currentBackStackEntryAsState()
                    val currentDestination = navBackStackEntry?.destination
                    val activity =
                        requireNotNull(LocalActivity.current) {
                            "PlayerViewModel requires an Activity host."
                        } as ComponentActivity
                    val playerViewModel: PlayerViewModel = hiltViewModel(activity)

                    NavigationSuiteScaffold(
                        modifier = Modifier.fillMaxSize(),
                        navigationSuiteItems = {
                            AppDestinations.entries.forEach { destination ->
                                item(
                                    icon = {
                                        Icon(
                                            painter = painterResource(destination.icon),
                                            contentDescription = stringResource(destination.contentDescription),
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
                                    },
                                )
                            }
                        },
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = AppDestinations.LIBRARY.route,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            composable(AppDestinations.LIBRARY.route) {
                                LibraryRoute(
                                    onPersistReadPermission = ::persistReadPermission,
                                    onOpenBook = { audiobookId ->
                                        playerViewModel.selectAudiobook(audiobookId)
                                        navController.navigate(AppDestinations.PLAYER.route) {
                                            launchSingleTop = true
                                        }
                                    },
                                )
                            }
                            composable(AppDestinations.PLAYER.route) {
                                val playerUiState by playerViewModel.uiState.collectAsStateWithLifecycle()
                                PlayerScreen(
                                    uiState = playerUiState,
                                    onPreviousChapter = playerViewModel::onPreviousChapter,
                                    onNextChapter = playerViewModel::onNextChapter,
                                    onSeekBackward = playerViewModel::onSeekBack,
                                    onSeekForward = playerViewModel::onSeekForward,
                                    onTogglePlayPause = playerViewModel::onTogglePlayPause,
                                )
                            }
                            composable(AppDestinations.SETTINGS.route) {
                                AppTabScreen(
                                    titleRes = AppDestinations.SETTINGS.label,
                                    contentText = stringResource(AppDestinations.SETTINGS.label),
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
    modifier: Modifier = Modifier,
) {
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(titleRes)) })
        },
        modifier = modifier.fillMaxSize(),
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .padding(innerPadding)
                    .padding(16.dp)
                    .fillMaxSize(),
        ) {
            Text(
                text = stringResource(R.string.screen, contentText),
                style = MaterialTheme.typography.bodyLarge,
            )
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
private fun TabOnePreview() {
    SkeletonAndroidProjectTheme {
        AppTabScreen(
            titleRes = R.string.library,
            contentText = "Preview Data",
        )
    }
}

enum class AppDestinations(
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
    @param:StringRes val contentDescription: Int,
    val route: String,
) {
    LIBRARY(R.string.library, R.drawable.ic_ibrary, R.string.library, "library"),
    PLAYER(R.string.player, R.drawable.ic_play_arrow, R.string.player, "player"),
    SETTINGS(R.string.settings, R.drawable.ic_settings, R.string.settings, "settings"),
}
