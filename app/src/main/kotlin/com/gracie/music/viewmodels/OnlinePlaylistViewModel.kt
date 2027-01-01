/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.viewmodels

import android.content.Context
import android.util.LruCache
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.innertube.YouTube
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.YTItem
import com.music.innertube.models.filterVideoSongs
import com.gracie.music.constants.HideVideoSongsKey
import com.gracie.music.db.MusicDatabase
import com.gracie.music.utils.dataStore
import com.gracie.music.utils.get
import com.gracie.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnlinePlaylistViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    savedStateHandle: SavedStateHandle,
    database: MusicDatabase
) : ViewModel() {
    private val playlistId = savedStateHandle.get<String>("playlistId").orEmpty()

    val playlist = MutableStateFlow<PlaylistItem?>(null)
    val playlistSongs = MutableStateFlow<List<SongItem>>(emptyList())
    val relatedItems = MutableStateFlow<List<YTItem>>(emptyList())
    val relatedTitle = MutableStateFlow<String?>(null)

    private val _isLoading = MutableStateFlow(true)
    val isLoading = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore = _isLoadingMore.asStateFlow()

    val dbPlaylist = database.playlistByBrowseId(playlistId)
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    var continuation: String? = null
        private set

    // La cuenta va en la clave para no mostrar lo de otra sesión
    private val cacheKey = "$playlistId|${YouTube.cookie.hashCode()}"

    private var proactiveLoadJob: Job? = null

    init {
        fetchInitialPlaylistData()
    }

    private fun fetchInitialPlaylistData() {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            _error.value = null
            continuation = null
            proactiveLoadJob?.cancel() // Cancel any ongoing proactive load

            val cached = cache.get(cacheKey)
            if (cached != null) {
                showSnapshot(cached)
                _isLoading.value = false
                refreshInBackground(cached)
                return@launch
            }

            YouTube.playlist(playlistId)
                .onSuccess { playlistPage ->
                    playlist.value = playlistPage.playlist
                    playlistSongs.value = applySongFilters(playlistPage.songs)
                    relatedItems.value = playlistPage.related ?: emptyList()
                    relatedTitle.value = playlistPage.relatedTitle
                    continuation = playlistPage.songsContinuation
                    saveToCache()
                    _isLoading.value = false
                    if (continuation != null) {
                        startProactiveBackgroundLoading()
                    }
                }.onFailure { throwable ->
                    _error.value = throwable.message ?: "Failed to load playlist"
                    _isLoading.value = false
                    reportException(throwable)
                }
        }
    }

    private fun startProactiveBackgroundLoading() {
        proactiveLoadJob?.cancel() // Cancel previous job if any
        proactiveLoadJob = viewModelScope.launch(Dispatchers.IO) {
            var currentProactiveToken = continuation
            while (currentProactiveToken != null && isActive) {
                // If a manual loadMore is happening, pause proactive loading
                if (_isLoadingMore.value) {
                    // Wait until manual load is finished, then re-evaluate
                    // This simple break and restart strategy from loadMoreSongs is preferred
                    break 
                }

                YouTube.playlistContinuation(currentProactiveToken)
                    .onSuccess { playlistContinuationPage ->
                        val currentSongs = playlistSongs.value.toMutableList()
                        currentSongs.addAll(playlistContinuationPage.songs)
                        playlistSongs.value = applySongFilters(currentSongs)
                        currentProactiveToken = playlistContinuationPage.continuation
                        // Update the class-level continuation for manual loadMore if needed
                        this@OnlinePlaylistViewModel.continuation = currentProactiveToken 
                        saveToCache()
                    }.onFailure { throwable ->
                        reportException(throwable)
                        currentProactiveToken = null // Stop proactive loading on error
                    }
            }
            // If loop finishes because currentProactiveToken is null, all songs are loaded proactively.
        }
    }

    private fun showSnapshot(snapshot: Snapshot) {
        playlist.value = snapshot.playlist
        playlistSongs.value = applySongFilters(snapshot.songs)
        relatedItems.value = snapshot.related
        relatedTitle.value = snapshot.relatedTitle
    }

    private fun saveToCache() {
        val current = playlist.value ?: return
        cache.put(
            cacheKey,
            Snapshot(current, playlistSongs.value, relatedItems.value, relatedTitle.value, continuation),
        )
    }

    // Descarga la versión nueva completa y la cambia de una vez, para que la lista no salte
    private fun refreshInBackground(cached: Snapshot) {
        proactiveLoadJob = viewModelScope.launch(Dispatchers.IO) {
            val page = YouTube.playlist(playlistId).getOrElse {
                reportException(it)
                null
            }
            var complete = page != null
            val songs = page?.songs.orEmpty().toMutableList()
            var token = page?.songsContinuation
            while (complete && token != null && isActive) {
                YouTube.playlistContinuation(token)
                    .onSuccess {
                        songs.addAll(it.songs)
                        token = it.continuation
                    }.onFailure {
                        reportException(it)
                        complete = false
                    }
            }
            if (!isActive) return@launch

            if (page != null && complete) {
                showSnapshot(
                    Snapshot(page.playlist, songs, page.related.orEmpty(), page.relatedTitle, null),
                )
                saveToCache()
            } else {
                // Sin conexión o error: se queda lo guardado y se sigue donde iba
                continuation = cached.continuation
                if (continuation != null) startProactiveBackgroundLoading()
            }
        }
    }

    fun loadMoreSongs() {
        if (_isLoadingMore.value) return // Already loading more (manually)
        
        val tokenForManualLoad = continuation ?: return // No more songs to load

        proactiveLoadJob?.cancel() // Cancel proactive loading to prioritize manual scroll
        _isLoadingMore.value = true

        viewModelScope.launch(Dispatchers.IO) {
            YouTube.playlistContinuation(tokenForManualLoad)
                .onSuccess { playlistContinuationPage ->
                    val currentSongs = playlistSongs.value.toMutableList()
                    currentSongs.addAll(playlistContinuationPage.songs)
                    playlistSongs.value = applySongFilters(currentSongs)
                    continuation = playlistContinuationPage.continuation
                    saveToCache()
                }.onFailure { throwable ->
                    reportException(throwable)
                }.also {
                    _isLoadingMore.value = false
                    // Resume proactive loading if there's still a continuation
                    if (continuation != null && isActive) {
                        startProactiveBackgroundLoading()
                    }
                }
        }
    }

    fun retry() {
        proactiveLoadJob?.cancel()
        fetchInitialPlaylistData() // This will also restart proactive loading if applicable
    }

    private fun applySongFilters(songs: List<SongItem>): List<SongItem> {
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        return songs
            .distinctBy { it.id }
            .filterVideoSongs(hideVideoSongs)
    }

    override fun onCleared() {
        super.onCleared()
        proactiveLoadJob?.cancel()
    }

    private data class Snapshot(
        val playlist: PlaylistItem,
        val songs: List<SongItem>,
        val related: List<YTItem>,
        val relatedTitle: String?,
        val continuation: String?,
    )

    private companion object {
        // Últimas playlists abiertas; se borra al cerrar la app
        val cache = LruCache<String, Snapshot>(8)
    }
}
