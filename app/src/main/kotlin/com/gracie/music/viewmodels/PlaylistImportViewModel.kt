/**
 * Gracie Music
 * Importar una lista desde un enlace (adaptado de Gracie Music).
 * Licensed under GPL-3.0 | See git history for contributors
 */
package com.gracie.music.viewmodels

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gracie.music.db.MusicDatabase
import com.gracie.music.utils.PlaylistLinkImporter
import com.gracie.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlaylistImportViewModel @Inject constructor(
    private val database: MusicDatabase,
) : ViewModel() {
    var url by mutableStateOf("")
        private set
    var preview by mutableStateOf<PlaylistLinkImporter.ImportedPlaylistPreview?>(null)
        private set
    var isLoading by mutableStateOf(false)
        private set
    var hasError by mutableStateOf(false)
        private set
    var isImporting by mutableStateOf(false)
        private set
    var progress by mutableIntStateOf(0)
        private set
    var result by mutableStateOf<PlaylistLinkImporter.ImportResult?>(null)
        private set

    private var lookup: Job? = null

    fun onUrlChange(value: String) {
        if (isImporting || value == url) return
        url = value
        lookup?.cancel()
        preview = null
        hasError = false
        isLoading = false
        val link = value.trim()
        if (link.isEmpty()) return
        lookup = viewModelScope.launch {
            delay(600)
            isLoading = true
            PlaylistLinkImporter.fetchFromUrl(link)
                .onSuccess {
                    if (link == url.trim()) preview = it
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    reportException(it)
                    if (link == url.trim()) hasError = true
                }
            if (link == url.trim()) isLoading = false
        }
    }

    // Sigue aunque se cierre el panel o se gire el teléfono.
    fun startImport() {
        val selected = preview ?: return
        if (isImporting) return
        isImporting = true
        progress = 0
        viewModelScope.launch {
            try {
                result = PlaylistLinkImporter.importPreview(database, selected) { progress = it }
                url = ""
                preview = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reportException(e)
                hasError = true
            } finally {
                isImporting = false
            }
        }
    }

    fun consumeResult() {
        result = null
    }
}
