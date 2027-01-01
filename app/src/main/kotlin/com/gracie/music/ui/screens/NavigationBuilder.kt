/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.ui.screens

import com.gracie.music.ui.screens.settings.AiSettings
import com.gracie.music.ui.screens.HistoryScreen
import com.gracie.music.ui.screens.StatsScreen
import com.gracie.music.ui.screens.ListeningSummaryScreen
import com.gracie.music.ui.screens.DetailedListeningHistoryScreen
import com.gracie.music.ui.screens.ListenTogetherScreen
import com.gracie.music.ui.screens.CommentTogetherScreen
import com.gracie.music.ui.screens.settings.integrations.ListenTogetherSettings
import com.gracie.music.ui.screens.settings.DiscordLoginScreen
import com.gracie.music.ui.screens.settings.integrations.DiscordSettings
import com.gracie.music.ui.screens.recognition.RecognitionScreen
import com.gracie.music.ui.screens.recognition.RecognitionHistoryScreen
import com.gracie.music.ui.screens.settings.SpotifyLoginScreen
import com.gracie.music.ui.screens.settings.SpotifyPlaylistScreen
import com.gracie.music.ui.screens.settings.SpotifyScreen
import com.gracie.music.viewmodels.SpotifyViewModel
import com.gracie.music.ui.screens.settings.integrations.IntegrationScreen
import com.gracie.music.ui.screens.settings.integrations.LastFMSettings
import com.gracie.music.ui.screens.settings.integrations.ListenBrainzSettings
import android.app.Activity
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.navigation.navArgument
import com.gracie.music.constants.DarkModeKey
import com.gracie.music.constants.PureBlackKey
import com.gracie.music.ui.screens.artist.ArtistAlbumsScreen
import com.gracie.music.ui.screens.artist.ArtistItemsScreen
import com.gracie.music.ui.screens.artist.ArtistScreen
import com.gracie.music.ui.screens.artist.ArtistSongsScreen
import com.gracie.music.ui.screens.equalizer.EqScreen
import com.gracie.music.ui.screens.library.LibraryScreen
import com.gracie.music.ui.screens.library.LocalMusicScreen
import com.gracie.music.ui.screens.playlist.AutoPlaylistScreen
import com.gracie.music.ui.screens.playlist.CachePlaylistScreen
import com.gracie.music.ui.screens.playlist.LocalPlaylistScreen
import com.gracie.music.ui.screens.playlist.OnlinePlaylistScreen
import com.gracie.music.ui.screens.playlist.TopPlaylistScreen
import com.gracie.music.ui.screens.search.OnlineSearchResult
import com.gracie.music.ui.screens.search.SearchScreen
import com.gracie.music.ui.screens.settings.AppearanceSettings
import com.gracie.music.ui.screens.settings.FontSelectionScreen
import com.gracie.music.ui.screens.settings.BackupAndRestore
import com.gracie.music.ui.screens.settings.AutoBackupSettings
import androidx.hilt.navigation.compose.hiltViewModel
import com.gracie.music.ui.screens.settings.ContentSettings
import com.gracie.music.ui.screens.settings.DarkMode
import com.gracie.music.ui.screens.settings.PlayerSettings
import com.gracie.music.ui.screens.settings.JioSettings
import com.gracie.music.ui.screens.settings.SponsorBlockSettings
import com.gracie.music.ui.screens.settings.PrivacySettings
import com.gracie.music.ui.screens.settings.RomanizationSettings
import com.gracie.music.ui.screens.settings.SettingsScreen
import com.gracie.music.ui.screens.settings.AccountSettingsScreen
import com.gracie.music.ui.screens.settings.StorageSettings
import com.gracie.music.ui.screens.settings.ThemeSettings
import com.gracie.music.ui.screens.wrapped.WrappedScreen
import com.gracie.music.utils.rememberEnumPreference
import com.gracie.music.utils.rememberPreference
import com.gracie.music.ui.screens.equalizer.axion.AxionEqScreen
import com.gracie.music.viewmodels.HomeViewModel

