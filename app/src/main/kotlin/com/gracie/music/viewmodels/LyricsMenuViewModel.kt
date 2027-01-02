/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.viewmodels

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gracie.music.db.MusicDatabase
import com.gracie.music.db.entities.LyricsEntity
import com.gracie.music.db.entities.Song
import com.gracie.music.lyrics.LyricsHelper
import com.gracie.music.lyrics.LyricsResult
import com.gracie.music.models.MediaMetadata
import com.gracie.music.utils.NetworkConnectivityObserver
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LyricsMenuViewModel
@Inject
constructor(
    private val lyricsHelper: LyricsHelper,
    val database: MusicDatabase,
    private val networkConnectivity: NetworkConnectivityObserver,
) : ViewModel() {
    private var job: Job? = null
    val results = MutableStateFlow(emptyList<LyricsResult>())
    val isLoading = MutableStateFlow(false)

    private val _isNetworkAvailable = MutableStateFlow(false)
    val isNetworkAvailable: StateFlow<Boolean> = _isNetworkAvailable.asStateFlow()

    private val _currentSong = mutableStateOf<Song?>(null)
    val currentSong: State<Song?> = _currentSong

    init {
        viewModelScope.launch {
            networkConnectivity.networkStatus.collect { isConnected ->
                _isNetworkAvailable.value = isConnected
            }
        }

        _isNetworkAvailable.value = try {
            networkConnectivity.isCurrentlyConnected()
        } catch (e: Exception) {
            true // Assume connected as fallback
        }
    }

    /** Comprueba la conexión en este momento (la misma comprobación que usa la búsqueda). */
    fun isOnlineNow(): Boolean =
        try {
            networkConnectivity.isCurrentlyConnected()
        } catch (e: Exception) {
            true // Si falla la comprobación, no se avisa
        }

    fun search(
        mediaId: String,
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
    ) {
        lyricsHelper.rememberQuery(mediaId, title, artist)
        isLoading.value = true
        results.value = emptyList()
        job?.cancel()
        job =
            viewModelScope.launch(Dispatchers.IO) {
                lyricsHelper.getAllLyrics(mediaId, title, artist, duration, album) { result ->
                    results.update {
                        it + result
                    }
                }
                isLoading.value = false
            }
    }

    /** "Volver a buscar" dentro de los resultados: descarta lo guardado y pregunta de nuevo. */
    fun searchAgain(
        mediaId: String,
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
    ) {
        // Sin conexión se conservan los resultados que ya hay
        if (!isOnlineNow()) return
        lyricsHelper.forgetSearch(mediaId, title, artist)
        search(mediaId, title, artist, duration, album)
    }

    fun rememberedQuery(mediaId: String) = lyricsHelper.rememberedQuery(mediaId)

    fun cancelSearch() {
        job?.cancel()
        job = null
    }

    fun refetchLyrics(
        mediaMetadata: MediaMetadata,
        lyricsEntity: LyricsEntity?,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            // Sin conexión no se borra nada: se perdería la letra guardada sin poder traer otra
            if (!isOnlineNow()) return@launch
            lyricsHelper.clearCache(mediaMetadata.id)
            database.query {
                (lyricsEntity ?: LyricsEntity(mediaMetadata.id, "")).let(::delete)
            }
            val lyricsWithProvider = lyricsHelper.getLyrics(mediaMetadata)
            database.query {
                upsert(LyricsEntity(mediaMetadata.id, lyricsWithProvider.lyrics, lyricsWithProvider.provider))
            }
        }
    }
}
