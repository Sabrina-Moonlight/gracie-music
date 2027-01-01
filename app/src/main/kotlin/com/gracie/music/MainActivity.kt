/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music

import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeInput
import androidx.compose.animation.core.Easing
import com.gracie.music.ui.component.frosted
import dev.chrisbanes.haze.rememberHazeState
import dev.chrisbanes.haze.hazeSource
import com.gracie.music.ui.component.LocalNavHazeState
import com.gracie.music.constants.FrostedMiniPlayerKey
import com.gracie.music.constants.FrostedNavBarKey
import com.gracie.music.constants.ListenTogetherUsernameKey
import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.gracie.music.constants.LastPlayerExpandedKey
import com.gracie.music.constants.LastSeenStarPromptVersionKey
import com.gracie.music.constants.HasStarredRepoKey
import com.gracie.music.ui.component.ActionPromptDialog
import com.gracie.music.ui.component.LocalCropAlbumArt
import com.gracie.music.ui.component.LocalSwipeToSong
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import com.gracie.music.ui.component.snackbar.SnackbarManager
import com.gracie.music.ui.component.snackbar.LocalSnackbarHostState
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.util.fastAny
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.coroutineScope
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import com.gracie.music.constants.AppBarHeight
import com.gracie.music.constants.AppLanguageKey
import com.gracie.music.constants.CropAlbumArtKey
import com.gracie.music.constants.SwipeToSongKey
import com.gracie.music.constants.DarkModeKey
import com.gracie.music.constants.DefaultOpenTabKey
import com.gracie.music.constants.DisableScreenshotKey
import com.gracie.music.constants.DynamicThemeKey
import com.gracie.music.constants.EnableHighRefreshRateKey
import com.gracie.music.constants.EnableSettingsPopupKey
import com.gracie.music.constants.MiniPlayerBottomSpacing
import com.gracie.music.constants.MiniPlayerHeight
import com.gracie.music.constants.NavigationBarAnimationSpec
import com.gracie.music.constants.NavigationBarHeight
import android.util.Log
import androidx.compose.ui.platform.LocalContext
import com.gracie.music.constants.PauseListenHistoryKey
import com.gracie.music.constants.PauseSearchHistoryKey
import com.gracie.music.constants.PureBlackKey
import com.gracie.music.constants.SYSTEM_DEFAULT
import com.gracie.music.constants.SelectedThemeColorKey
import com.gracie.music.constants.SlimNavBarHeight
import com.gracie.music.constants.SlimNavBarKey
import com.gracie.music.constants.FloatingNavBarKey
import com.gracie.music.constants.StopMusicOnTaskClearKey
import com.gracie.music.constants.UseNewMiniPlayerDesignKey
import com.gracie.music.constants.UseAppleMiniPlayerKey
import com.gracie.music.db.MusicDatabase
import com.gracie.music.db.entities.SearchHistory
import com.gracie.music.extensions.toEnum
import com.gracie.music.models.toMediaMetadata
import com.gracie.music.playback.DownloadUtil
import com.gracie.music.playback.MusicService
import com.gracie.music.playback.MusicService.MusicBinder
import com.gracie.music.playback.PlayerConnection
import com.gracie.music.playback.queues.YouTubeQueue
import com.gracie.music.ui.component.AppNavigationBar
import com.gracie.music.ui.component.AppNavigationRail
import com.gracie.music.ui.component.BottomSheetMenu
import com.gracie.music.ui.component.BottomSheetPage
import com.gracie.music.ui.component.LocalBottomSheetPageState
import com.gracie.music.ui.component.LocalMenuState
import com.gracie.music.ui.component.rememberBottomSheetState
import com.gracie.music.ui.component.shimmer.ShimmerTheme
import com.gracie.music.ui.menu.YouTubeSongMenu
import com.gracie.music.ui.player.BottomSheetPlayer
import com.gracie.music.ui.screens.Screens
import com.gracie.music.ui.screens.SettingsDropdownMenu
import com.gracie.music.ui.screens.navigationBuilder
import com.gracie.music.ui.screens.settings.DarkMode
import com.gracie.music.ui.screens.settings.NavigationTab
import com.gracie.music.ui.theme.LargeScreenScale
import com.gracie.music.ui.theme.ColorSaver
import com.gracie.music.ui.theme.DefaultThemeColor
import com.gracie.music.ui.theme.graciemusicTheme
import com.gracie.music.ui.theme.extractThemeColor
import com.gracie.music.ui.utils.appBarScrollBehavior
import com.gracie.music.ui.utils.resetHeightOffset
import com.gracie.music.utils.SyncUtils
import androidx.datastore.preferences.core.edit
import com.gracie.music.utils.dataStore
import com.gracie.music.utils.get
import com.gracie.music.utils.getAsync
import com.gracie.music.utils.rememberEnumPreference
import com.gracie.music.utils.rememberPreference
import com.gracie.music.utils.reportException
import com.gracie.music.utils.setAppLocale
import com.gracie.music.viewmodels.HomeViewModel
import com.gracie.music.ui.screens.search.suggestions.SuggestionsViewModel
import com.valentinilk.shimmer.LocalShimmerTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import javax.inject.Inject
import androidx.activity.viewModels
import androidx.compose.material3.LocalContentColor

