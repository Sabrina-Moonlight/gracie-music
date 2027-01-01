/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.ui.screens.library

import com.gracie.music.ui.component.RefreshLine
import androidx.compose.material3.Text
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.pluralStringResource
import com.gracie.music.ui.player.rememberIsListenTogetherGuest
import com.gracie.music.constants.SongSortDescendingKey
import com.gracie.music.constants.SongSortTypeKey
import com.gracie.music.constants.SongSortType
import com.gracie.music.constants.SongFilterKey
import com.gracie.music.constants.SongFilter
import com.gracie.music.constants.AlbumFilter
import com.gracie.music.constants.AlbumFilterKey
import com.gracie.music.constants.ArtistFilter
import com.gracie.music.constants.ArtistFilterKey
import com.gracie.music.constants.PlaylistSortType
import com.gracie.music.constants.AlbumSortType
import com.gracie.music.constants.ArtistSortType
import com.gracie.music.constants.PlaylistSortDescendingKey
import com.gracie.music.constants.PlaylistSortTypeKey
import com.gracie.music.constants.AlbumSortDescendingKey
import com.gracie.music.constants.AlbumSortTypeKey
import com.gracie.music.constants.ArtistSortDescendingKey
import com.gracie.music.constants.ArtistSortTypeKey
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
import kotlinx.coroutines.isActive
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
import com.gracie.music.ui.screens.Screens
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.material3.TopAppBarScrollBehavior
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
import com.gracie.music.LocalPlayerAwareWindowInsets
import com.gracie.music.LocalPlayerConnection
import com.gracie.music.R
import com.gracie.music.constants.CONTENT_TYPE_HEADER
import com.gracie.music.constants.CONTENT_TYPE_PLAYLIST
import com.gracie.music.constants.GridItemSize
import com.gracie.music.constants.GridItemsSizeKey
import com.gracie.music.constants.GridThumbnailHeight
import com.gracie.music.constants.MixSortDescendingKey
import com.gracie.music.constants.MixSortType
import com.gracie.music.constants.MixSortTypeKey
import com.gracie.music.constants.PlaylistGridViewKey
import com.gracie.music.constants.LibraryMixFilterKey
import com.gracie.music.constants.LibraryMixIsGridViewKey
import com.gracie.music.constants.ShowCommentButtonKey
import com.gracie.music.constants.YtmSyncKey
import com.gracie.music.db.entities.Album
import com.gracie.music.db.entities.Artist
import com.gracie.music.db.entities.Playlist
import com.gracie.music.extensions.reversed
import com.gracie.music.ui.component.LibraryAlbumGridItem
import com.gracie.music.ui.component.LibraryArtistGridItem
import com.gracie.music.ui.component.LibraryPlaylistGridItem
import com.gracie.music.ui.component.LibraryAlbumListItem
import com.gracie.music.ui.component.LibraryArtistListItem
import com.gracie.music.ui.component.LibraryPlaylistListItem
import com.gracie.music.ui.component.PlaylistListItem
import com.gracie.music.ui.component.LibrarySearchBar
import com.gracie.music.ui.component.LocalMenuState
import com.gracie.music.ui.component.PlaylistGridItem
import com.gracie.music.utils.rememberEnumPreference
import com.gracie.music.utils.rememberPreference
import com.gracie.music.viewmodels.LibraryMixViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.ui.platform.LocalContext
import androidx.activity.ComponentActivity

enum class LibraryFilterType { ALL, SONG, ARTIST, ALBUM, PLAYLIST }

