/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */
package com.gracie.music.viewmodels

import com.gracie.music.constants.PlaylistSortDescendingKey
import com.gracie.music.constants.PlaylistSortTypeKey
import com.gracie.music.constants.AlbumSortDescendingKey
import com.gracie.music.constants.AlbumSortTypeKey
import com.gracie.music.constants.ArtistSortDescendingKey
import com.gracie.music.constants.ArtistSortTypeKey
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gracie.music.constants.AlbumFilter
import com.gracie.music.constants.AlbumFilterKey
import com.gracie.music.constants.ArtistFilter
import com.gracie.music.constants.ArtistFilterKey
import com.gracie.music.constants.AlbumSortType
import com.gracie.music.constants.ArtistSortType
import com.gracie.music.constants.HideExplicitKey
import com.gracie.music.constants.MixSortDescendingKey
import com.gracie.music.constants.MixSortType
import com.gracie.music.constants.MixSortTypeKey
import com.gracie.music.constants.PlaylistSortType
import com.gracie.music.db.MusicDatabase
import com.gracie.music.db.entities.Album
import com.gracie.music.db.entities.Artist
import com.gracie.music.db.entities.Playlist
import com.gracie.music.extensions.toEnum
import com.gracie.music.constants.PinnedLibraryItemsKey
import com.gracie.music.utils.SyncUtils
import com.gracie.music.utils.dataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.Collator
import java.time.Duration
import java.time.LocalDateTime
import java.util.Locale
import javax.inject.Inject
import com.music.innertube.YouTube
import kotlinx.coroutines.delay
import com.gracie.music.utils.reportException
import com.gracie.music.extensions.filterExplicitAlbums

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LibraryMixViewModel
@Inject
constructor(
    @ApplicationContext context: Context,
    database: MusicDatabase,
    private val syncUtils: SyncUtils,
) : ViewModel() {
    private val whileVisible = SharingStarted.WhileSubscribed(5_000)

    val syncAllLibrary = {
         viewModelScope.launch(Dispatchers.IO) {
             syncUtils.tryAutoSync()
         }
    }

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing

    fun forceRefresh() {
        viewModelScope.launch(Dispatchers.IO) {
            _isSyncing.value = true
            try {
                syncUtils.forceSyncAll()
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            syncUtils.performFullSyncSuspend()
        }
    }

    val searchQuery = MutableStateFlow("")
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    val debouncedSearchQuery = searchQuery.debounce { if (it.isEmpty()) 0L else 250L }

    var artists =
        database
            .artistsBookmarked(
                ArtistSortType.CREATE_DATE,
                true,
            ).stateIn(viewModelScope, whileVisible, emptyList())

    var albums = context.dataStore.data
        .map { it[HideExplicitKey] ?: false }
        .distinctUntilChanged()
        .flatMapLatest { hideExplicit ->
            database.albumsLiked(AlbumSortType.CREATE_DATE, true).map { it.filterExplicitAlbums(hideExplicit) }
        }.stateIn(viewModelScope, whileVisible, emptyList())

    val playlists = database.playlists(PlaylistSortType.CREATE_DATE, true)
        .stateIn(viewModelScope, whileVisible, emptyList())



    // Each filter has its own order. null until the first database result arrives.
    val sortedArtists = context.dataStore.data
        .map {
            Triple(
                it[ArtistFilterKey].toEnum(ArtistFilter.LIKED),
                it[ArtistSortTypeKey].toEnum(ArtistSortType.CREATE_DATE),
                it[ArtistSortDescendingKey] ?: true,
            )
        }
        .distinctUntilChanged()
        .flatMapLatest { (filter, type, descending) ->
            when (filter) {
                ArtistFilter.LIKED -> database.artistsBookmarked(type, descending)
                ArtistFilter.LIBRARY -> database.artists(type, descending)
            }
        }
        .combine(debouncedSearchQuery) { list, query ->
            list.filter { it.artist.name.contains(query.trim(), ignoreCase = true) }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    val sortedAlbums = context.dataStore.data
        .map {
            Triple(
                it[AlbumFilterKey].toEnum(AlbumFilter.LIKED),
                it[AlbumSortTypeKey].toEnum(AlbumSortType.CREATE_DATE) to (it[AlbumSortDescendingKey] ?: true),
                it[HideExplicitKey] ?: false,
            )
        }
        .distinctUntilChanged()
        .flatMapLatest { (filter, sort, hideExplicit) ->
            val (type, descending) = sort
            when (filter) {
                AlbumFilter.LIKED -> database.albumsLiked(type, descending)
                AlbumFilter.LIBRARY -> database.albums(type, descending)
            }.map { it.filterExplicitAlbums(hideExplicit) }
        }
        .combine(debouncedSearchQuery) { list, query ->
            list.filter { it.album.title.contains(query.trim(), ignoreCase = true) }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    val sortedPlaylists = context.dataStore.data
        .map {
            Pair(
                it[PlaylistSortTypeKey].toEnum(PlaylistSortType.CREATE_DATE),
                it[PlaylistSortDescendingKey] ?: true,
            )
        }
        .distinctUntilChanged()
        .flatMapLatest { (type, descending) -> database.playlists(type, descending) }
        .combine(debouncedSearchQuery) { list, query ->
            list.filter { it.playlist.name.contains(query.trim(), ignoreCase = true) }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    val sortSettings = context.dataStore.data.map {
        Pair(
            it[MixSortTypeKey].toEnum(MixSortType.CREATE_DATE),
            it[MixSortDescendingKey] ?: true
        )
    }.distinctUntilChanged()

    val pinnedUiItems = context.dataStore.data
        .map { it[PinnedLibraryItemsKey] ?: emptySet() }
        .distinctUntilChanged()
        .flatMapLatest { pinnedSet ->
            val albumIds = pinnedSet.filter { it.startsWith("album:") }.map { it.removePrefix("album:") }
            val artistIds = pinnedSet.filter { it.startsWith("artist:") }.map { it.removePrefix("artist:") }
            val playlistIds = pinnedSet.filter { it.startsWith("playlist:") }.map { it.removePrefix("playlist:") }
            
            val albumFlows = albumIds.map { database.album(it) }
            val artistFlows = artistIds.map { database.artist(it) }
            val playlistFlows = playlistIds.map { database.playlist(it) }
            
            val allFlows = albumFlows + artistFlows + playlistFlows
            if (allFlows.isEmpty()) {
                kotlinx.coroutines.flow.flowOf(emptyList<Any>())
            } else {
                combine(allFlows) { items ->
                    items.filterNotNull().toList()
                }
            }
        }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _isLibraryLoaded = MutableStateFlow(false)
    /** Pasa a true cuando la lista de la librería ya emitió por primera vez. */
    val isLibraryLoaded: StateFlow<Boolean> = _isLibraryLoaded

    val filteredUiItems = combine(
        artists, albums, playlists, debouncedSearchQuery, sortSettings
    ) { arts, albs, plists, query, sortSet ->
        val (sortType, descending) = sortSet
        
        val mergedList: List<Any> = arts + albs + plists
        val collator = Collator.getInstance(Locale.getDefault())
        collator.strength = Collator.PRIMARY
        
        val sortedListResult = when (sortType) {
            MixSortType.CREATE_DATE ->
                mergedList.sortedBy { item ->
                    when (item) {
                        is Album -> item.album.bookmarkedAt
                        is Artist -> item.artist.bookmarkedAt
                        is Playlist -> item.playlist.createdAt
                        else -> LocalDateTime.now()
                    }
                }

            MixSortType.NAME ->
                mergedList.sortedWith(
                    compareBy(collator) { item ->
                        when (item) {
                            is Album -> item.album.title
                            is Artist -> item.artist.name
                            is Playlist -> item.playlist.name
                            else -> ""
                        }
                    },
                )

            MixSortType.LAST_UPDATED ->
                mergedList.sortedBy { item ->
                    when (item) {
                        is Album -> item.album.lastUpdateTime
                        is Artist -> item.artist.lastUpdateTime
                        is Playlist -> item.playlist.lastUpdateTime
                        else -> LocalDateTime.now()
                    }
                }

            MixSortType.SONG_COUNT ->
                mergedList.sortedBy { item ->
                    when (item) {
                        is Album -> item.album.songCount
                        is Artist -> item.songCount
                        is Playlist -> item.songCount
                        else -> 0
                    }
                }
        }
        
        val sortedList = if (descending) sortedListResult.reversed() else sortedListResult

        val finalQuery = query.trim()
        val filteredList = if (finalQuery.isBlank()) {
            sortedList
        } else {
            sortedList.filter { item ->
                when (item) {
                    is Playlist -> item.playlist.name.contains(finalQuery, ignoreCase = true)
                    is Artist -> item.artist.name.contains(finalQuery, ignoreCase = true)
                    is Album -> item.album.title.contains(finalQuery, ignoreCase = true)
                    else -> false
                }
            }
        }
        
        val distinctIds = mutableSetOf<String>()
        val result = mutableListOf<Any>()
        for (item in filteredList) {
            val id = when (item) {
                is Playlist -> item.id
                is Artist -> item.id
                is Album -> item.id
                else -> item.hashCode().toString()
            }
            if (distinctIds.add(id)) {
                result.add(item)
            }
        }
        result
    }.flowOn(Dispatchers.Default)
     .onEach { _isLibraryLoaded.value = true }
     .stateIn(viewModelScope, whileVisible, emptyList())

    init {
        viewModelScope.launch(Dispatchers.IO) {
            albums.collect { albumsList ->
                albumsList
                    .filter {
                        it.album.songCount == 0
                    }.forEach { album ->
                        YouTube
                            .album(album.id)
                            .onSuccess { albumPage ->
                                database.query {
                                    update(album.album, albumPage, album.artists)
                                }
                            }.onFailure {
                                reportException(it)
                                if (it.message?.contains("NOT_FOUND") == true) {
                                    database.query {
                                        delete(album.album)
                                    }
                                }
                            }
                        delay(1000)
                    }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            artists.collect { artistsList ->
                artistsList
                    .map { it.artist }
                    .filter {
                        it.thumbnailUrl == null ||
                                Duration.between(
                                    it.lastUpdateTime,
                                    LocalDateTime.now(),
                                ) > Duration.ofDays(10)
                    }.forEach { artist ->
                        YouTube.artist(artist.id).onSuccess { artistPage ->
                            database.query {
                                update(artist, artistPage)
                            }
                        }
                        delay(1000)
                    }
            }
        }
    }

}
