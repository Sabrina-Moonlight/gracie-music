/**
 * vivimusic Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.music.vivi.ui.screens.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import kotlinx.coroutines.delay
import coil3.compose.AsyncImage
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.music.vivi.LocalPlayerAwareWindowInsets
import com.music.vivi.LocalPlayerConnection
import com.music.vivi.R
import com.music.vivi.constants.CONTENT_TYPE_HEADER
import com.music.vivi.constants.CONTENT_TYPE_PLAYLIST
import com.music.vivi.constants.GridItemSize
import com.music.vivi.constants.GridItemsSizeKey
import com.music.vivi.constants.GridThumbnailHeight
import com.music.vivi.constants.MixSortDescendingKey
import com.music.vivi.constants.MixSortType
import com.music.vivi.constants.MixSortTypeKey
import com.music.vivi.constants.PlaylistGridViewKey
import com.music.vivi.constants.LibraryMixFilterKey
import com.music.vivi.constants.LibraryMixIsGridViewKey
import com.music.vivi.constants.ShowCommentButtonKey
import com.music.vivi.constants.YtmSyncKey
import com.music.vivi.db.entities.Album
import com.music.vivi.db.entities.Artist
import com.music.vivi.db.entities.Playlist
import com.music.vivi.extensions.reversed
import com.music.vivi.ui.component.LibraryAlbumGridItem
import com.music.vivi.ui.component.LibraryArtistGridItem
import com.music.vivi.ui.component.LibraryPlaylistGridItem
import com.music.vivi.ui.component.LibraryAlbumListItem
import com.music.vivi.ui.component.LibraryArtistListItem
import com.music.vivi.ui.component.LibraryCategoryRow
import com.music.vivi.ui.component.CreatePlaylistDialog
import com.music.vivi.ui.component.LibraryPlaylistListItem
import com.music.vivi.ui.component.LibraryQuickAccess
import com.music.vivi.ui.component.PlaylistListItem
import com.music.vivi.ui.component.LibrarySearchBar
import com.music.vivi.ui.component.LocalMenuState
import com.music.vivi.ui.component.PlaylistGridItem
import com.music.vivi.ui.menu.ImportLinkDialog
import com.music.vivi.utils.rememberEnumPreference
import com.music.vivi.utils.rememberPreference
import com.music.vivi.viewmodels.LibraryMixViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.ui.platform.LocalContext
import androidx.activity.ComponentActivity

enum class LibraryFilterType { ALL, ARTIST, ALBUM, PLAYLIST }

@OptIn(
    ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class
)
@Composable
fun LibraryMixScreen(
    navController: NavController,
) {
    // El ViewModel vive en la Activity: MainActivity lo crea al abrir la app y así la librería ya está cargada.
    val viewModel: LibraryMixViewModel = hiltViewModel(LocalContext.current as ComponentActivity)
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()

    val (sortType, onSortTypeChange) = rememberEnumPreference(
        MixSortTypeKey,
        MixSortType.CREATE_DATE,
        readInitialSync = true
    )
    val (sortDescending, onSortDescendingChange) = rememberPreference(MixSortDescendingKey, true, readInitialSync = true)
    val gridItemSize by rememberEnumPreference(GridItemsSizeKey, GridItemSize.BIG, readInitialSync = true)

    val (ytmSync) = rememberPreference(YtmSyncKey, true)

    val filteredItems by viewModel.filteredUiItems.collectAsState()

    var activeFilter by rememberEnumPreference(LibraryMixFilterKey, LibraryFilterType.ALL, readInitialSync = true)
    
    val finalFilteredItems = remember(filteredItems, activeFilter) {
        when (activeFilter) {
            LibraryFilterType.ALL -> filteredItems
            LibraryFilterType.ARTIST -> filteredItems.filterIsInstance<Artist>()
            LibraryFilterType.ALBUM -> filteredItems.filterIsInstance<Album>()
            LibraryFilterType.PLAYLIST -> filteredItems.filterIsInstance<Playlist>()
        }
    }

    val isGridView = rememberPreference(LibraryMixIsGridViewKey, true, readInitialSync = true)
    
    var isSearchActive by rememberSaveable { mutableStateOf(false) }
    val searchQuery by viewModel.searchQuery.collectAsState()

    val totalListItems = (if (!isGridView.value) finalFilteredItems.size else 0)
    val getShapeForIndex: (Int) -> Shape = { index ->
        val size = totalListItems
        when {
            size == 1 -> RoundedCornerShape(12.dp)
            size == 0 -> RoundedCornerShape(0.dp)
            index == 0 -> RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 2.dp, bottomEnd = 2.dp)
            index == size - 1 -> RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp, bottomStart = 12.dp, bottomEnd = 12.dp)
            else -> RoundedCornerShape(2.dp)
        }
    }

    val coroutineScope = rememberCoroutineScope()

    var showCreatePlaylist by rememberSaveable { mutableStateOf(false) }
    if (showCreatePlaylist) {
        CreatePlaylistDialog(onDismiss = { showCreatePlaylist = false })
    }

    var showImportLink by rememberSaveable { mutableStateOf(false) }
    if (showImportLink) {
        ImportLinkDialog(
            onDismiss = { showImportLink = false },
            onOpenPlaylist = { navController.navigate("local_playlist/$it") },
        )
    }

    val lazyListState = rememberLazyListState()
    val lazyGridState = rememberLazyGridState()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val scrollToTop =
        backStackEntry?.savedStateHandle?.getStateFlow("scrollToTop", false)?.collectAsState()

    LaunchedEffect(scrollToTop?.value) {
        if (scrollToTop?.value == true) {
            lazyGridState.animateScrollToItem(0)
            backStackEntry?.savedStateHandle?.set("scrollToTop", false)
        }
    }

    LaunchedEffect(Unit) {
         if (ytmSync) {
             withContext(Dispatchers.IO) {
                 viewModel.syncAllLibrary()
             }
         }
    }

    // Periodic auto-sync every 5 minutes while screen is open
    LaunchedEffect(ytmSync) {
        if (ytmSync) {
            while (true) {
                delay(60 * 1000L) // 1 minute
                viewModel.forceRefresh()
            }
        }
    }

    val isSyncing by viewModel.isSyncing.collectAsState()
    val pullRefreshState = rememberPullToRefreshState()

    PullToRefreshBox(
        isRefreshing = isSyncing,
        onRefresh = { viewModel.forceRefresh() },
        state = pullRefreshState,
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = pullRefreshState,
                isRefreshing = isSyncing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateTopPadding())
            )
        },
        modifier = Modifier.fillMaxSize(),
    ) {
                LazyVerticalGrid(
                    state = lazyGridState,
                    columns = if (isGridView.value) {
                         GridCells.Adaptive(
                            minSize = GridThumbnailHeight + if (gridItemSize == GridItemSize.BIG) 24.dp else (-24).dp,
                         )
                    } else {
                         GridCells.Fixed(1)
                    },
                    contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
                ) {
                    /*item(
                        key = "filter",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = CONTENT_TYPE_HEADER,
                    ) {
                        filterContent()
                    }*/

                    /*item(
                        key = "header",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = CONTENT_TYPE_HEADER,
                    ) {
                        headerContent()
                    }*/
                        item(
                            key = "search_bar",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = CONTENT_TYPE_HEADER,
                        ) {
                            LibrarySearchBar(
                                query = searchQuery,
                                onQueryChange = { viewModel.searchQuery.value = it },
                                isSearchActive = isSearchActive,
                                onSearchActiveChange = { isSearchActive = it },
                                isGridView = isGridView.value,
                                onToggleViewChange = { isGridView.value = !isGridView.value },
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                sortContent = {
                                    com.music.vivi.ui.component.SortDropdownMenu(
                                        sortType = sortType,
                                        sortDescending = sortDescending,
                                        onSortTypeChange = onSortTypeChange,
                                        onSortDescendingChange = onSortDescendingChange,
                                        sortTypeText = { t ->
                                            when (t) {
                                                MixSortType.CREATE_DATE -> R.string.sort_by_create_date
                                                MixSortType.LAST_UPDATED -> R.string.sort_by_last_updated
                                                MixSortType.NAME -> R.string.sort_by_name
                                                MixSortType.SONG_COUNT -> R.string.sort_by_song_count
                                            }
                                        }
                                    )
                                }
                            )
                        }

                        item(
                            key = "filter_chips",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = CONTENT_TYPE_HEADER,
                        ) {
                            androidx.compose.foundation.lazy.LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                            ) {
                                items(LibraryFilterType.entries.toTypedArray()) { filterType ->
                                    androidx.compose.material3.FilterChip(
                                        selected = activeFilter == filterType,
                                        onClick = { activeFilter = filterType },
                                        label = {
                                            androidx.compose.material3.Text(
                                                text = when (filterType) {
                                                    LibraryFilterType.ALL -> stringResource(R.string.all) 
                                                    LibraryFilterType.ARTIST -> stringResource(R.string.artists)
                                                    LibraryFilterType.ALBUM -> stringResource(R.string.albums)
                                                    LibraryFilterType.PLAYLIST -> stringResource(R.string.playlists)
                                                }
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    
                    item(
                        key = "library_actions",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = CONTENT_TYPE_HEADER,
                    ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            ) {
                                androidx.compose.material3.AssistChip(
                                    onClick = { showCreatePlaylist = true },
                                    label = { androidx.compose.material3.Text(stringResource(R.string.create_playlist)) },
                                    leadingIcon = {
                                        androidx.compose.material3.Icon(
                                            painter = painterResource(R.drawable.add),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                )
                                androidx.compose.material3.AssistChip(
                                    onClick = { showImportLink = true },
                                    label = { androidx.compose.material3.Text(stringResource(R.string.import_link_chip)) },
                                    leadingIcon = {
                                        androidx.compose.material3.Icon(
                                            painter = painterResource(R.drawable.link),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                )
                            }
                    }

                    // Accesos rápidos: solo en "Todo" y "Playlists", y sin búsqueda activa.
                    if (searchQuery.isEmpty() &&
                        (activeFilter == LibraryFilterType.ALL || activeFilter == LibraryFilterType.PLAYLIST)
                    ) {
                        item(
                            key = "quick_access",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = CONTENT_TYPE_HEADER,
                        ) {
                            LibraryQuickAccess(navController)
                        }
                    }

                    // En "Todo" con cuadrícula, cada categoría va en su propia fila.
                    val showRows = activeFilter == LibraryFilterType.ALL && searchQuery.isEmpty() && isGridView.value
                    if (showRows) {
                        val rowWidth = GridThumbnailHeight + if (gridItemSize == GridItemSize.BIG) 24.dp else (-24).dp
                        val artists = finalFilteredItems.filterIsInstance<Artist>()
                        val albums = finalFilteredItems.filterIsInstance<Album>()
                        val playlists = finalFilteredItems.filterIsInstance<Playlist>()

                        if (playlists.isNotEmpty()) {
                            item(key = "row_playlists", span = { GridItemSpan(maxLineSpan) }) {
                                LibraryCategoryRow(
                                    title = R.string.playlists,
                                    items = playlists,
                                    itemWidth = rowWidth,
                                    key = { it.id },
                                    onSeeAll = { activeFilter = LibraryFilterType.PLAYLIST },
                                ) { playlist ->
                                    LibraryPlaylistGridItem(
                                        playlist = playlist,
                                        navController = navController,
                                        menuState = menuState,
                                        coroutineScope = coroutineScope,
                                    )
                                }
                            }
                        }
                        if (albums.isNotEmpty()) {
                            item(key = "row_albums", span = { GridItemSpan(maxLineSpan) }) {
                                LibraryCategoryRow(
                                    title = R.string.albums,
                                    items = albums,
                                    itemWidth = rowWidth,
                                    key = { it.id },
                                    onSeeAll = { activeFilter = LibraryFilterType.ALBUM },
                                ) { album ->
                                    LibraryAlbumGridItem(
                                        navController = navController,
                                        menuState = menuState,
                                        coroutineScope = coroutineScope,
                                        album = album,
                                        isActive = album.id == mediaMetadata?.album?.id,
                                        isPlaying = isPlaying,
                                    )
                                }
                            }
                        }
                        if (artists.isNotEmpty()) {
                            item(key = "row_artists", span = { GridItemSpan(maxLineSpan) }) {
                                LibraryCategoryRow(
                                    title = R.string.artists,
                                    items = artists,
                                    itemWidth = rowWidth,
                                    key = { it.id },
                                    onSeeAll = { activeFilter = LibraryFilterType.ARTIST },
                                ) { artist ->
                                    LibraryArtistGridItem(
                                        navController = navController,
                                        menuState = menuState,
                                        coroutineScope = coroutineScope,
                                        artist = artist,
                                    )
                                }
                            }
                        }
                    }

                    itemsIndexed(
                        items = if (showRows) emptyList() else finalFilteredItems,
                        key = { _, item ->
                            when (item) {
                                is Playlist -> item.id
                                is Album -> item.id
                                is Artist -> item.id
                                else -> item.hashCode()
                            }
                        }
                    ) { index, item ->
                        val modifier = Modifier.animateItem().fillMaxWidth()
                        val dynamicShape = getShapeForIndex(index)
                        when (item) {
                            is Playlist -> {
                                if (isGridView.value) {
                                    LibraryPlaylistGridItem(
                                        playlist = item,
                                        navController = navController,
                                        menuState = menuState,
                                        coroutineScope = coroutineScope,
                                        modifier = modifier
                                    )
                                } else {
                                    LibraryPlaylistListItem(
                                        playlist = item,
                                        navController = navController,
                                        menuState = menuState,
                                        coroutineScope = coroutineScope,
                                        shape = dynamicShape,
                                        modifier = modifier
                                    )
                                }
                            }
                            is Album -> {
                                if (isGridView.value) {
                                    LibraryAlbumGridItem(
                                        navController = navController,
                                        menuState = menuState,
                                        coroutineScope = coroutineScope,
                                        album = item,
                                        isActive = item.id == mediaMetadata?.album?.id,
                                        isPlaying = isPlaying,
                                        modifier = modifier
                                    )
                                } else {
                                    LibraryAlbumListItem(
                                        navController = navController,
                                        menuState = menuState,
                                        album = item,
                                        isActive = item.id == mediaMetadata?.album?.id,
                                        isPlaying = isPlaying,
                                        shape = dynamicShape,
                                        modifier = modifier
                                    )
                                }
                            }
                            is Artist -> {
                                if (isGridView.value) {
                                    LibraryArtistGridItem(
                                        navController = navController,
                                        menuState = menuState,
                                        coroutineScope = coroutineScope,
                                        artist = item,
                                        modifier = modifier
                                    )
                                } else {
                                    LibraryArtistListItem(
                                        navController = navController,
                                        menuState = menuState,
                                        coroutineScope = coroutineScope,
                                        artist = item,
                                        shape = dynamicShape,
                                        modifier = modifier
                                    )
                                }
                            }
                        }
                    }
                }
    }
}
