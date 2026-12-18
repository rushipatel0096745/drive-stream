package com.haircutstream.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.haircutstream.app.ui.MainViewModel
import com.haircutstream.app.ui.screens.HomeScreen
import com.haircutstream.app.ui.screens.PlayerScreen
import com.haircutstream.app.ui.screens.SettingsScreen
import com.haircutstream.app.ui.theme.HaircutStreamTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HaircutStreamTheme {
                val navController = rememberNavController()
                val viewModel: MainViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsState()

                NavHost(
                    navController = navController,
                    startDestination = "home"
                ) {
                    composable("home") {
                        HomeScreen(
                            uiState = uiState,
                            onSelectFilter = viewModel::setChannelFilter,
                            onSearchQueryChange = viewModel::setSearchQuery,
                            onRefresh = viewModel::refreshVideos,
                            onOpenSettings = { navController.navigate("settings") },
                            onVideoClick = { video ->
                                navController.navigate("player/${video.id}")
                            }
                        )
                    }

                    composable(
                        route = "player/{videoId}",
                        arguments = listOf(navArgument("videoId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val videoId = backStackEntry.arguments?.getString("videoId").orEmpty()
                        val video = viewModel.findVideoById(videoId)
                        if (video != null) {
                            val upNext = uiState.videos.filter { it.id != video.id }
                            PlayerScreen(
                                video = video,
                                upNextVideos = upNext,
                                onBack = { navController.popBackStack() },
                                onSelectVideo = { next ->
                                    navController.navigate("player/${next.id}") {
                                        popUpTo("player/${video.id}") { inclusive = true }
                                    }
                                }
                            )
                        }
                    }

                    composable("settings") {
                        SettingsScreen(
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onLaunchSignIn = { viewModel.getAccountPickerIntent() },
                            onAccountSignedIn = viewModel::updateAccountEmail,
                            onSaveChannelConfig = viewModel::saveChannelConfig,
                            onSaveYoutubeApiKey = viewModel::saveYoutubeApiKey,
                            onClearThumbnailCache = viewModel::clearThumbnailCache,
                            onLoadFolders = viewModel::loadFoldersForAccount
                        )
                    }
                }
            }
        }
    }
}
