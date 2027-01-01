/**
 * Gracie Music
 * Acceso rápido del Inicio: lo fijado y sugerencias (diseño de Gracie Music).
 * Licensed under GPL-3.0 | See git history for contributors
 */
package com.gracie.music.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.models.YTItem
import com.gracie.music.LocalDatabase
import com.gracie.music.LocalPlayerConnection
import com.gracie.music.R
import com.gracie.music.db.entities.Album
import com.gracie.music.db.entities.Artist
import com.gracie.music.db.entities.LocalItem
import com.gracie.music.db.entities.Song
import com.gracie.music.extensions.toMediaItem
import com.gracie.music.models.toMediaMetadata
import com.gracie.music.playback.queues.ListQueue
import com.gracie.music.playback.queues.YouTubeQueue
import com.gracie.music.ui.component.ItemThumbnail
import com.gracie.music.ui.component.LocalMenuState
import com.gracie.music.ui.component.NavigationTitle
import com.gracie.music.ui.component.RandomizeGridItem
import com.gracie.music.ui.menu.PlaylistMenu
import com.gracie.music.ui.menu.SongMenu
import com.gracie.music.ui.menu.YouTubeAlbumMenu
import com.gracie.music.ui.menu.YouTubeArtistMenu
import com.gracie.music.ui.menu.YouTubePlaylistMenu
import com.gracie.music.ui.menu.YouTubeSongMenu
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.music.innertube.models.Artist as YTArtist

private const val SPEED_DIAL_SIZE = 27

