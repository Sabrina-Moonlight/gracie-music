package com.gracie.music.viewmodels

import android.content.Context
import com.gracie.music.constants.HideExplicitKey
import com.gracie.music.constants.HideVideoSongsKey
import com.gracie.music.constants.SongSortDescendingKey
import com.gracie.music.constants.SongSortTypeKey
import com.gracie.music.extensions.filterExplicit
import com.gracie.music.extensions.filterVideoSongs
import com.gracie.music.extensions.toEnum
import com.gracie.music.utils.SyncUtils
import com.gracie.music.utils.dataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.SimpleCache
import com.gracie.music.constants.SongSortType
import com.gracie.music.db.MusicDatabase
import com.gracie.music.db.entities.Song
import com.gracie.music.di.PlayerCache
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject

/** Canciones de la ruta `auto_playlist/{playlist}`: "liked" o "downloaded". */
@HiltViewModel
class AutoPlaylistViewModel @Inject constructor(
    @ApplicationContext context: Context,
    database: MusicDatabase,
    savedStateHandle: SavedStateHandle,
    private val syncUtils: SyncUtils,
) : ViewModel() {
    val playlist = savedStateHandle.get<String>("playlist") ?: "liked"

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing = _isRefreshing.asStateFlow()

    /** Vuelve a traer "Me gusta" de la cuenta (sin sesión iniciada no hace nada). */
    fun refresh() {
        if (_isRefreshing.value) return
        _isRefreshing.value = true
        viewModelScope.launch {
            try {
                syncUtils.syncLikedSongsSuspend()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "No se pudo actualizar Me gusta")
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val songs: StateFlow<List<Song>?> =
        context.dataStore.data
            .map {
                SongListOptions(
                    sortType = it[SongSortTypeKey].toEnum(SongSortType.CREATE_DATE),
                    descending = it[SongSortDescendingKey] ?: true,
                    hideExplicit = it[HideExplicitKey] ?: false,
                    hideVideoSongs = it[HideVideoSongsKey] ?: false,
                )
            }
            .distinctUntilChanged()
            .flatMapLatest { options ->
                val source = when (playlist) {
                    "downloaded" -> database.downloadedSongs(options.sortType, options.descending)
                    else -> database.likedSongs(options.sortType, options.descending)
                }
                source.map {
                    it.filterExplicit(options.hideExplicit).filterVideoSongs(options.hideVideoSongs)
                }
            }
            .stateIn(viewModelScope, SharingStarted.Lazily, null)
}

private data class SongListOptions(
    val sortType: SongSortType,
    val descending: Boolean,
    val hideExplicit: Boolean,
    val hideVideoSongs: Boolean,
)

/** Canciones de la ruta `top_playlist/{top}`: las N más reproducidas. */
@HiltViewModel
class TopPlaylistViewModel @Inject constructor(
    database: MusicDatabase,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val top = savedStateHandle.get<String>("top")?.toIntOrNull() ?: 50

    val songs: StateFlow<List<Song>?> =
        database.mostPlayedSongs(fromTimeStamp = 0L, limit = top)
            .stateIn(viewModelScope, SharingStarted.Lazily, null)
}

/** Canciones guardadas en la caché de reproducción (ruta `cache_playlist/{playlist}`). */
@OptIn(UnstableApi::class)
@HiltViewModel
class CachePlaylistViewModel @Inject constructor(
    private val database: MusicDatabase,
    @PlayerCache private val playerCache: SimpleCache,
) : ViewModel() {
    val songs: StateFlow<List<Song>?> =
        flow {
            var lastIds: Set<String>? = null
            while (currentCoroutineContext().isActive) {
                val ids = playerCache.keys.filter { id ->
                    val length = playerCache.getContentMetadata(id).get(ContentMetadata.KEY_CONTENT_LENGTH, -1L)
                    length > 0 && playerCache.isCached(id, 0, length)
                }.toSet()
                if (ids != lastIds) {
                    lastIds = ids
                    val list = if (ids.isEmpty()) emptyList() else {
                        database.getSongsByIds(ids.toList())
                            .sortedBy { it.song.title.lowercase() }
                    }
                    emit(list)
                }
                delay(3_000)
            }
        }.flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.Lazily, null)


    fun removeSongFromCache(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            playerCache.removeResource(id)
        }
    }
}
