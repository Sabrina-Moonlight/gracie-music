/**
 * Gracie Music
 * Filas de Artistas, Álbumes y Listas de la biblioteca (diseño de Gracie Music).
 * Licensed under GPL-3.0 | See git history for contributors
 */
package com.gracie.music.ui.screens.library

import com.gracie.music.ui.component.shimmer.ShimmerHost
import com.gracie.music.ui.component.shimmer.GridItemPlaceHolder
import com.gracie.music.constants.ThumbnailCornerRadius
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.gracie.music.R
import com.gracie.music.constants.CONTENT_TYPE_HEADER
import com.gracie.music.db.entities.Album
import com.gracie.music.db.entities.Artist
import com.gracie.music.db.entities.Playlist
import com.gracie.music.ui.component.LibraryAlbumGridItem
import com.gracie.music.ui.component.LibraryArtistGridItem
import com.gracie.music.ui.component.LibraryPlaylistGridItem
import com.gracie.music.ui.component.MenuState
import kotlinx.coroutines.CoroutineScope

private fun libraryKey(item: Any): Any =
    when (item) {
        is Artist -> item.id
        is Album -> item.id
        is Playlist -> item.id
        else -> item.hashCode()
    }

fun LazyGridScope.librarySections(
    items: List<Any>,
    itemWidth: Dp,
    sortKey: Any,
    isSorting: Boolean,
    navController: NavController,
    menuState: MenuState,
    coroutineScope: CoroutineScope,
    activeAlbumId: String?,
    isPlaying: Boolean,
    onOpen: (LibraryFilterType) -> Unit,
) {
    listOf(
        Triple(LibraryFilterType.ARTIST, R.string.artists, items.filterIsInstance<Artist>()),
        Triple(LibraryFilterType.ALBUM, R.string.albums, items.filterIsInstance<Album>()),
        Triple(LibraryFilterType.PLAYLIST, R.string.playlists, items.filterIsInstance<Playlist>()),
    ).forEach { (filter, title, sectionItems) ->
        if (sectionItems.isEmpty()) return@forEach

        item(
            key = "${filter.name}_header",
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
                    text = stringResource(title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { onOpen(filter) }
                        .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                ) {
                    Text(
                        text = sectionItems.size.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_forward),
                            contentDescription = stringResource(title),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }

        item(
            key = "${filter.name}_row",
            span = { GridItemSpan(maxLineSpan) },
        ) {
            if (isSorting) {
                // Carga breve mientras la fila se reordena.
                ShimmerHost {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                        repeat(minOf(3, sectionItems.size)) {
                            GridItemPlaceHolder(
                                thumbnailShape = if (filter == LibraryFilterType.ARTIST) {
                                    CircleShape
                                } else {
                                    RoundedCornerShape(ThumbnailCornerRadius)
                                },
                                modifier = Modifier.width(itemWidth),
                            )
                        }
                    }
                }
            } else {
                val rowState = rememberLazyListState()
                // La fila vuelve al principio si cambia el orden o el primer elemento,
                // pero conserva la posición al volver de otra pantalla.
                val start = "$sortKey|${libraryKey(sectionItems.first())}"
                var lastStart by rememberSaveable { mutableStateOf(start) }
                LaunchedEffect(start) {
                    if (start != lastStart) {
                        rowState.scrollToItem(0)
                        lastStart = start
                    }
                }
                LazyRow(
                    state = rowState,
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(items = sectionItems, key = { libraryKey(it) }) { item ->
                        val modifier = Modifier.width(itemWidth)
                        when (item) {
                            is Artist -> LibraryArtistGridItem(
                                navController = navController,
                                menuState = menuState,
                                coroutineScope = coroutineScope,
                                artist = item,
                                modifier = modifier,
                            )
                            is Album -> LibraryAlbumGridItem(
                                navController = navController,
                                menuState = menuState,
                                coroutineScope = coroutineScope,
                                album = item,
                                isActive = item.id == activeAlbumId,
                                isPlaying = isPlaying,
                                modifier = modifier,
                            )
                            is Playlist -> LibraryPlaylistGridItem(
                                navController = navController,
                                menuState = menuState,
                                coroutineScope = coroutineScope,
                                playlist = item,
                                modifier = modifier,
                            )
                            else -> Unit
                        }
                    }
                }
            }
        }
    }
}
