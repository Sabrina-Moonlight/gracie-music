/**
 * vivimusic Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.music.vivi.ui.screens.library

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.music.vivi.R
import com.music.vivi.constants.HideExplicitKey
import com.music.vivi.constants.HideVideoSongsKey
import com.music.vivi.constants.SongFilter
import com.music.vivi.constants.SongFilterKey
import com.music.vivi.constants.SongSortDescendingKey
import com.music.vivi.constants.SongSortType
import com.music.vivi.constants.SongSortTypeKey
import com.music.vivi.db.MusicDatabase
import com.music.vivi.db.entities.Song
import com.music.vivi.extensions.filterExplicit
import com.music.vivi.extensions.filterVideoSongs
import com.music.vivi.extensions.toEnum
import com.music.vivi.extensions.toMediaItem
import com.music.vivi.playback.PlayerConnection
import com.music.vivi.playback.queues.ListQueue
import com.music.vivi.ui.component.MenuState
import com.music.vivi.ui.component.SongListItem
import com.music.vivi.ui.menu.SongMenu
import com.music.vivi.utils.SyncUtils
import com.music.vivi.utils.dataStore
import com.music.vivi.utils.listItemShape
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class LibrarySongsViewModel
@Inject
constructor(
    @ApplicationContext context: Context,
    database: MusicDatabase,
    private val syncUtils: SyncUtils,
) : ViewModel() {
    private data class Options(
        val filter: SongFilter,
        val sortType: SongSortType,
        val descending: Boolean,
        val hideExplicit: Boolean,
        val hideVideos: Boolean,
    )

    val songs =
        context.dataStore.data
            .map {
                Options(
                    it[SongFilterKey].toEnum(SongFilter.LIKED),
                    it[SongSortTypeKey].toEnum(SongSortType.CREATE_DATE),
                    it[SongSortDescendingKey] ?: true,
                    it[HideExplicitKey] ?: false,
                    it[HideVideoSongsKey] ?: false,
                )
            }.distinctUntilChanged()
            .flatMapLatest { options ->
                when (options.filter) {
                    SongFilter.LIKED -> database.likedSongs(options.sortType, options.descending)
                    SongFilter.LIBRARY -> database.songs(options.sortType, options.descending)
                    SongFilter.DOWNLOADED -> database.downloadedSongs(options.sortType, options.descending)
                }.map { it.filterExplicit(options.hideExplicit).filterVideoSongs(options.hideVideos) }
            }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    fun sync(filter: SongFilter) {
        when (filter) {
            SongFilter.LIKED -> syncUtils.syncLikedSongs()
            SongFilter.LIBRARY -> syncUtils.syncLibrarySongs()
            SongFilter.DOWNLOADED -> Unit
        }
    }
}

/** "Songs" filter of the library: sub-filters, song count, shuffle and the songs themselves. */
fun LazyGridScope.librarySongs(
    songs: List<Song>,
    filter: SongFilter,
    onFilterChange: (SongFilter) -> Unit,
    navController: NavController,
    menuState: MenuState,
    playerConnection: PlayerConnection,
    activeSongId: String?,
    isPlaying: Boolean,
    isGuest: Boolean,
    queueTitle: String,
) {
    item(key = "song_filters", span = { GridItemSpan(maxLineSpan) }) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            SongFilter.entries.forEach { entry ->
                FilterChip(
                    selected = filter == entry,
                    onClick = { onFilterChange(entry) },
                    label = {
                        Text(
                            stringResource(
                                when (entry) {
                                    SongFilter.LIKED -> R.string.filter_liked
                                    SongFilter.LIBRARY -> R.string.filter_library
                                    SongFilter.DOWNLOADED -> R.string.filter_downloaded
                                }
                            )
                        )
                    },
                )
            }
        }
    }

    item(key = "song_count", span = { GridItemSpan(maxLineSpan) }) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            Text(
                text = pluralStringResource(R.plurals.n_song, songs.size, songs.size),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.secondary,
            )
            Spacer(Modifier.weight(1f))
            IconButton(
                enabled = !isGuest && songs.isNotEmpty(),
                onClick = {
                    playerConnection.playQueue(
                        ListQueue(title = queueTitle, items = songs.shuffled().map { it.toMediaItem() })
                    )
                },
            ) {
                Icon(painterResource(R.drawable.shuffle), contentDescription = stringResource(R.string.shuffle))
            }
        }
    }

    itemsIndexed(
        items = songs,
        key = { _, song -> "song_" + song.id },
        span = { _, _ -> GridItemSpan(maxLineSpan) },
    ) { index, song ->
        SongListItem(
            song = song,
            showInLibraryIcon = true,
            isActive = song.id == activeSongId,
            isPlaying = isPlaying,
            showDownloadIcon = filter != SongFilter.DOWNLOADED,
            shape = listItemShape(index, songs.size),
            trailingContent = {
                IconButton(
                    onClick = {
                        menuState.show {
                            SongMenu(
                                originalSong = song,
                                navController = navController,
                                onDismiss = menuState::dismiss,
                            )
                        }
                    },
                ) {
                    Icon(painterResource(R.drawable.more_vert), contentDescription = null)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !isGuest) {
                    if (song.id == activeSongId) {
                        playerConnection.togglePlayPause()
                    } else {
                        playerConnection.playQueue(
                            ListQueue(title = queueTitle, items = songs.map { it.toMediaItem() }, startIndex = index)
                        )
                    }
                }
                .animateItem(),
        )
    }
}