@Suppress("DEPRECATION", "ASSIGNED_BUT_NEVER_ACCESSED_VARIABLE")
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    companion object {
        private const val ACTION_SEARCH = "com.gracie.music.action.SEARCH"
        private const val ACTION_LIBRARY = "com.gracie.music.action.LIBRARY"
    }

    @Inject
    lateinit var database: MusicDatabase

    @Inject
    lateinit var downloadUtil: DownloadUtil

    @Inject
    lateinit var syncUtils: SyncUtils

    @Inject
    lateinit var listenTogetherManager: com.gracie.music.listentogether.ListenTogetherManager

    private lateinit var navController: NavHostController
    private var pendingIntent: Intent? = null

    private var playerConnection by mutableStateOf<PlayerConnection?>(null)

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service is MusicBinder) {
                try {
                    playerConnection?.dispose()
                    playerConnection = PlayerConnection(applicationContext, service, database, lifecycleScope)
                    listenTogetherManager.setPlayerConnection(playerConnection)
                    Timber.tag("MainActivity").d("PlayerConnection created successfully")
                } catch (e: Exception) {
                    Timber.tag("MainActivity").e(e, "Failed to create PlayerConnection")
                    // Retry after a delay of 500ms
                    lifecycleScope.launch {
                        delay(500)
                        try {
                            playerConnection?.dispose()
                            playerConnection = PlayerConnection(applicationContext, service, database, lifecycleScope)
                            listenTogetherManager.setPlayerConnection(playerConnection)
                        } catch (e2: Exception) {
                            Timber.tag("MainActivity").e(e2, "Failed to create PlayerConnection on retry")
                        }
                    }
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            listenTogetherManager.setPlayerConnection(null)
            playerConnection?.dispose()
            playerConnection = null
        }
    }

    override fun onStart() {
        super.onStart()
        // Request notification permission on Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1000)
            }
        }

        // On Android 12+, we can't start foreground services from background
        // Use BIND_AUTO_CREATE which will create the service if needed
        // The service will call startForeground() in onCreate() when bound
        bindService(
            Intent(this, MusicService::class.java),
            serviceConnection,
            BIND_AUTO_CREATE
        )
    }

    override fun onStop() {
        unbindService(serviceConnection)
        super.onStop()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (dataStore.get(StopMusicOnTaskClearKey, false) &&
            playerConnection?.isPlaying?.value == true &&
            isFinishing
        ) {
            stopService(Intent(this, MusicService::class.java))
        }
        listenTogetherManager.setPlayerConnection(null)
        playerConnection?.dispose()
        playerConnection = null
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (::navController.isInitialized) {
            handleDeepLinkIntent(intent, navController)
        } else {
            pendingIntent = intent
        }
    }

    @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
    @OptIn(ExperimentalMaterial3Api::class)
    /** true solo en un arranque nuevo de la actividad (no al girar la pantalla): restaura el reproductor abierto. */
    private var restorePlayerOnStart = false

    override fun onCreate(savedInstanceState: Bundle?) {
        restorePlayerOnStart = savedInstanceState == null
        if (restorePlayerOnStart) com.gracie.music.ui.player.PlayerRestore.internalStateConsumed = false
        val splashScreen = installSplashScreen()
        var isStartupTimeoutReached by mutableStateOf(false)
        lifecycleScope.launch {
            delay(2000L)
            isStartupTimeoutReached = true
        }
        splashScreen.setKeepOnScreenCondition {
            playerConnection == null && !isStartupTimeoutReached
        }
        super.onCreate(savedInstanceState)
        listenTogetherManager.initialize()
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_LTR
        WindowCompat.setDecorFitsSystemWindows(window, false)


        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val locale = dataStore[AppLanguageKey]
                ?.takeUnless { it == SYSTEM_DEFAULT }
                ?.let { Locale.forLanguageTag(it) }
                ?: Locale.getDefault()
            setAppLocale(this, locale)
        }

        lifecycleScope.launch {
            dataStore.data
                .map { it[DisableScreenshotKey] ?: false }
                .distinctUntilChanged()
                .collectLatest {
                    if (it) {
                        window.setFlags(
                            WindowManager.LayoutParams.FLAG_SECURE,
                            WindowManager.LayoutParams.FLAG_SECURE,
                        )
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
        }

        setContent {
            LargeScreenScale {
                graciemusicApp(
                    playerConnection = playerConnection,
                    database = database,
                    downloadUtil = downloadUtil,
                    syncUtils = syncUtils,
                )
            }
        }
    }

    @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun graciemusicApp(
        playerConnection: PlayerConnection?,
        database: MusicDatabase,
        downloadUtil: DownloadUtil,
        syncUtils: SyncUtils,
    ) {
        val enableDynamicTheme by rememberPreference(DynamicThemeKey, defaultValue = true)
        val enableHighRefreshRate by rememberPreference(EnableHighRefreshRateKey, defaultValue = true)
        val context = LocalContext.current
        val snackbarHostState = remember { SnackbarHostState() }

        LaunchedEffect(Unit) {
            SnackbarManager.events.collectLatest { event ->
                snackbarHostState.currentSnackbarData?.dismiss()
                val messageStr = context.getString(event.messageResource)
                val actionLabelStr = event.actionLabel?.let { context.getString(it) }
                val result = snackbarHostState.showSnackbar(
                    message = messageStr,
                    actionLabel = actionLabelStr,
                    duration = event.duration
                )
                if (result == SnackbarResult.ActionPerformed) {
                    event.onAction?.invoke()
                }
            }
        }

        LaunchedEffect(enableHighRefreshRate) {
            val window = this@MainActivity.window
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val layoutParams = window.attributes
                val oldModeId = layoutParams.preferredDisplayModeId
                
                if (enableHighRefreshRate) {
                    layoutParams.preferredDisplayModeId = 0
                } else {
                    val modes = window.windowManager.defaultDisplay.supportedModes
                    val mode60 = modes.firstOrNull { kotlin.math.abs(it.refreshRate - 60f) < 1f }
                        ?: modes.minByOrNull { kotlin.math.abs(it.refreshRate - 60f) }

                    if (mode60 != null) {
                        layoutParams.preferredDisplayModeId = mode60.modeId
                    }
                }
                
                if (layoutParams.preferredDisplayModeId != oldModeId) {
                    window.attributes = layoutParams
                }
            } else {
                val params = window.attributes
                val oldRefreshRate = params.preferredRefreshRate
                
                if (enableHighRefreshRate) {
                    params.preferredRefreshRate = 0f
                } else {
                    params.preferredRefreshRate = 60f
                }
                
                if (params.preferredRefreshRate != oldRefreshRate) {
                    window.attributes = params
                }
            }
        }

        val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.AUTO)

        val uriHandler = LocalUriHandler.current
        val currentVersion = BuildConfig.VERSION_NAME


        val isSystemInDarkTheme = isSystemInDarkTheme()
        val useDarkTheme = remember(darkTheme, isSystemInDarkTheme) {
            if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
        }

        LaunchedEffect(useDarkTheme) {
            setSystemBarAppearance(useDarkTheme)
        }

        val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = false)
        val pureBlack = remember(pureBlackEnabled, useDarkTheme) {
            pureBlackEnabled && useDarkTheme
        }

        val (selectedThemeColorInt) = rememberPreference(SelectedThemeColorKey, defaultValue = DefaultThemeColor.toArgb())
        val selectedThemeColor = Color(selectedThemeColorInt)

        var themeColor by rememberSaveable(stateSaver = ColorSaver) {
            mutableStateOf(selectedThemeColor)
        }

        LaunchedEffect(selectedThemeColor) {
            if (!enableDynamicTheme) {
                themeColor = selectedThemeColor
            }
        }

        LaunchedEffect(playerConnection, enableDynamicTheme, selectedThemeColor) {
            val playerConnection = playerConnection
            if (!enableDynamicTheme || playerConnection == null) {
                themeColor = selectedThemeColor
                return@LaunchedEffect
            }

            playerConnection.service.currentMediaMetadata.collectLatest { song ->
                if (song?.thumbnailUrl != null) {
                    withContext(Dispatchers.IO) {
                        try {
                            val result = imageLoader.execute(
                                ImageRequest.Builder(this@MainActivity)
                                    .data(song.thumbnailUrl)
                                    .size(256, 256) // Palette ya reduce la imagen; no hace falta el tamaño original
                                    .allowHardware(false)
                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                    .diskCachePolicy(CachePolicy.ENABLED)
                                    .networkCachePolicy(CachePolicy.ENABLED)
                                    .crossfade(false)
                                    .build()
                            )
                            themeColor = result.image?.toBitmap()?.extractThemeColor() ?: selectedThemeColor
                        } catch (e: Exception) {
                            // Fallback to default on error
                            themeColor = selectedThemeColor
                        }
                    }
                } else {
                    themeColor = selectedThemeColor
                }
            }
        }

        graciemusicTheme(
            darkTheme = useDarkTheme,
            pureBlack = pureBlack,
            themeColor = themeColor,
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (pureBlack) Color.Black else MaterialTheme.colorScheme.surface)
            ) {
                val focusManager = LocalFocusManager.current
                val density = LocalDensity.current
                val configuration = LocalWindowInfo.current
                val cutoutInsets = WindowInsets.displayCutout
                val windowsInsets = WindowInsets.systemBars
                val bottomInset = with(density) { windowsInsets.getBottom(density).toDp() }
                val bottomInsetDp = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()

                val navController = rememberNavController()
                val homeViewModel: HomeViewModel = hiltViewModel()
                // Pre-warm SuggestionsViewModel at Activity scope so Search is ready, but only
                // after startup so it does not compete with the first screen
                var preloadSuggestions by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    delay(App.STARTUP_EXTRAS_DELAY_MS)
                    preloadSuggestions = true
                }
                if (preloadSuggestions) hiltViewModel<SuggestionsViewModel>()
                val accountImageUrl by homeViewModel.accountImageUrl.collectAsState()
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val (previousTab, setPreviousTab) = rememberSaveable { mutableStateOf("home") }

                val navigationItems = remember { Screens.MainScreens }
                val (slimNav) = rememberPreference(SlimNavBarKey, defaultValue = false)
                val (floatingNav) = rememberPreference(FloatingNavBarKey, defaultValue = false)
                val (frostedNavBar) = rememberPreference(FrostedNavBarKey, defaultValue = true)
                val (frostedMiniPlayer) = rememberPreference(FrostedMiniPlayerKey, defaultValue = false)
                val (useNewMiniPlayerDesign) = rememberPreference(UseNewMiniPlayerDesignKey, defaultValue = true)
                val (useAppleMiniPlayer) = rememberPreference(UseAppleMiniPlayerKey, defaultValue = false)
                val defaultOpenTab = remember {
                    dataStore[DefaultOpenTabKey].toEnum(defaultValue = NavigationTab.HOME)
                }
                val tabOpenedFromShortcut = remember {
                    when (intent?.action) {
                        ACTION_SEARCH -> NavigationTab.LIBRARY
                        ACTION_LIBRARY -> NavigationTab.SEARCH
                        else -> null
                    }
                }

                val topLevelScreens = remember {
                    listOf(
                        Screens.Home.route,
                        Screens.Library.route,
                        Screens.Local.route,
                        "settings",
                    )
                }

                val (query, onQueryChange) = rememberSaveable(stateSaver = TextFieldValue.Saver) {
                    mutableStateOf(TextFieldValue())
                }

                val onSearch: (String) -> Unit = remember {
                    { searchQuery ->
                        if (searchQuery.isNotEmpty()) {
                            navController.navigate("search/${URLEncoder.encode(searchQuery, "UTF-8")}")

                            // El ajuste se lee en el hilo de fondo (antes bloqueaba el hilo principal al buscar)
                            lifecycleScope.launch(Dispatchers.IO) {
                                if (dataStore.getAsync(PauseSearchHistoryKey) != true) {
                                    database.query {
                                        insert(SearchHistory(query = searchQuery))
                                    }
                                }
                            }
                        }
                    }
                }

                // Use derivedStateOf to avoid unnecessary recompositions
                val currentRoute by remember {
                    derivedStateOf { navBackStackEntry?.destination?.route }
                }

                val inSearchScreen by remember {
                    derivedStateOf { currentRoute?.startsWith("search/") == true }
                }
                val navigationItemRoutes = remember(navigationItems) {
                    navigationItems.map { it.route }.toSet()
                }

                val shouldShowNavigationBar = remember(currentRoute, navigationItemRoutes) {
                    currentRoute == null ||
                        navigationItemRoutes.contains(currentRoute) ||
                        currentRoute.orEmpty().startsWith("search/")
                }

                val isLandscape = configuration.containerDpSize.width > configuration.containerDpSize.height

                val showRail = isLandscape && !inSearchScreen
                val navHazeState = if ((frostedNavBar && !showRail) || frostedMiniPlayer) rememberHazeState() else null
                val barsHazeState = navHazeState.takeIf { frostedNavBar && !showRail }

                val navPadding = if (shouldShowNavigationBar && !showRail) {
                    if (slimNav) SlimNavBarHeight else NavigationBarHeight
                } else {
                    0.dp
                }

                val navigationBarHeight by animateDpAsState(
                    targetValue = if (shouldShowNavigationBar && !showRail) NavigationBarHeight else 0.dp,
                    animationSpec = NavigationBarAnimationSpec,
                    label = "navBarHeight",
                )

                val isSnackbarShowing = snackbarHostState.currentSnackbarData != null
                val extraSnackbarHeight by animateDpAsState(
                    targetValue = if (isSnackbarShowing) 64.dp else 0.dp,
                    label = "snackbarHeight"
                )

                val playerBottomSheetState = rememberBottomSheetState(
                    dismissedBound = 0.dp,
                    collapsedBound = bottomInset +
                        (if (!showRail && shouldShowNavigationBar) navPadding else 0.dp) +
                        extraSnackbarHeight +
                        (if (useNewMiniPlayerDesign || useAppleMiniPlayer) MiniPlayerBottomSpacing else 0.dp) +
                        MiniPlayerHeight,
                    expandedBound = maxHeight,
                )

                // Blur de abajo: acompaña a la barra flotante; sin barra, al mini reproductor. La barra normal ya es esmerilada.
                // Se excluyen las pantallas con botones o campos de texto pegados al borde inferior.
                val showBottomBlur = barsHazeState != null &&
                    (if (shouldShowNavigationBar) floatingNav else !playerBottomSheetState.isDismissed) &&
                    currentRoute !in setOf(
                        "wrapped", "update", "login", "listen_together/chat",
                        "settings/discord/login", "settings/integrations/spotify/login",
                    )

                val playerAwareWindowInsets = remember(
                    bottomInset,
                    shouldShowNavigationBar,
                    playerBottomSheetState.isDismissed,
                    showRail,
                    extraSnackbarHeight
                ) {
                    var bottom = bottomInset
                    if (shouldShowNavigationBar && !showRail) {
                        bottom += NavigationBarHeight
                    }
                    bottom += extraSnackbarHeight
                    if (!playerBottomSheetState.isDismissed) bottom += MiniPlayerHeight
                    windowsInsets
                        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                        .add(WindowInsets(top = AppBarHeight, bottom = bottom))
                }
                appBarScrollBehavior(
                    canScroll = {
                        !inSearchScreen &&
                            (playerBottomSheetState.isCollapsed || playerBottomSheetState.isDismissed)
                    }
                )

                val topAppBarScrollBehavior = appBarScrollBehavior(
                    canScroll = {
                        // En Library la barra la mueve la propia pantalla según la lista
                        navBackStackEntry?.destination?.route != Screens.Library.route &&
                        !inSearchScreen &&
                            (playerBottomSheetState.isCollapsed || playerBottomSheetState.isDismissed)
                    },
                )

                // Navigation tracking
                LaunchedEffect(navBackStackEntry) {
                    if (inSearchScreen) {
                        val searchQuery = withContext(Dispatchers.IO) {
                            val rawQuery = navBackStackEntry?.arguments?.getString("query").orEmpty()
                            try {
                                URLDecoder.decode(rawQuery, "UTF-8")
                            } catch (e: IllegalArgumentException) {
                                rawQuery
                            }
                        }
                        onQueryChange(
                            TextFieldValue(
                                searchQuery,
                                TextRange(searchQuery.length)
                            )
                        )
                    } else if (navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route }) {
                        onQueryChange(TextFieldValue())
                    }

                    // Reset scroll behavior for main navigation items
                    if (navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route }) {
                        if (navigationItems.fastAny { it.route == previousTab }) {
                            topAppBarScrollBehavior.state.resetHeightOffset()
                        }
                    }

                    topAppBarScrollBehavior.state.resetHeightOffset()

                    // Track previous tab for animations
                    navController.currentBackStackEntry?.destination?.route?.let {
                        setPreviousTab(it)
                    }
                }

                // Restaurar el reproductor abierto (y guardar si está abierto o cerrado).
                LaunchedEffect(playerConnection) {
                    val player = playerConnection?.player ?: return@LaunchedEffect
                    // Si solo se cargó la última canción, se queda en el mini reproductor para no tapar Library
                    val wasExpanded = restorePlayerOnStart &&
                        playerConnection?.service?.restoredLastSongOnly != true &&
                        dataStore.getAsync(LastPlayerExpandedKey, false)
                    restorePlayerOnStart = false
                    if (wasExpanded) {
                        var waited = 0
                        while (player.currentMediaItem == null && waited < 5000) {
                            delay(200)
                            waited += 200
                        }
                        if (player.currentMediaItem != null) {
                            if (playerBottomSheetState.isDismissed) playerBottomSheetState.collapseSoft()
                            playerBottomSheetState.expandSoft()
                        }
                    }
                    androidx.compose.runtime.snapshotFlow {
                        when {
                            playerBottomSheetState.isExpanded -> 1
                            playerBottomSheetState.isCollapsed -> 0
                            else -> -1
                        }
                    }.distinctUntilChanged().collect { st ->
                        if (st >= 0) dataStore.edit { it[LastPlayerExpandedKey] = st == 1 }
                    }
                }

                LaunchedEffect(playerConnection) {
                    val player = playerConnection?.player ?: return@LaunchedEffect
                    if (player.currentMediaItem == null) {
                        if (!playerBottomSheetState.isDismissed) {
                            playerBottomSheetState.dismiss()
                        }
                    } else {
                        if (playerBottomSheetState.isDismissed) {
                            playerBottomSheetState.collapseSoft()
                        }
                    }
                }

                DisposableEffect(playerConnection, playerBottomSheetState) {
                    val player = playerConnection?.player ?: return@DisposableEffect onDispose { }
                    val listener = object : Player.Listener {
                        override fun onMediaItemTransition(
                            mediaItem: MediaItem?,
                            reason: Int,
                        ) {
                            if (mediaItem != null && playerBottomSheetState.isDismissed) {
                                playerBottomSheetState.collapseSoft()
                            }
                        }

                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == Player.STATE_READY &&
                                player.playWhenReady &&
                                player.currentMediaItem != null &&
                                playerBottomSheetState.isDismissed
                            ) {
                                playerBottomSheetState.collapseSoft()
                            }
                        }
                    }
                    player.addListener(listener)
                    onDispose {
                        player.removeListener(listener)
                    }
                }

                var shouldShowTopBar by rememberSaveable { mutableStateOf(false) }

                LaunchedEffect(navBackStackEntry) {
                    val currentRoute = navBackStackEntry?.destination?.route
                    shouldShowTopBar = currentRoute in topLevelScreens && currentRoute != "settings"
                }

                val coroutineScope = rememberCoroutineScope()
                var sharedSong: SongItem? by remember {
                    mutableStateOf(null)
                }

                LaunchedEffect(Unit) {
                    if (pendingIntent != null) {
                        pendingIntent?.let { handleDeepLinkIntent(it, navController) }
                        pendingIntent = null
                    } else {
                        handleDeepLinkIntent(intent, navController)
                    }
                }

                DisposableEffect(Unit) {
                    val listener = Consumer<Intent> { intent ->
                        handleDeepLinkIntent(intent, navController)
                    }

                    addOnNewIntentListener(listener)
                    onDispose { removeOnNewIntentListener(listener) }
                }

                val currentTitleRes = remember(navBackStackEntry) {
                    when (navBackStackEntry?.destination?.route) {
                        Screens.Home.route -> R.string.music
                        Screens.Search.route -> R.string.search
                        Screens.Library.route -> R.string.filter_library
                        Screens.Local.route -> R.string.local_music
                        else -> null
                    }
                }



                val pauseListenHistory by rememberPreference(PauseListenHistoryKey, defaultValue = false)
                val eventCount by remember(database) { database.eventCount() }.collectAsState(initial = 0)
                val showHistoryButton = remember(pauseListenHistory, eventCount) {
                    !(pauseListenHistory && eventCount == 0)
                }

                val baseBg = if (pureBlack) Color.Black else MaterialTheme.colorScheme.surfaceContainer

                // Se leen una sola vez aquí y se reparten a todas las filas de las listas
                val cropAlbumArtShared by rememberPreference(CropAlbumArtKey, false)
                val swipeToSongShared by rememberPreference(SwipeToSongKey, false)
                CompositionLocalProvider(
                    LocalCropAlbumArt provides cropAlbumArtShared,
                    LocalSwipeToSong provides swipeToSongShared,
                    LocalDatabase provides database,
                    LocalContentColor provides if (pureBlack) Color.White else contentColorFor(MaterialTheme.colorScheme.surface),
                    LocalPlayerConnection provides playerConnection,
                    LocalNavHazeState provides navHazeState,
                    LocalPlayerAwareWindowInsets provides playerAwareWindowInsets,
                    LocalDownloadUtil provides downloadUtil,
                    LocalShimmerTheme provides ShimmerTheme,
                    LocalSyncUtils provides syncUtils,
                    LocalListenTogetherManager provides listenTogetherManager,
                    LocalSnackbarHostState provides snackbarHostState,
                ) {
                    // Degradado de arriba (colores del tema) en Home, Library, Downloads y playlists.
                    // En esas pantallas el fondo y la barra de arriba son transparentes para que se vea.
                    val gradientRoute = navBackStackEntry?.destination?.route
                    val hasTopGradient = gradientRoute == Screens.Home.route ||
                        gradientRoute == Screens.Library.route ||
                        gradientRoute == Screens.Local.route ||
                        gradientRoute == "local_playlist/{playlistId}" ||
                        gradientRoute == "online_playlist/{playlistId}"
                    val gradientTop = MaterialTheme.colorScheme.primaryContainer
                    val gradientMid = MaterialTheme.colorScheme.secondaryContainer
                    val pageBg = if (pureBlack) Color.Black else MaterialTheme.colorScheme.surface
                    // Todas las pantallas comparten la barra de scroll. Cada una recuerda cuánto había bajado:
                    // así, al volver a una lista ya desplazada, la barra conserva el fondo y no se mezcla.
                    val scrollOffsets = remember { mutableMapOf<String, Float>() }
                    var offsetRoute by remember { mutableStateOf<String?>(null) }
                    LaunchedEffect(gradientRoute) {
                        val previous = offsetRoute
                        offsetRoute = gradientRoute
                        if (previous != null && previous != gradientRoute) {
                            scrollOffsets[previous] = topAppBarScrollBehavior.state.contentOffset
                            topAppBarScrollBehavior.state.contentOffset = scrollOffsets[gradientRoute] ?: 0f
                            topAppBarScrollBehavior.state.heightOffset = 0f
                        }
                    }
                    // Frosted top bar. Gradient screens stay clear until content scrolls under the bar
                    val topBarScrolled by remember(topAppBarScrollBehavior.state) {
                        derivedStateOf { topAppBarScrollBehavior.state.contentOffset < -1f }
                    }
                    val topHazeState = barsHazeState.takeIf { !hasTopGradient || topBarScrolled }
                    Scaffold(
                        containerColor = if (hasTopGradient) Color.Transparent else pageBg,
                        topBar = {
                            AnimatedVisibility(
                                visible = shouldShowTopBar,
                                enter = fadeIn(animationSpec = tween(durationMillis = 300)),
                                exit = fadeOut(animationSpec = tween(durationMillis = 200))
                            ) {
                                Row {
                                    TopAppBar(
                                        title = {
                                            Text(
                                                text = currentTitleRes?.let { stringResource(it) } ?: "",
                                                style = MaterialTheme.typography.titleLarge.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 24.sp
                                                ),
                                            )
                                        },
                                        actions = {
                                            IconButton(onClick = { navController.navigate("history") }) {
                                                Icon(
                                                    painter = painterResource(R.drawable.music_history),
                                                    contentDescription = stringResource(R.string.history)
                                                )
                                            }
                                            IconButton(onClick = { navController.navigate("stats") }) {
                                                Icon(
                                                    painter = painterResource(R.drawable.stats),
                                                    contentDescription = stringResource(R.string.stats)
                                                )
                                            }
                                            IconButton(onClick = { navController.navigate("listen_together_from_topbar") }) {
                                                Icon(
                                                    painter = painterResource(R.drawable.group_outlined),
                                                    contentDescription = stringResource(R.string.listen_together)
                                                )
                                            }
                                            val (enableSettingsPopup) = rememberPreference(EnableSettingsPopupKey, defaultValue = true)

                                            Box {
                                                var showSettingsDropdown by remember { mutableStateOf(false) }
                                                IconButton(onClick = { 
                                                    if (enableSettingsPopup) {
                                                        showSettingsDropdown = true 
                                                    } else {
                                                        navController.navigate("settings")
                                                    }
                                                }) {
                                                    BadgedBox(badge = {}) {
                                                        if (accountImageUrl != null) {
                                                            AsyncImage(
                                                                model = accountImageUrl,
                                                                contentDescription = stringResource(R.string.account),
                                                                modifier = Modifier
                                                                    .size(32.dp)
                                                                    .clip(CircleShape)
                                                            )
                                                        } else {
                                                            val composition by rememberLottieComposition(
                                                                LottieCompositionSpec.RawRes(R.raw.setting)
                                                            )
                                                            val progress by animateLottieCompositionAsState(
                                                                composition = composition,
                                                                isPlaying = true,
                                                                iterations = 1,
                                                                speed = 1.5f
                                                            )
    
                                                            LottieAnimation(
                                                                composition = composition,
                                                                progress = { progress },
                                                                modifier = Modifier.size(50.dp),
                                                                contentScale = ContentScale.Fit
                                                            )
                                                        }
                                                    }
                                                }
                                                SettingsDropdownMenu(
                                                    expanded = showSettingsDropdown,
                                                    onDismissRequest = { showSettingsDropdown = false },
                                                    onNavigate = { route -> navController.navigate(route) },
                                                    homeViewModel = homeViewModel
                                                )
                                            }
                                        },
                                        // En Descargas la barra se queda fija (sin esconderse ni reaparecer al hacer scroll).
                                        scrollBehavior = if (gradientRoute == Screens.Local.route) null else topAppBarScrollBehavior,
                                        colors = TopAppBarDefaults.topAppBarColors(
                                            containerColor = if (hasTopGradient || topHazeState != null) Color.Transparent else pageBg,
                                            scrolledContainerColor = if (hasTopGradient || topHazeState != null) Color.Transparent else pageBg,
                                            titleContentColor = MaterialTheme.colorScheme.onSurface,
                                            actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        modifier = (
                                            if (topHazeState != null) Modifier.frosted(topHazeState, pageBg) else Modifier
                                        ).windowInsetsPadding(
                                            if (showRail) {
                                                WindowInsets(left = NavigationBarHeight)
                                                    .add(cutoutInsets.only(WindowInsetsSides.Start))
                                            } else {
                                                cutoutInsets.only(WindowInsetsSides.Start + WindowInsetsSides.End)
                                            }
                                        )
                                    )
                                }
                            }
                        },
                        bottomBar = {
                            val onNavItemClick: (Screens, Boolean) -> Unit = remember(navController, coroutineScope, topAppBarScrollBehavior, playerBottomSheetState) {
                                { screen: Screens, isSelected: Boolean ->
                                    if (playerBottomSheetState.isExpanded) {
                                        playerBottomSheetState.collapseSoft()
                                    }

                                    if (isSelected) {
                                        navController.currentBackStackEntry?.savedStateHandle?.set("scrollToTop", true)
                                        // La lista vuelve arriba sola, así que la barra queda limpia
                                        topAppBarScrollBehavior.state.contentOffset = 0f
                                        coroutineScope.launch {
                                            topAppBarScrollBehavior.state.resetHeightOffset()
                                        }
                                    } else {
                                        navController.navigate(screen.route) {
                                            popUpTo(navController.graph.startDestinationId) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                }
                            }

                            val onSearchLongClick: () -> Unit = remember(navController) {
                                {
                                    navController.navigate("recognition") {
                                        launchSingleTop = true
                                    }
                                }
                            }

                            // Pre-calculate values for graphicsLayer to avoid reading state during composition
                            val navBarTotalHeight = bottomInset + NavigationBarHeight

                            if (!showRail && currentRoute != "wrapped" && currentRoute != "update") {
                                Box {
                                    // Degradado difuminado en el borde inferior, como en el proyecto original
                                    if (showBottomBlur && barsHazeState != null) {
                                        val rampEnd = (78f / (bottomInset.value + 78f)).coerceIn(0.4f, 1f)
                                        val backdropRadius = with(LocalDensity.current) { 60f.toDp() }
                                        val backdropStyle = remember(backdropRadius, rampEnd) {
                                            HazeBlurStyle {
                                                blurRadius(backdropRadius)
                                                backgroundColor(Color.Transparent)
                                                progressive(
                                                    HazeProgressive.verticalGradient(
                                                        startIntensity = 0f,
                                                        endIntensity = 1f,
                                                        easing = Easing { (it / rampEnd).coerceIn(0f, 1f) }
                                                    )
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .fillMaxWidth()
                                                .height(bottomInset + 78.dp)
                                                .graphicsLayer {
                                                    // Se queda fijo aunque la barra se oculte; solo baja al abrir el reproductor
                                                    translationY = navBarTotalHeight.toPx() *
                                                        playerBottomSheetState.progress.coerceIn(0f, 1f)
                                                }
                                                .hazeBlur(input = HazeInput.Sources(barsHazeState), style = backdropStyle)
                                                .background(
                                                    Brush.verticalGradient(
                                                        0f to Color.Transparent,
                                                        rampEnd to baseBg.copy(alpha = 0.65f),
                                                        1f to baseBg.copy(alpha = 0.65f)
                                                    )
                                                )
                                        )
                                    }

                                    BottomSheetPlayer(
                                        state = playerBottomSheetState,
                                        navController = navController,
                                        pureBlack = pureBlack
                                    )

                                    val snackbarBottomPadding = remember(bottomInset, shouldShowNavigationBar, slimNav) {
                                        var bottom = bottomInset
                                        if (shouldShowNavigationBar) {
                                            bottom += if (slimNav) SlimNavBarHeight else NavigationBarHeight
                                        }
                                        bottom
                                    }

                                    SnackbarHost(
                                        hostState = snackbarHostState,
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = snackbarBottomPadding)
                                            .graphicsLayer {
                                                alpha = (1f - playerBottomSheetState.progress).coerceIn(0f, 1f)
                                            }
                                    ) { data ->
                                        Snackbar(
                                            snackbarData = data,
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            actionColor = MaterialTheme.colorScheme.primary,
                                            actionContentColor = MaterialTheme.colorScheme.primary,
                                            dismissActionContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }

                                    AppNavigationBar(
                                        navigationItems = navigationItems,
                                        currentRoute = currentRoute,
                                        onItemClick = onNavItemClick,
                                        pureBlack = pureBlack,
                                        slimNav = slimNav,
                                        onSearchLongClick = onSearchLongClick,
                                        floatingNav = floatingNav,
                                        bottomInset = bottomInset,
                                        hazeState = barsHazeState,
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .height(bottomInset + navPadding)
                                            // Use graphicsLayer instead of offset to avoid recomposition
                                            // graphicsLayer runs during draw phase, not composition phase
                                            .graphicsLayer {
                                                val navBarHeightPx = navigationBarHeight.toPx()
                                                val totalHeightPx = navBarTotalHeight.toPx()

                                                translationY = if (navBarHeightPx == 0f) {
                                                    totalHeightPx
                                                } else {
                                                    // Read progress only during draw phase
                                                    val progress = playerBottomSheetState.progress.coerceIn(0f, 1f)
                                                    val slideOffset = totalHeightPx * progress
                                                    val hideOffset = totalHeightPx * (1 - navBarHeightPx / NavigationBarHeight.toPx())
                                                    slideOffset + hideOffset
                                                }
                                            }
                                    )

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .align(Alignment.BottomCenter)
                                            .height(bottomInsetDp)
                                            // Use graphicsLayer for background color changes
                                            .graphicsLayer {
                                                val progress = playerBottomSheetState.progress
                                                // A frosted bar already covers the system inset; an opaque strip would hide it
                                                val frostedInset = barsHazeState != null && (shouldShowNavigationBar || showBottomBlur)
                                                alpha = if (progress > 0f || (useNewMiniPlayerDesign && !shouldShowNavigationBar) || floatingNav || frostedInset) 0f else 1f
                                            }
                                            .background(baseBg)
                                    )
                                }
                            } else {
                                if (currentRoute != "wrapped" && currentRoute != "update") {
                                    BottomSheetPlayer(
                                        state = playerBottomSheetState,
                                        navController = navController,
                                        pureBlack = pureBlack
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter)
                                        .height(bottomInsetDp)
                                        // Use graphicsLayer for background color changes
                                        .graphicsLayer {
                                            val progress = playerBottomSheetState.progress
                                            alpha = if (progress > 0f || (useNewMiniPlayerDesign && !shouldShowNavigationBar)) 0f else 1f
                                        }
                                        .background(baseBg)
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (hasTopGradient) {
                                    Modifier
                                        .background(pageBg)
                                        .drawBehind {
                                            drawRect(
                                                Brush.verticalGradient(
                                                    0f to gradientTop.copy(alpha = 0.30f),
                                                    0.42f to gradientMid.copy(alpha = 0.14f),
                                                    1f to Color.Transparent,
                                                    endY = 430.dp.toPx()
                                                )
                                            )
                                        }
                                } else Modifier
                            )
                            .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection)
                    ) {
                        Row(Modifier.fillMaxSize()) {
                            val onRailItemClick: (Screens, Boolean) -> Unit = remember(navController, coroutineScope, topAppBarScrollBehavior, playerBottomSheetState) {
                                { screen: Screens, isSelected: Boolean ->
                                    if (playerBottomSheetState.isExpanded) {
                                        playerBottomSheetState.collapseSoft()
                                    }

                                    if (isSelected) {
                                        navController.currentBackStackEntry?.savedStateHandle?.set("scrollToTop", true)
                                        // La lista vuelve arriba sola, así que la barra queda limpia
                                        topAppBarScrollBehavior.state.contentOffset = 0f
                                        coroutineScope.launch {
                                            topAppBarScrollBehavior.state.resetHeightOffset()
                                        }
                                    } else {
                                        navController.navigate(screen.route) {
                                            popUpTo(navController.graph.startDestinationId) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                }
                            }

                            val onRailSearchLongClick: () -> Unit = remember(navController) {
                                {
                                    navController.navigate("recognition") {
                                        launchSingleTop = true
                                    }
                                }
                            }

                            if (showRail && currentRoute != "wrapped" && currentRoute != "update") {
                                AppNavigationRail(
                                    navigationItems = navigationItems,
                                    currentRoute = currentRoute,
                                    onItemClick = onRailItemClick,
                                    pureBlack = pureBlack,
                                    slimNav = slimNav,
                                    onSearchLongClick = onRailSearchLongClick
                                )
                            }
                            Box(Modifier.weight(1f).let { if (navHazeState != null) it.hazeSource(navHazeState) else it }) {
                                // NavHost with animations (Material 3 Expressive style)
                                NavHost(
                                    navController = navController,
                                    startDestination = when (tabOpenedFromShortcut ?: defaultOpenTab) {
                                        NavigationTab.HOME -> Screens.Home
                                        NavigationTab.LIBRARY -> Screens.Library
                                        NavigationTab.LOCAL -> Screens.Local
                                        else -> Screens.Home
                                    }.route,
                                    // Enter Transition - smoother with smaller offset and longer duration
                                    enterTransition = {
                                        val currentRouteIndex = navigationItems.indexOfFirst {
                                            it.route == targetState.destination.route
                                        }
                                        val previousRouteIndex = navigationItems.indexOfFirst {
                                            it.route == initialState.destination.route
                                        }

                                        if (currentRouteIndex == -1 || currentRouteIndex > previousRouteIndex)
                                            slideInHorizontally(tween(200)) { it / 8 } + fadeIn(tween(200))
                                        else
                                            slideInHorizontally(tween(200)) { -it / 8 } + fadeIn(tween(200))
                                    },
                                    // Exit Transition - smoother with smaller offset and longer duration
                                    exitTransition = {
                                        val currentRouteIndex = navigationItems.indexOfFirst {
                                            it.route == initialState.destination.route
                                        }
                                        val targetRouteIndex = navigationItems.indexOfFirst {
                                            it.route == targetState.destination.route
                                        }

                                        if (targetRouteIndex == -1 || targetRouteIndex > currentRouteIndex)
                                            slideOutHorizontally(tween(200)) { -it / 8 } + fadeOut(tween(200))
                                        else
                                            slideOutHorizontally(tween(200)) { it / 8 } + fadeOut(tween(200))
                                    },
                                    // Pop Enter Transition - smoother with smaller offset and longer duration
                                    popEnterTransition = {
                                        val currentRouteIndex = navigationItems.indexOfFirst {
                                            it.route == targetState.destination.route
                                        }
                                        val previousRouteIndex = navigationItems.indexOfFirst {
                                            it.route == initialState.destination.route
                                        }

                                        if (previousRouteIndex != -1 && previousRouteIndex < currentRouteIndex)
                                            slideInHorizontally(tween(200)) { it / 8 } + fadeIn(tween(200))
                                        else
                                            slideInHorizontally(tween(200)) { -it / 8 } + fadeIn(tween(200))
                                    },
                                    // Pop Exit Transition - smoother with smaller offset and longer duration
                                    popExitTransition = {
                                        val currentRouteIndex = navigationItems.indexOfFirst {
                                            it.route == initialState.destination.route
                                        }
                                        val targetRouteIndex = navigationItems.indexOfFirst {
                                            it.route == targetState.destination.route
                                        }

                                        if (currentRouteIndex != -1 && currentRouteIndex < targetRouteIndex)
                                            slideOutHorizontally(tween(200)) { -it / 8 } + fadeOut(tween(200))
                                        else
                                            slideOutHorizontally(tween(200)) { it / 8 } + fadeOut(tween(200))
                                    },
                                    modifier = Modifier.nestedScroll(topAppBarScrollBehavior.nestedScrollConnection)
                                ) {
                                    navigationBuilder(
                                        navController = navController,
                                        scrollBehavior = topAppBarScrollBehavior,
                                        activity = this@MainActivity,
                                        snackbarHostState = snackbarHostState,
                                        homeViewModel = homeViewModel
                                    )
                                }
                            }
                        }
                    }

                    BottomSheetMenu(
                        state = LocalMenuState.current,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )

                    BottomSheetPage(
                        state = LocalBottomSheetPageState.current,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )



                    sharedSong?.let { song ->
                        playerConnection?.let {
                            Dialog(
                                onDismissRequest = { sharedSong = null },
                                properties = DialogProperties(usePlatformDefaultWidth = false),
                            ) {
                                Surface(
                                    modifier = Modifier.padding(24.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    color = AlertDialogDefaults.containerColor,
                                    tonalElevation = AlertDialogDefaults.TonalElevation,
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        YouTubeSongMenu(
                                            song = song,
                                            navController = navController,
                                            onDismiss = { sharedSong = null },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun handleDeepLinkIntent(intent: Intent, navController: NavHostController) {
        val uri = intent.data ?: intent.extras?.getString(Intent.EXTRA_TEXT)?.toUri() ?: return
        intent.data = null
        intent.removeExtra(Intent.EXTRA_TEXT)
        val coroutineScope = lifecycle.coroutineScope

        val listenCode = uri.getQueryParameter("code")
            ?: uri.getQueryParameter("room")
            ?: uri.pathSegments.getOrNull(1)
        val isListenLink = uri.pathSegments.firstOrNull() == "listen" || uri.host?.equals("listen", ignoreCase = true) == true
        if (!listenCode.isNullOrBlank() && isListenLink) {
            val username = dataStore.get(ListenTogetherUsernameKey, "").ifBlank { "Guest" }
            listenTogetherManager.joinRoom(listenCode, username)
            return
        }

        when (val path = uri.pathSegments.firstOrNull()) {
            "playlist" -> uri.getQueryParameter("list")?.let { playlistId ->
                if (playlistId.startsWith("OLAK5uy_")) {
                    coroutineScope.launch(Dispatchers.IO) {
                        YouTube.albumSongs(playlistId).onSuccess { songs ->
                            songs.firstOrNull()?.album?.id?.let { browseId ->
                                withContext(Dispatchers.Main) {
                                    navController.navigate("album/$browseId")
                                }
                            }
                        }.onFailure { reportException(it) }
                    }
                } else {
                    navController.navigate("online_playlist/$playlistId")
                }
            }

            "browse" -> uri.lastPathSegment?.let { browseId ->
                navController.navigate("album/$browseId")
            }

            "channel", "c" -> uri.lastPathSegment?.let { artistId ->
                navController.navigate("artist/$artistId")
            }

            "search" -> {
                uri.getQueryParameter("q")?.let {
                    navController.navigate("search/${URLEncoder.encode(it, "UTF-8")}")
                }
            }

            else -> {
                val videoId = when {
                    path == "watch" -> uri.getQueryParameter("v")
                    uri.host == "youtu.be" -> uri.pathSegments.firstOrNull()
                    else -> null
                }

                val playlistId = uri.getQueryParameter("list")

                if (videoId != null) {
                    coroutineScope.launch(Dispatchers.IO) {
                        YouTube.queue(listOf(videoId), playlistId).onSuccess { queue ->
                            withContext(Dispatchers.Main) {
                                playerConnection?.playQueue(
                                    YouTubeQueue(
                                        WatchEndpoint(videoId = queue.firstOrNull()?.id, playlistId = playlistId),
                                        queue.firstOrNull()?.toMediaMetadata()
                                    )
                                )
                            }
                        }.onFailure {
                            reportException(it)
                        }
                    }
                } else if (playlistId != null) {
                    coroutineScope.launch(Dispatchers.IO) {
                        YouTube.queue(null, playlistId).onSuccess { queue ->
                            val firstItem = queue.firstOrNull()
                            withContext(Dispatchers.Main) {
                                playerConnection?.playQueue(
                                    YouTubeQueue(
                                        WatchEndpoint(videoId = firstItem?.id, playlistId = playlistId),
                                        firstItem?.toMediaMetadata()
                                    )
                                )
                            }
                        }.onFailure {
                            reportException(it)
                        }
                    }
                }
            }
        }
    }

    @SuppressLint("ObsoleteSdkInt")
    private fun setSystemBarAppearance(isDark: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView.rootView).apply {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            window.statusBarColor = (if (isDark) Color.Transparent else Color.Black.copy(alpha = 0.2f)).toArgb()
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            window.navigationBarColor = (if (isDark) Color.Transparent else Color.Black.copy(alpha = 0.2f)).toArgb()
        }
    }
}

val LocalDatabase = staticCompositionLocalOf<MusicDatabase> { error("No database provided") }
val LocalPlayerConnection = staticCompositionLocalOf<PlayerConnection?> { error("No PlayerConnection provided") }
val LocalPlayerAwareWindowInsets = compositionLocalOf<WindowInsets> { error("No WindowInsets provided") }
val LocalDownloadUtil = staticCompositionLocalOf<DownloadUtil> { error("No DownloadUtil provided") }
val LocalSyncUtils = staticCompositionLocalOf<SyncUtils> { error("No SyncUtils provided") }
val LocalListenTogetherManager = staticCompositionLocalOf<com.gracie.music.listentogether.ListenTogetherManager?> { null }
val LocalIsPlayerExpanded = compositionLocalOf { false }