private fun LocalItem.toSpeedDialItem(): YTItem? =
    when (this) {
        is Song -> SongItem(
            id = id,
            title = title,
            artists = artists.map { YTArtist(name = it.name, id = it.id) },
            thumbnail = thumbnailUrl ?: "",
            explicit = song.explicit,
        )
        is Album -> AlbumItem(
            browseId = id,
            playlistId = album.playlistId ?: "",
            title = title,
            artists = artists.map { YTArtist(name = it.name, id = it.id) },
            year = album.year,
            thumbnail = thumbnailUrl ?: "",
        )
        is Artist -> ArtistItem(
            id = id,
            title = title,
            thumbnail = thumbnailUrl,
            shuffleEndpoint = null,
            radioEndpoint = null,
        )
        else -> null
    }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SpeedDialSection(
    availableWidth: Dp,
    keepListening: List<LocalItem>?,
    quickPicks: List<Song>?,
    navController: NavController,
    modifier: Modifier = Modifier,
) {
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val pinnedFlow = remember { database.speedDialDao.getAll() }
    val pinned by pinnedFlow.collectAsState(initial = emptyList())

    // Primero lo fijado; se completa con "Seguir escuchando" y "Selecciones rápidas".
    val items = remember(pinned, keepListening, quickPicks) {
        (pinned.map { it.toYTItem() } +
            keepListening.orEmpty().mapNotNull { it.toSpeedDialItem() } +
            quickPicks.orEmpty().mapNotNull { it.toSpeedDialItem() })
            .distinctBy { it.id }
            .take(maxOf(SPEED_DIAL_SIZE, pinned.size))
    }
    if (items.isEmpty()) return

    var isRandomizing by remember { mutableStateOf(false) }

    fun open(item: YTItem) {
        when (item) {
            is SongItem -> scope.launch {
                val local = database.song(item.id).first()
                if (local?.song?.isLocal == true) {
                    playerConnection.playQueue(ListQueue(title = item.title, items = listOf(local.toMediaItem())))
                } else {
                    playerConnection.playQueue(
                        YouTubeQueue(
                            item.endpoint ?: WatchEndpoint(videoId = item.id),
                            item.toMediaMetadata(),
                        )
                    )
                }
            }
            is AlbumItem -> navController.navigate("album/${item.id}")
            is ArtistItem -> navController.navigate("artist/${item.id}")
            is PlaylistItem -> {
                val isLocal = pinned.any { it.id == item.id && it.type == "LOCAL_PLAYLIST" }
                navController.navigate(if (isLocal) "local_playlist/${item.id}" else "online_playlist/${item.id}")
            }
        }
    }

    fun showMenu(item: YTItem) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            val localSong = if (item is SongItem) database.song(item.id).first() else null
            val localPlaylist = if (item is PlaylistItem) database.playlist(item.id).first() else null
            menuState.show {
                when (item) {
                    is SongItem -> if (localSong?.song?.isLocal == true) {
                        SongMenu(originalSong = localSong, navController = navController, onDismiss = menuState::dismiss)
                    } else {
                        YouTubeSongMenu(song = item, navController = navController, onDismiss = menuState::dismiss)
                    }
                    is AlbumItem -> YouTubeAlbumMenu(
                        albumItem = item,
                        navController = navController,
                        onDismiss = menuState::dismiss,
                    )
                    is ArtistItem -> YouTubeArtistMenu(artist = item, onDismiss = menuState::dismiss)
                    is PlaylistItem -> if (localPlaylist != null) {
                        PlaylistMenu(playlist = localPlaylist, coroutineScope = scope, onDismiss = menuState::dismiss)
                    } else {
                        YouTubePlaylistMenu(playlist = item, coroutineScope = scope, onDismiss = menuState::dismiss)
                    }
                }
            }
        }
    }

    val columns = ((availableWidth - 24.dp) / 160.dp).toInt().coerceAtLeast(3)
    val rows = if (columns >= 6) 1 else if (columns >= 4) 2 else 3
    val perPage = columns * rows
    val tile = (availableWidth - 24.dp) / columns
    // El botón al azar ocupa la última casilla de la primera página (o la última, si hay pocas fichas).
    val randomSlot = minOf(perPage - 1, items.size)
    val pageCount = (items.size + 1 + perPage - 1) / perPage
    val pagerState = rememberPagerState(pageCount = { pageCount })

    Column(modifier = modifier.fillMaxWidth()) {
        NavigationTitle(title = stringResource(R.string.speed_dial))

        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 12.dp),
            pageSpacing = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(tile * rows),
        ) { page ->
            Column(modifier = Modifier.fillMaxSize()) {
                for (row in 0 until rows) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (column in 0 until columns) {
                            val slot = page * perPage + row * columns + column
                            val item = items.getOrNull(if (slot < randomSlot) slot else slot - 1)
                            if (slot == randomSlot) {
                                Box(Modifier.size(tile).padding(4.dp)) {
                                    RandomizeGridItem(
                                        isLoading = isRandomizing,
                                        onClick = {
                                            if (!isRandomizing) {
                                                isRandomizing = true
                                                scope.launch {
                                                    delay(1000)
                                                    isRandomizing = false
                                                    open(items.random())
                                                }
                                            }
                                        },
                                    )
                                }
                            } else if (item != null) {
                                SpeedDialTile(
                                    item = item,
                                    isPinned = pinned.any { it.id == item.id },
                                    isActive = item.id == mediaMetadata?.id || item.id == mediaMetadata?.album?.id,
                                    isPlaying = isPlaying,
                                    modifier = Modifier
                                        .size(tile)
                                        .padding(4.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .combinedClickable(
                                            onClick = { open(item) },
                                            onLongClick = { showMenu(item) },
                                        ),
                                )
                            } else {
                                Spacer(Modifier.width(tile))
                            }
                        }
                    }
                }
            }
        }

        if (pageCount > 1) {
            Row(
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 2.dp),
            ) {
                repeat(pageCount) { page ->
                    val isCurrent = pagerState.currentPage == page
                    Box(
                        Modifier
                            .padding(horizontal = 3.dp)
                            .size(width = if (isCurrent) 14.dp else 6.dp, height = 6.dp)
                            .clip(CircleShape)
                            .background(
                                if (isCurrent) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                }
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeedDialTile(
    item: YTItem,
    isPinned: Boolean,
    isActive: Boolean,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.aspectRatio(1f)) {
        ItemThumbnail(
            thumbnailUrl = item.thumbnail,
            isActive = isActive,
            isPlaying = isPlaying,
            shape = if (item is ArtistItem) CircleShape else RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxSize(),
        )
        // Sombra abajo para que el título se lea sobre cualquier portada.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.5f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.75f),
                    )
                )
        )
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 8.dp, vertical = 7.dp),
        )
        if (isPinned) {
            Icon(
                painter = painterResource(R.drawable.ic_push_pin),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.36f), CircleShape)
                    .padding(4.dp)
                    .size(13.dp),
            )
        }
    }
}
