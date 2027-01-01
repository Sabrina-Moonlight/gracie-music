/**
 * Gracie Music
 * Contadores de los accesos rápidos de la biblioteca.
 * Licensed under GPL-3.0 | See git history for contributors
 */
package com.gracie.music.ui.screens.library

import androidx.annotation.OptIn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.SimpleCache
import com.gracie.music.constants.SongSortType
import com.gracie.music.db.MusicDatabase
import com.gracie.music.di.PlayerCache
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@OptIn(UnstableApi::class)
@HiltViewModel
class LibraryQuickAccessViewModel @Inject constructor(
    private val database: MusicDatabase,
    @PlayerCache private val playerCache: SimpleCache,
) : ViewModel() {
    private val whileVisible = SharingStarted.WhileSubscribed(5_000)

    val likedCount = database.likedSongsCount()
        .stateIn(viewModelScope, whileVisible, 0)

    val recentLikedThumbnails = database.likedSongs(SongSortType.CREATE_DATE, true)
        .map { songs -> songs.mapNotNull { it.song.thumbnailUrl }.take(5) }
        .stateIn(viewModelScope, whileVisible, emptyList())

    val downloadedCount = database.downloadedSongs(SongSortType.CREATE_DATE, true)
        .map { it.size }
        .stateIn(viewModelScope, whileVisible, 0)

    /** Mismo criterio que la pantalla "En caché": solo canciones guardadas enteras. */
    val cachedCount = flow {
        var lastCount = -1
        while (currentCoroutineContext().isActive) {
            val ids = playerCache.keys.filter { id ->
                val length = playerCache.getContentMetadata(id).get(ContentMetadata.KEY_CONTENT_LENGTH, -1L)
                length > 0 && playerCache.isCached(id, 0, length)
            }
            // Solo consulta la base si hay ids; y solo emite si el número cambió.
            val count = if (ids.isEmpty()) 0 else database.getSongsByIds(ids).size
            if (count != lastCount) {
                lastCount = count
                emit(count)
            }
            delay(15_000)
        }
    }.flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, whileVisible, 0)

    fun topCount(limit: Int): Flow<Int> =
        database.mostPlayedSongs(fromTimeStamp = 0L, limit = limit).map { it.size }
}