@OptIn(
    ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalFoundationApi::class
)
@Composable
fun LibraryMixScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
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
    
    val (artistSortType, onArtistSortTypeChange) = rememberEnumPreference(ArtistSortTypeKey, ArtistSortType.CREATE_DATE, readInitialSync = true)
    val (artistSortDescending, onArtistSortDescendingChange) = rememberPreference(ArtistSortDescendingKey, true, readInitialSync = true)
    val (albumSortType, onAlbumSortTypeChange) = rememberEnumPreference(AlbumSortTypeKey, AlbumSortType.CREATE_DATE, readInitialSync = true)
    val (albumSortDescending, onAlbumSortDescendingChange) = rememberPreference(AlbumSortDescendingKey, true, readInitialSync = true)
    val (playlistSortType, onPlaylistSortTypeChange) = rememberEnumPreference(PlaylistSortTypeKey, PlaylistSortType.CREATE_DATE, readInitialSync = true)
    val (playlistSortDescending, onPlaylistSortDescendingChange) = rememberPreference(PlaylistSortDescendingKey, true, readInitialSync = true)

    val sortedArtists by viewModel.sortedArtists.collectAsState()
    val sortedAlbums by viewModel.sortedAlbums.collectAsState()
    val sortedPlaylists by viewModel.sortedPlaylists.collectAsState()

    val (artistFilter, onArtistFilterChange) = rememberEnumPreference(ArtistFilterKey, ArtistFilter.LIKED, readInitialSync = true)
    val (albumFilter, onAlbumFilterChange) = rememberEnumPreference(AlbumFilterKey, AlbumFilter.LIKED, readInitialSync = true)

    val songsViewModel: LibrarySongsViewModel = hiltViewModel()
    val (songFilter, onSongFilterChange) = rememberEnumPreference(SongFilterKey, SongFilter.LIKED, readInitialSync = true)
    val (songSortType, onSongSortTypeChange) = rememberEnumPreference(SongSortTypeKey, SongSortType.CREATE_DATE, readInitialSync = true)
    val (songSortDescending, onSongSortDescendingChange) = rememberPreference(SongSortDescendingKey, true, readInitialSync = true)
    val allSongs by songsViewModel.songs.collectAsState()
    val isGuest = rememberIsListenTogetherGuest()
    val allSongsTitle = stringResource(R.string.queue_all_songs)

    LaunchedEffect(activeFilter, songFilter) {
        if (ytmSync && activeFilter == LibraryFilterType.SONG) songsViewModel.sync(songFilter)
    }

    val finalFilteredItems: List<Any> = remember(filteredItems, activeFilter, artistFilter, albumFilter, sortedArtists, sortedAlbums, sortedPlaylists) {
        when (activeFilter) {
            LibraryFilterType.ALL -> filteredItems
            LibraryFilterType.SONG -> emptyList()
            LibraryFilterType.ARTIST -> sortedArtists?.distinctBy { it.id } ?: if (artistFilter == ArtistFilter.LIKED) filteredItems.filterIsInstance<Artist>() else emptyList()
            LibraryFilterType.ALBUM -> sortedAlbums?.distinctBy { it.id } ?: if (albumFilter == AlbumFilter.LIKED) filteredItems.filterIsInstance<Album>() else emptyList()
            LibraryFilterType.PLAYLIST -> sortedPlaylists?.distinctBy { it.id } ?: filteredItems.filterIsInstance<Playlist>()
        }
    }

    val isGridView = rememberPreference(LibraryMixIsGridViewKey, true, readInitialSync = true)
    
    var isSearchActive by rememberSaveable { mutableStateOf(false) }
    val searchQuery by viewModel.searchQuery.collectAsState()

    val showQuickAccess = hasLibraryQuickAccess()
    val showPlaylistActions =
        activeFilter == LibraryFilterType.ALL || activeFilter == LibraryFilterType.PLAYLIST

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

    // En "Todo", en cuadrícula y sin buscar, la biblioteca se muestra por filas.
    val showSections =
        activeFilter == LibraryFilterType.ALL && isGridView.value && searchQuery.isEmpty()
    val sectionItemWidth =
        GridThumbnailHeight + if (gridItemSize == GridItemSize.BIG) 24.dp else (-24).dp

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

    // La barra de arriba sigue la posición real de la lista: sube junto con ella y solo vuelve
    // al llegar arriba. Así nunca queda encima del contenido ni pinta una franja sobre él.
    val isLibraryCurrent by rememberUpdatedState(backStackEntry?.destination?.route == Screens.Library.route)
    LaunchedEffect(scrollBehavior, lazyGridState) {
        val bar = scrollBehavior.state
        snapshotFlow {
            val items = lazyGridState.layoutInfo.visibleItemsInfo
            val limit = bar.heightOffsetLimit
            if (!isLibraryCurrent || items.isEmpty() || limit == -Float.MAX_VALUE) {
                null
            } else {
                // Si el primer elemento ya no se ve, la lista bajó más que la altura de la barra
                val first = items.firstOrNull { it.index == 0 }
                val target = if (first == null) limit else first.offset.y.toFloat().coerceIn(limit, 0f)
                Triple(target, bar.heightOffset, bar.contentOffset)
            }
        }.collect { values ->
            if (values != null) {
                bar.heightOffset = values.first
                bar.contentOffset = 0f
            }
        }
    }

    LaunchedEffect(Unit) {
         if (ytmSync) {
             withContext(Dispatchers.IO) {
                 viewModel.syncAllLibrary()
             }
         }
    }

    // Sincronización periódica suave mientras la biblioteca está abierta.
    // Antes: forceSyncAll cada 1 min (muy pesado). Ahora: tryAutoSync cada 5 min (respeta cooldown).
    LaunchedEffect(ytmSync) {
        if (ytmSync) {
            while (isActive) {
                delay(5 * 60 * 1000L)
                viewModel.syncAllLibrary()
            }
        }
    }

    val isSyncing by viewModel.isSyncing.collectAsState()
    val pullRefreshState = rememberPullToRefreshState()

    var isSorting by remember { mutableStateOf(false) }
    LaunchedEffect(isSorting) {
        if (isSorting) {
            delay(750L)
            isSorting = false
        }
    }

    PullToRefreshBox(
        isRefreshing = isSyncing,
        onRefresh = { viewModel.forceRefresh() },
        state = pullRefreshState,
        indicator = {},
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
                            key = "filter_chips",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = CONTENT_TYPE_HEADER,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                val entries = LibraryFilterType.entries
                                entries.forEachIndexed { index, filterType ->
                                    val selected = activeFilter == filterType
                                    val chipShape = when {
                                        selected -> CircleShape
                                        index == 0 -> RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp, topEnd = 6.dp, bottomEnd = 6.dp)
                                        index == entries.lastIndex -> RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 24.dp, bottomEnd = 24.dp)
                                        else -> RoundedCornerShape(6.dp)
                                    }
                                    val label = stringResource(
                                        when (filterType) {
                                            LibraryFilterType.ALL -> R.string.all
                                            LibraryFilterType.SONG -> R.string.songs
                                            LibraryFilterType.ARTIST -> R.string.artists
                                            LibraryFilterType.ALBUM -> R.string.albums
                                            LibraryFilterType.PLAYLIST -> R.string.playlists
                                        }
                                    )
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            // Las palabras largas reciben más ancho para no cortarse
                                            .weight(label.length + 3f)
                                            .height(38.dp)
                                            .clip(chipShape)
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.primaryContainer
                                                else MaterialTheme.colorScheme.surfaceContainerHigh
                                            )
                                            .clickable { activeFilter = filterType }
                                            .padding(horizontal = 4.dp)
                                    ) {
                                        androidx.compose.material3.Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        item(
                            key = "sync_progress",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = CONTENT_TYPE_HEADER,
                        ) {
                            RefreshLine(state = pullRefreshState, isRefreshing = isSyncing)
                        }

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
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                sortContent = {
                                    when (activeFilter) {
                                        LibraryFilterType.ALL -> com.gracie.music.ui.component.SortDropdownMenu(
                                            sortType = sortType,
                                            sortDescending = sortDescending,
                                            onSortTypeChange = {
                                                if (showSections) isSorting = true
                                                onSortTypeChange(it)
                                            },
                                            onSortDescendingChange = {
                                                if (showSections) isSorting = true
                                                onSortDescendingChange(it)
                                            },
                                            sortTypeText = { t ->
                                                when (t) {
                                                    MixSortType.CREATE_DATE -> R.string.sort_by_create_date
                                                    MixSortType.LAST_UPDATED -> R.string.sort_by_last_updated
                                                    MixSortType.NAME -> R.string.sort_by_name
                                                    MixSortType.SONG_COUNT -> R.string.sort_by_song_count
                                                }
                                            }
                                        )
                                        LibraryFilterType.SONG -> com.gracie.music.ui.component.SortDropdownMenu(
                                            sortType = songSortType,
                                            sortDescending = songSortDescending,
                                            onSortTypeChange = onSongSortTypeChange,
                                            onSortDescendingChange = onSongSortDescendingChange,
                                            sortTypeText = { t ->
                                                when (t) {
                                                    SongSortType.CREATE_DATE -> R.string.sort_by_create_date
                                                    SongSortType.NAME -> R.string.sort_by_name
                                                    SongSortType.ARTIST -> R.string.sort_by_artist
                                                    SongSortType.PLAY_TIME -> R.string.sort_by_play_time
                                                }
                                            }
                                        )
                                        LibraryFilterType.ARTIST -> com.gracie.music.ui.component.SortDropdownMenu(
                                            sortType = artistSortType,
                                            sortDescending = artistSortDescending,
                                            onSortTypeChange = onArtistSortTypeChange,
                                            onSortDescendingChange = onArtistSortDescendingChange,
                                            sortTypeText = { t ->
                                                when (t) {
                                                    ArtistSortType.CREATE_DATE -> R.string.sort_by_create_date
                                                    ArtistSortType.NAME -> R.string.sort_by_name
                                                    ArtistSortType.SONG_COUNT -> R.string.sort_by_song_count
                                                    ArtistSortType.PLAY_TIME -> R.string.sort_by_play_time
                                                }
                                            }
                                        )
                                        LibraryFilterType.ALBUM -> com.gracie.music.ui.component.SortDropdownMenu(
                                            sortType = albumSortType,
                                            sortDescending = albumSortDescending,
                                            onSortTypeChange = onAlbumSortTypeChange,
                                            onSortDescendingChange = onAlbumSortDescendingChange,
                                            sortTypeText = { t ->
                                                when (t) {
                                                    AlbumSortType.CREATE_DATE -> R.string.sort_by_create_date
                                                    AlbumSortType.NAME -> R.string.sort_by_name
                                                    AlbumSortType.ARTIST -> R.string.sort_by_artist
                                                    AlbumSortType.YEAR -> R.string.sort_by_year
                                                    AlbumSortType.SONG_COUNT -> R.string.sort_by_song_count
                                                    AlbumSortType.LENGTH -> R.string.sort_by_length
                                                    AlbumSortType.PLAY_TIME -> R.string.sort_by_play_time
                                                }
                                            }
                                        )
                                        LibraryFilterType.PLAYLIST -> com.gracie.music.ui.component.SortDropdownMenu(
                                            sortType = playlistSortType,
                                            sortDescending = playlistSortDescending,
                                            onSortTypeChange = onPlaylistSortTypeChange,
                                            onSortDescendingChange = onPlaylistSortDescendingChange,
                                            sortTypeText = { t ->
                                                when (t) {
                                                    PlaylistSortType.CREATE_DATE -> R.string.sort_by_create_date
                                                    PlaylistSortType.NAME -> R.string.sort_by_name
                                                    PlaylistSortType.SONG_COUNT -> R.string.sort_by_song_count
                                                    PlaylistSortType.LAST_UPDATED -> R.string.sort_by_last_updated
                                                }
                                            }
                                        )
                                    }
                                }
                            )
                        }

                    if (showQuickAccess && activeFilter == LibraryFilterType.ALL) {
                        item(
                            key = "quick_access_group",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = CONTENT_TYPE_HEADER,
                        ) {
                            LibraryQuickAccess(navController)
                        }
                    }

                    if (activeFilter == LibraryFilterType.SONG) {
                        val query = searchQuery.trim()
                        librarySongs(
                            songs = if (query.isEmpty()) allSongs else allSongs.filter { song ->
                                song.song.title.contains(query, ignoreCase = true) ||
                                    song.artists.any { it.name.contains(query, ignoreCase = true) }
                            },
                            filter = songFilter,
                            onFilterChange = onSongFilterChange,
                            navController = navController,
                            menuState = menuState,
                            playerConnection = playerConnection,
                            activeSongId = mediaMetadata?.id,
                            isPlaying = isPlaying,
                            isGuest = isGuest,
                            queueTitle = allSongsTitle,
                        )
                    }

                    when (activeFilter) {
                        LibraryFilterType.ARTIST -> librarySubFilters(
                            options = ArtistFilter.entries,
                            selected = artistFilter,
                            onSelect = onArtistFilterChange,
                            label = { if (it == ArtistFilter.LIKED) R.string.filter_liked else R.string.filter_library },
                            countPlural = R.plurals.n_artist,
                            count = finalFilteredItems.size,
                        )
                        LibraryFilterType.ALBUM -> librarySubFilters(
                            options = AlbumFilter.entries,
                            selected = albumFilter,
                            onSelect = onAlbumFilterChange,
                            label = { if (it == AlbumFilter.LIKED) R.string.filter_liked else R.string.filter_library },
                            countPlural = R.plurals.n_album,
                            count = finalFilteredItems.size,
                        )
                        else -> Unit
                    }

                    if (showSections) {
                        librarySections(
                            items = finalFilteredItems,
                            itemWidth = sectionItemWidth,
                            sortKey = sortType to sortDescending,
                            isSorting = isSorting,
                            navController = navController,
                            menuState = menuState,
                            coroutineScope = coroutineScope,
                            activeAlbumId = mediaMetadata?.album?.id,
                            isPlaying = isPlaying,
                            onOpen = { activeFilter = it },
                        )
                    }

                    // Artistas y Álbumes ya muestran la cantidad junto a sus subfiltros.
                    val showCollectionHeader = !showSections && finalFilteredItems.isNotEmpty() &&
                        (activeFilter == LibraryFilterType.ALL || activeFilter == LibraryFilterType.PLAYLIST)
                    if (showCollectionHeader) {
                        item(
                            key = "collection_header",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = CONTENT_TYPE_HEADER,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.collection).uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = 0.8.sp,
                                )
                                Text(
                                    text = pluralStringResource(R.plurals.n_item, finalFilteredItems.size, finalFilteredItems.size),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    itemsIndexed(
                        items = if (showSections) emptyList() else finalFilteredItems,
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

                    // Espacio para que el botón flotante no tape el último elemento.
                    if (showPlaylistActions) {
                        item(key = "actions_space", span = { GridItemSpan(maxLineSpan) }) {
                            Spacer(Modifier.height(88.dp))
                        }
                    }
                }
        if (showPlaylistActions) {
            LibraryPlaylistActions(navController)
        }
    }
}