@OptIn(ExperimentalMaterial3Api::class)
fun NavGraphBuilder.navigationBuilder(
    navController: NavHostController,
    scrollBehavior: TopAppBarScrollBehavior,
    activity: Activity,
    snackbarHostState: SnackbarHostState,
    homeViewModel: HomeViewModel
) {
    composable(Screens.Home.route) {
        HomeScreen(
            navController = navController,
            snackbarHostState = snackbarHostState,
            viewModel = homeViewModel
        )
    }

    composable(Screens.Search.route) {
        val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = false)
        val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.AUTO)
        val isSystemInDarkTheme = isSystemInDarkTheme()
        val useDarkTheme = remember(darkTheme, isSystemInDarkTheme) {
            if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
        }
        val pureBlack = remember(pureBlackEnabled, useDarkTheme) {
            pureBlackEnabled && useDarkTheme
        }
        SearchScreen(
            navController = navController,
            pureBlack = pureBlack
        )
    }

    composable(Screens.Library.route) {
        LibraryScreen(navController, scrollBehavior)
    }



    composable(Screens.Local.route) {
        LocalMusicScreen(navController)
    }

    composable("mood_and_genres") {
        MoodAndGenresScreen(navController, scrollBehavior)
    }

    composable("account") {
        AccountScreen(navController, scrollBehavior)
    }

    composable("settings/ai") {
        AiSettings(navController, scrollBehavior)
    }

    composable("charts_screen") {
        ChartsScreen(navController)
    }

    composable("new_release") {
        NewReleaseScreen(navController, scrollBehavior)
    }

    composable(
        route = "browse/{browseId}",
        arguments = listOf(
            navArgument("browseId") {
                type = NavType.StringType
            }
        )
    ) {
        BrowseScreen(
            navController,
            scrollBehavior,
            it.arguments?.getString("browseId")
        )
    }

    composable(
        route = "search/{query}",
        arguments = listOf(
            navArgument("query") {
                type = NavType.StringType
            },
        ),
        enterTransition = {
            fadeIn(tween(250))
        },
        exitTransition = {
            if (targetState.destination.route?.startsWith("search/") == true) {
                fadeOut(tween(200))
            } else {
                fadeOut(tween(200)) + slideOutHorizontally { -it / 2 }
            }
        },
        popEnterTransition = {
            if (initialState.destination.route?.startsWith("search/") == true) {
                fadeIn(tween(250))
            } else {
                fadeIn(tween(250)) + slideInHorizontally { -it / 2 }
            }
        },
        popExitTransition = {
            fadeOut(tween(200))
        },
    ) {
        OnlineSearchResult(navController)
    }

    composable(
        route = "album/{albumId}",
        arguments = listOf(
            navArgument("albumId") {
                type = NavType.StringType
            },
        ),
    ) {
        AlbumScreen(navController, scrollBehavior)
    }

    composable(
        route = "artist/{artistId}",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
        ),
    ) {
        ArtistScreen(navController, scrollBehavior)
    }

    composable(
        route = "artist/{artistId}/songs",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
        ),
    ) {
        ArtistSongsScreen(navController, scrollBehavior)
    }

    composable(
        route = "artist/{artistId}/albums",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            }
        )
    ) {
        ArtistAlbumsScreen(navController, scrollBehavior)
    }

    composable(
        route = "artist/{artistId}/items?browseId={browseId}?params={params}",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
            navArgument("browseId") {
                type = NavType.StringType
                nullable = true
            },
            navArgument("params") {
                type = NavType.StringType
                nullable = true
            },
        ),
    ) {
        ArtistItemsScreen(navController, scrollBehavior)
    }

    composable(
        route = "online_playlist/{playlistId}",
        arguments = listOf(
            navArgument("playlistId") {
                type = NavType.StringType
            },
        ),
    ) {
        OnlinePlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "local_playlist/{playlistId}",
        arguments = listOf(
            navArgument("playlistId") {
                type = NavType.StringType
            },
        ),
    ) {
        LocalPlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "auto_playlist/{playlist}",
        arguments = listOf(
            navArgument("playlist") {
                type = NavType.StringType
            },
        ),
    ) {
        AutoPlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "cache_playlist/{playlist}",
        arguments = listOf(
            navArgument("playlist") {
                type = NavType.StringType
            },
        ),
    ) {
        CachePlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "top_playlist/{top}",
        arguments = listOf(
            navArgument("top") {
                type = NavType.StringType
            },
        ),
    ) {
        TopPlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "youtube_browse/{browseId}?params={params}",
        arguments = listOf(
            navArgument("browseId") {
                type = NavType.StringType
                nullable = true
            },
            navArgument("params") {
                type = NavType.StringType
                nullable = true
            },
        ),
    ) {
        YouTubeBrowseScreen(navController)
    }

    composable("settings") {
        SettingsScreen(navController, scrollBehavior, homeViewModel)
    }



    composable("settings/account") {
        AccountSettingsScreen(navController, scrollBehavior, homeViewModel)
    }

    composable("settings/appearance") {
        AppearanceSettings(navController, scrollBehavior, activity, snackbarHostState)
    }

    composable("settings/appearance/theme") {
        ThemeSettings(navController)
    }


    composable("settings/appearance/font") {
        FontSelectionScreen(navController, scrollBehavior)
    }

    composable("settings/integrations") {
        IntegrationScreen(navController, scrollBehavior)
    }

    composable("settings/integrations/spotify") {
        val rootEntry = remember(it) { navController.getBackStackEntry(navController.graph.id) }
        val viewModel: SpotifyViewModel = hiltViewModel(rootEntry)
        SpotifyScreen(navController, scrollBehavior, viewModel)
    }

    composable("settings/integrations/spotify/login") {
        val rootEntry = remember(it) { navController.getBackStackEntry(navController.graph.id) }
        val viewModel: SpotifyViewModel = hiltViewModel(rootEntry)
        SpotifyLoginScreen(
            navController = navController,
            onCookiesCaptured = { spDc, spKey ->
                viewModel.connectWithCookies(spDc, spKey)
            }
        )
    }

    composable("settings/integrations/spotify/playlists") {
        val rootEntry = remember(it) { navController.getBackStackEntry(navController.graph.id) }
        val viewModel: SpotifyViewModel = hiltViewModel(rootEntry)
        SpotifyPlaylistScreen(navController, viewModel)
    }

    composable("listen_together_from_topbar") {
        ListenTogetherScreen(navController, showTopBar = true)
    }

    composable("listen_together/chat") {
        CommentTogetherScreen(navController)
    }

    composable("settings/integrations/listen_together") {
        ListenTogetherSettings(navController, scrollBehavior)
    }

    composable("history") {
        HistoryScreen(navController)
    }

    composable("stats") {
        StatsScreen(navController)
    }

    composable("settings/listening_summary") {
        ListeningSummaryScreen(navController)
    }

    composable(
        route = "detailed_listening_history/{startTimestamp}",
        arguments = listOf(
            navArgument("startTimestamp") {
                type = NavType.StringType
            },
        ),
    ) {
        DetailedListeningHistoryScreen(navController)
    }

    composable("recognition") {
        RecognitionScreen(navController)
    }

    composable("recognition_history") {
        RecognitionHistoryScreen(navController)
    }

    composable("settings/integrations/discord") {
        DiscordSettings(navController, scrollBehavior, snackbarHostState)
    }

    composable("settings/discord/login") {
        DiscordLoginScreen(navController)
    }

    composable("settings/integrations/lastfm") {
        LastFMSettings(navController, scrollBehavior)
    }

    composable("settings/integrations/listenbrainz") {
        ListenBrainzSettings(navController, scrollBehavior)
    }

    composable("settings/content") {
        ContentSettings(navController, scrollBehavior)
    }

    composable("settings/content/romanization") {
        RomanizationSettings(navController, scrollBehavior)
    }

    
    composable("settings/player") {
        PlayerSettings(navController, scrollBehavior)
    }

    composable("settings/player/jio") {
        JioSettings(navController, scrollBehavior)
    }

    composable("settings/player/sponsorblock") {
        SponsorBlockSettings(navController, scrollBehavior)
    }

    composable("settings/storage") {
        StorageSettings(navController, scrollBehavior)
    }

    composable("settings/equalizer") {
        AxionEqScreen(onBackClick = { navController.navigateUp() })
    }

    composable("settings/privacy") {
        PrivacySettings(navController, scrollBehavior)
    }

    composable("settings/backup_restore") {
        BackupAndRestore(navController, scrollBehavior)
    }

    composable("settings/backup_restore/autobackup") {
        AutoBackupSettings(navController, scrollBehavior)
    }











    composable("login") {
        LoginScreen(navController)
    }

    composable("wrapped") {
        WrappedScreen(navController)
    }

    dialog("equalizer") {
        EqScreen(navController = navController)
    }


}
