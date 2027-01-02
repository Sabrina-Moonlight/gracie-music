/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.viewmodels

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.innertube.YouTube
import com.music.innertube.models.filterExplicit
import com.music.innertube.models.filterVideoSongs
import com.music.innertube.models.filterYoutubeShorts
import com.music.innertube.pages.SearchSummaryPage
import com.gracie.music.constants.HideExplicitKey
import com.gracie.music.constants.HideVideoSongsKey
import com.gracie.music.constants.HideYoutubeShortsKey
import com.gracie.music.models.ItemsPage
import com.gracie.music.utils.dataStore
import com.gracie.music.utils.getAsync
import com.gracie.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.net.URLDecoder
import javax.inject.Inject

@HiltViewModel
class OnlineSearchViewModel
@Inject
constructor(
    @ApplicationContext val context: Context,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val query = try {
        URLDecoder.decode(savedStateHandle.get<String>("query").orEmpty(), "UTF-8")
    } catch (e: IllegalArgumentException) {
        savedStateHandle.get<String>("query").orEmpty()
    }
    val filter = MutableStateFlow<YouTube.SearchFilter?>(null)
    var summaryPage by mutableStateOf<SearchSummaryPage?>(null)
    var error by mutableStateOf<Throwable?>(null)
        private set
    val viewStateMap = mutableStateMapOf<String, ItemsPage?>()

    init {
        viewModelScope.launch {
            filter.collect { loadForFilter(it) }
        }
    }

    fun retry() {
        viewModelScope.launch { loadForFilter(filter.value) }
    }

    private suspend fun loadForFilter(filter: YouTube.SearchFilter?) {
        error = null
        if (filter == null) {
            if (summaryPage == null) {
                YouTube
                    .searchSummary(query)
                    .onSuccess {
                        val hideExplicit = context.dataStore.getAsync(HideExplicitKey, false)
                        val hideVideoSongs = context.dataStore.getAsync(HideVideoSongsKey, false)
                        val hideYoutubeShorts = context.dataStore.getAsync(HideYoutubeShortsKey, false)
                        summaryPage =
                            it.filterExplicit(
                                hideExplicit,
                            ).filterVideoSongs(hideVideoSongs).filterYoutubeShorts(hideYoutubeShorts)
                    }.onFailure {
                        error = it
                        reportException(it)
                    }
            }
        } else {
            if (viewStateMap[filter.value] == null) {
                YouTube
                    .search(query, filter)
                    .onSuccess { result ->
                        val hideExplicit = context.dataStore.getAsync(HideExplicitKey, false)
                        val hideVideoSongs = context.dataStore.getAsync(HideVideoSongsKey, false)
                        val hideYoutubeShorts = context.dataStore.getAsync(HideYoutubeShortsKey, false)
                        viewStateMap[filter.value] =
                            ItemsPage(
                                result.items
                                    .distinctBy { it.id }
                                    .filterExplicit(
                                        hideExplicit,
                                    )
                                    .filterVideoSongs(hideVideoSongs)
                                    .filterYoutubeShorts(hideYoutubeShorts),
                                result.continuation,
                            )
                    }.onFailure {
                        error = it
                        reportException(it)
                    }
            }
        }
    }

    fun loadMore() {
        val filter = filter.value?.value
        viewModelScope.launch {
            if (filter == null) return@launch
            val viewState = viewStateMap[filter] ?: return@launch
            val continuation = viewState.continuation
            if (continuation != null) {
                val searchResult =
                    YouTube.searchContinuation(continuation).getOrNull() ?: return@launch
                val hideExplicit = context.dataStore.getAsync(HideExplicitKey, false)
                val hideVideoSongs = context.dataStore.getAsync(HideVideoSongsKey, false)
                val hideYoutubeShorts = context.dataStore.getAsync(HideYoutubeShortsKey, false)
                val newItems = searchResult.items
                    .filterExplicit(hideExplicit)
                    .filterVideoSongs(hideVideoSongs)
                    .filterYoutubeShorts(hideYoutubeShorts)
                viewStateMap[filter] = ItemsPage(
                    (viewState.items + newItems).distinctBy { it.id },
                    searchResult.continuation
                )
            }
        }
    }
}
