package com.gracie.music.ui.screens.playlist

import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import com.gracie.music.ui.component.RefreshLine
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.gracie.music.ui.menu.SelectionSongMenu
import com.gracie.music.ui.menu.SongsExportDialog
import androidx.activity.compose.BackHandler
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.net.toUri
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import com.gracie.music.LocalDownloadUtil
import com.gracie.music.constants.SongSortDescendingKey
import com.gracie.music.constants.SongSortType
import com.gracie.music.constants.SongSortTypeKey
import com.gracie.music.playback.ExoDownloadService
import com.gracie.music.ui.component.DefaultDialog
import com.gracie.music.ui.component.SortHeader
import com.gracie.music.ui.player.rememberIsListenTogetherGuest
import com.gracie.music.utils.makeTimeString
import com.gracie.music.utils.rememberEnumPreference
import com.gracie.music.utils.rememberPreference
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.gracie.music.LocalPlayerAwareWindowInsets
import com.gracie.music.LocalPlayerConnection
import com.gracie.music.R
import com.gracie.music.db.entities.Song
import com.gracie.music.extensions.toMediaItem
import com.gracie.music.playback.queues.ListQueue
import com.gracie.music.ui.component.IconButton
import com.gracie.music.ui.component.LocalMenuState
import com.gracie.music.ui.component.SongListItem
import com.gracie.music.ui.menu.SongMenu
import com.gracie.music.ui.utils.backToMain
import com.gracie.music.utils.listItemShape
import com.gracie.music.viewmodels.AutoPlaylistViewModel
import com.gracie.music.viewmodels.CachePlaylistViewModel
import com.gracie.music.viewmodels.TopPlaylistViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoPlaylistScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: AutoPlaylistViewModel = hiltViewModel(),
) {
    val songs by viewModel.songs.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    SongListScreen(
        title = stringResource(
            if (viewModel.playlist == "downloaded") R.string.downloaded_songs else R.string.liked_songs
        ),
        isRefreshing = isRefreshing,
        // Solo "Me gusta" se puede actualizar desde la cuenta
        onRefresh = if (viewModel.playlist == "downloaded") null else viewModel::refresh,
        songs = songs,
        navController = navController,
        scrollBehavior = scrollBehavior,
        sortable = true,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopPlaylistScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: TopPlaylistViewModel = hiltViewModel(),
) {
    val songs by viewModel.songs.collectAsState()
    SongListScreen(
        title = stringResource(R.string.my_top) + " ${viewModel.top}",
        songs = songs,
        navController = navController,
        scrollBehavior = scrollBehavior,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CachePlaylistScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: CachePlaylistViewModel = hiltViewModel(),
) {
    val songs by viewModel.songs.collectAsState()
    SongListScreen(
        title = stringResource(R.string.cached_playlist),
        songs = songs,
        navController = navController,
        scrollBehavior = scrollBehavior,
        isFromCache = true,
    )
}

/** Lista de canciones con búsqueda, orden, descargas y cola; la usan las 3 pantallas. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun SongListScreen(
    title: String,
    songs: List<Song>?,
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    isFromCache: Boolean = false,
    sortable: Boolean = false,
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val menuState = LocalMenuState.current
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val downloads by LocalDownloadUtil.current.downloads.collectAsState()
    val isGuest = rememberIsListenTogetherGuest()

    val (sortType, onSortTypeChange) = rememberEnumPreference(SongSortTypeKey, SongSortType.CREATE_DATE)
    val (sortDescending, onSortDescendingChange) = rememberPreference(SongSortDescendingKey, true)

    var isSearching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var showRemoveDownloadDialog by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val closeSearch = {
        isSearching = false
        query = ""
    }
    BackHandler(enabled = isSearching, onBack = closeSearch)
    LaunchedEffect(isSearching) {
        if (isSearching) focusRequester.requestFocus()
    }

    var showExportDialog by rememberSaveable { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    var inSelectMode by rememberSaveable { mutableStateOf(false) }
    val selection = rememberSaveable(
        saver = listSaver<MutableList<String>, String>(
            save = { it.toList() },
            restore = { it.toMutableStateList() },
        )
    ) { mutableStateListOf() }
    val selectedIds = selection.toHashSet()
    val exitSelection = {
        inSelectMode = false
        selection.clear()
    }
    // Va después del de la búsqueda: "atrás" cierra primero la selección
    BackHandler(enabled = inSelectMode, onBack = exitSelection)
    // Si una canción sale de la lista, deja de estar seleccionada
    LaunchedEffect(songs) {
        val current = songs ?: return@LaunchedEffect
        val ids = current.mapTo(HashSet()) { it.id }
        selection.removeAll { it !in ids }
        if (current.isEmpty()) inSelectMode = false
    }

    // Lo que se ve: todo, o solo lo que coincide con la búsqueda (título o artista)
    val visibleSongs = remember(songs, query) {
        val text = query.trim()
        if (text.isEmpty()) {
            songs.orEmpty()
        } else {
            songs.orEmpty().filter { song ->
                song.song.title.contains(text, ignoreCase = true) ||
                    song.artists.any { it.name.contains(text, ignoreCase = true) }
            }
        }
    }

    if (showRemoveDownloadDialog) {
        DefaultDialog(
            onDismiss = { showRemoveDownloadDialog = false },
            content = {
                Text(
                    text = stringResource(R.string.remove_download_playlist_confirm, title),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
            },
            buttons = {
                TextButton(onClick = { showRemoveDownloadDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
                TextButton(
                    onClick = {
                        showRemoveDownloadDialog = false
                        songs.orEmpty().forEach {
                            DownloadService.sendRemoveDownload(context, ExoDownloadService::class.java, it.id, false)
                        }
                    },
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        )
    }

    if (showExportDialog) {
        SongsExportDialog(
            name = title,
            songs = songs.orEmpty(),
            onDismiss = { showExportDialog = false },
        )
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                if (inSelectMode) {
                    Text(pluralStringResource(R.plurals.n_selected, selection.size, selection.size))
                } else if (isSearching) {
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(stringResource(R.string.search)) },
                        singleLine = true,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    )
                } else {
                    Text(title)
                }
            },
            navigationIcon = {
                IconButton(
                    onClick = {
                        when {
                            inSelectMode -> exitSelection()
                            isSearching -> closeSearch()
                            else -> navController.navigateUp()
                        }
                    },
                    onLongClick = { if (!isSearching && !inSelectMode) navController.backToMain() },
                ) {
                    Icon(
                        painterResource(if (inSelectMode) R.drawable.close else R.drawable.arrow_back),
                        contentDescription = null,
                    )
                }
            },
            actions = {
                if (inSelectMode) {
                    // Marca o desmarca todo lo que se ve (respeta la búsqueda)
                    val allSelected = visibleSongs.isNotEmpty() && visibleSongs.all { it.id in selectedIds }
                    Checkbox(
                        checked = allSelected,
                        onCheckedChange = {
                            val visibleIds = visibleSongs.map { it.id }
                            if (allSelected) {
                                selection.removeAll(visibleIds.toSet())
                            } else {
                                selection.addAll(visibleIds.filterNot { it in selectedIds })
                            }
                        },
                    )
                    IconButton(
                        enabled = selection.isNotEmpty(),
                        onClick = {
                            val chosen = songs.orEmpty().filter { it.id in selectedIds }
                            menuState.show {
                                SelectionSongMenu(
                                    songSelection = chosen,
                                    onDismiss = menuState::dismiss,
                                    clearAction = exitSelection,
                                )
                            }
                        },
                        onLongClick = {},
                    ) {
                        Icon(painterResource(R.drawable.more_vert), contentDescription = null)
                    }
                } else if (!isSearching) {
                    IconButton(onClick = { isSearching = true }, onLongClick = {}) {
                        Icon(painterResource(R.drawable.search), contentDescription = stringResource(R.string.search))
                    }
                    if (!songs.isNullOrEmpty()) {
                        IconButton(onClick = { showExportDialog = true }, onLongClick = {}) {
                            Icon(
                                painterResource(R.drawable.share),
                                contentDescription = stringResource(R.string.export_playlist),
                            )
                        }
                    }
                }
            },
            scrollBehavior = scrollBehavior,
        )
        val content: @Composable BoxScope.() -> Unit = {
            when {
                songs == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                // Desplazable para poder deslizar y actualizar aunque esté vacía
                songs.isEmpty() -> Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = stringResource(R.string.playlist_is_empty),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                else -> LazyColumn(
                    contentPadding = LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom).asPaddingValues(),
                    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                ) {
                    item(key = "header") {
                        val seconds = visibleSongs.sumOf { it.song.duration.coerceAtLeast(0).toLong() }
                        val allDownloaded = songs.all { downloads[it.id]?.state == Download.STATE_COMPLETED }
                        val isDownloading = songs.any {
                            val state = downloads[it.id]?.state
                            state == Download.STATE_QUEUED || state == Download.STATE_DOWNLOADING
                        }

                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = pluralStringResource(R.plurals.n_song, visibleSongs.size, visibleSongs.size) +
                                    if (seconds > 0) " • ${makeTimeString(seconds * 1000L)}" else "",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        playerConnection.playQueue(
                                            ListQueue(title = title, items = visibleSongs.map { it.toMediaItem() })
                                        )
                                    },
                                    enabled = !isGuest && visibleSongs.isNotEmpty(),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(painterResource(R.drawable.play), contentDescription = null)
                                    Text(stringResource(R.string.play), modifier = Modifier.padding(start = 8.dp))
                                }
                                FilledTonalButton(
                                    onClick = {
                                        playerConnection.playQueue(
                                            ListQueue(title = title, items = visibleSongs.shuffled().map { it.toMediaItem() })
                                        )
                                    },
                                    enabled = !isGuest && visibleSongs.isNotEmpty(),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(painterResource(R.drawable.shuffle), contentDescription = null)
                                    Text(stringResource(R.string.shuffle), modifier = Modifier.padding(start = 8.dp))
                                }
                            }
                            // Descargas y cola actúan sobre la lista completa, no sobre la búsqueda
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        when {
                                            allDownloaded -> showRemoveDownloadDialog = true
                                            isDownloading -> songs.forEach {
                                                if (downloads[it.id]?.state != Download.STATE_COMPLETED) {
                                                    DownloadService.sendRemoveDownload(context, ExoDownloadService::class.java, it.id, false)
                                                }
                                            }
                                            else -> songs.forEach { song ->
                                                if (downloads[song.id]?.state != Download.STATE_COMPLETED) {
                                                    val request = DownloadRequest.Builder(song.id, song.id.toUri())
                                                        .setCustomCacheKey(song.id)
                                                        .setData(song.song.title.toByteArray())
                                                        .build()
                                                    DownloadService.sendAddDownload(context, ExoDownloadService::class.java, request, false)
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        painterResource(if (allDownloaded) R.drawable.offline else R.drawable.download),
                                        contentDescription = null,
                                    )
                                    Text(
                                        text = stringResource(
                                            when {
                                                allDownloaded -> R.string.remove_download
                                                isDownloading -> R.string.downloading
                                                else -> R.string.action_download
                                            }
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(start = 8.dp),
                                    )
                                }
                                OutlinedButton(
                                    onClick = { playerConnection.addToQueue(songs.map { it.toMediaItem() }) },
                                    enabled = !isGuest,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(painterResource(R.drawable.queue_music), contentDescription = null)
                                    Text(
                                        text = stringResource(R.string.add_to_queue),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(start = 8.dp),
                                    )
                                }
                            }
                            if (sortable) {
                                SortHeader(
                                    sortType = sortType,
                                    sortDescending = sortDescending,
                                    onSortTypeChange = onSortTypeChange,
                                    onSortDescendingChange = onSortDescendingChange,
                                    sortTypeText = { type ->
                                        when (type) {
                                            SongSortType.CREATE_DATE -> R.string.sort_by_create_date
                                            SongSortType.NAME -> R.string.sort_by_name
                                            SongSortType.ARTIST -> R.string.sort_by_artist
                                            SongSortType.PLAY_TIME -> R.string.sort_by_play_time
                                        }
                                    },
                                )
                            }
                        }
                    }
                    itemsIndexed(items = visibleSongs, key = { _, song -> song.id }) { index, song ->
                        val onCheckedChange: (Boolean) -> Unit = { checked ->
                            if (!checked) {
                                selection.remove(song.id)
                            } else if (song.id !in selection) {
                                selection.add(song.id)
                            }
                        }
                        SongListItem(
                            song = song,
                            isActive = song.id == mediaMetadata?.id,
                            isPlaying = isPlaying,
                            showInLibraryIcon = true,
                            shape = listItemShape(index = index, count = visibleSongs.size),
                            trailingContent = {
                                if (inSelectMode) {
                                    Checkbox(
                                        checked = song.id in selectedIds,
                                        onCheckedChange = onCheckedChange,
                                    )
                                } else {
                                    IconButton(
                                        onClick = {
                                            menuState.show {
                                                SongMenu(
                                                    originalSong = song,
                                                    navController = navController,
                                                    onDismiss = menuState::dismiss,
                                                    isFromCache = isFromCache,
                                                )
                                            }
                                        },
                                        onLongClick = {},
                                    ) {
                                        Icon(painterResource(R.drawable.more_vert), contentDescription = null)
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {
                                        if (inSelectMode) {
                                            onCheckedChange(song.id !in selectedIds)
                                        } else if (song.id == mediaMetadata?.id) {
                                            playerConnection.togglePlayPause()
                                        } else {
                                            playerConnection.playQueue(
                                                ListQueue(
                                                    title = title,
                                                    items = visibleSongs.map { it.toMediaItem() },
                                                    startIndex = index,
                                                )
                                            )
                                        }
                                    },
                                    onLongClick = {
                                        if (!inSelectMode) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            inSelectMode = true
                                            onCheckedChange(true)
                                        }
                                    },
                                ),
                        )
                    }
                }
            }
        }
        val contentModifier = Modifier.weight(1f).fillMaxWidth()
        if (onRefresh != null) {
            val pullState = rememberPullToRefreshState()
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                state = pullState,
                indicator = {
                    RefreshLine(
                        state = pullState,
                        isRefreshing = isRefreshing,
                        modifier = Modifier.align(Alignment.TopCenter),
                        background = MaterialTheme.colorScheme.surface,
                    )
                },
                modifier = contentModifier,
                content = content,
            )
        } else {
            Box(modifier = contentModifier, content = content)
        }
    }
}
