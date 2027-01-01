/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.gracie.music.ui.screens.library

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
import com.gracie.music.R
import com.gracie.music.constants.HideExplicitKey
import com.gracie.music.constants.HideVideoSongsKey
import com.gracie.music.constants.SongFilter
import com.gracie.music.constants.SongFilterKey
import com.gracie.music.constants.SongSortDescendingKey
import com.gracie.music.constants.SongSortType
import com.gracie.music.constants.SongSortTypeKey
import com.gracie.music.db.MusicDatabase
import com.gracie.music.db.entities.Song
import com.gracie.music.extensions.filterExplicit
import com.gracie.music.extensions.filterVideoSongs
import com.gracie.music.extensions.toEnum
import com.gracie.music.extensions.toMediaItem
import com.gracie.music.playback.PlayerConnection
import com.gracie.music.playback.queues.ListQueue
import com.gracie.music.ui.component.MenuState
import com.gracie.music.ui.component.SongListItem
import com.gracie.music.ui.menu.SongMenu
import com.gracie.music.utils.SyncUtils
import com.gracie.music.utils.dataStore
import com.gracie.music.utils.listItemShape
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
