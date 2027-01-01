/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.viewmodels

import com.gracie.music.App
import com.gracie.music.BuildConfig
import com.gracie.music.constants.DefaultOpenTabKey
import com.gracie.music.ui.screens.settings.NavigationTab
import kotlinx.coroutines.delay
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.innertube.YouTube
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.models.BrowseEndpoint
import com.music.innertube.models.YTItem
import com.music.innertube.models.filterExplicit
import com.music.innertube.models.filterVideoSongs
import com.music.innertube.models.filterYoutubeShorts
import com.music.innertube.pages.ExplorePage
import com.music.innertube.pages.HomePage
import com.music.innertube.utils.completed
import com.gracie.music.constants.HideExplicitKey
import com.gracie.music.constants.HideVideoSongsKey
import com.gracie.music.constants.HideYoutubeShortsKey
import com.gracie.music.constants.InnerTubeCookieKey
import com.gracie.music.constants.QuickPicks
import com.gracie.music.constants.QuickPicksKey
import com.gracie.music.constants.ShowWrappedCardKey
import com.gracie.music.constants.WrappedSeenKey
import com.gracie.music.db.MusicDatabase
import com.gracie.music.db.entities.Album
import com.gracie.music.db.entities.LocalItem
import com.gracie.music.db.entities.Song
import com.gracie.music.extensions.filterVideoSongs
import com.gracie.music.extensions.toEnum
import com.gracie.music.models.SimilarRecommendation
import com.gracie.music.ui.screens.wrapped.WrappedAudioService
import com.gracie.music.ui.screens.wrapped.WrappedManager
import com.gracie.music.utils.SyncUtils
import com.gracie.music.utils.dataStore
import com.gracie.music.utils.get
import com.gracie.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.Month
import com.gracie.music.R
import com.gracie.music.ui.screens.wrapped.WrappedConstants
import javax.inject.Inject
import kotlin.random.Random

data class DailyDiscoverItem(
    val seed: Song,
    val recommendation: YTItem,
    val relatedEndpoint: BrowseEndpoint?
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    @ApplicationContext val context: Context,
    val database: MusicDatabase,
    val syncUtils: SyncUtils,
    val wrappedManager: WrappedManager,
    private val wrappedAudioService: WrappedAudioService,
) : ViewModel() {
    val isRefreshing = MutableStateFlow(false)
    val isLoading = MutableStateFlow(false)
    val isRandomizing = MutableStateFlow(false)

    private val quickPicksEnum = context.dataStore.data.map {
        it[QuickPicksKey].toEnum(QuickPicks.QUICK_PICKS)
    }.distinctUntilChanged()

    val quickPicks = MutableStateFlow<List<Song>?>(null)
    val dailyDiscover = MutableStateFlow<List<DailyDiscoverItem>?>(null)
    val forgottenFavorites = MutableStateFlow<List<Song>?>(null)
    val keepListening = MutableStateFlow<List<LocalItem>?>(null)
    val similarRecommendations = MutableStateFlow<List<SimilarRecommendation>?>(null)
    val accountPlaylists = MutableStateFlow<List<PlaylistItem>?>(null)
    val homePage = MutableStateFlow<HomePage?>(null)
    val explorePage = MutableStateFlow<ExplorePage?>(null)
    val communityPlaylists = MutableStateFlow<List<PlaylistItem>?>(null)
    private var communityJob: Job? = null
    val coversAndRemixes = MutableStateFlow<HomePage.Section?>(null)
    val selectedChip = MutableStateFlow<HomePage.Chip?>(null)
    private val previousHomePage = MutableStateFlow<HomePage?>(null)

    val allLocalItems = MutableStateFlow<List<LocalItem>>(emptyList())
    val allYtItems = MutableStateFlow<List<YTItem>>(emptyList())

    val accountName = MutableStateFlow("Guest")
    val accountImageUrl = MutableStateFlow<String?>(null)

    val showWrappedCard: StateFlow<Boolean> = context.dataStore.data.map { prefs ->
        val showWrappedPref = prefs[ShowWrappedCardKey] ?: false
        val seen = (prefs[WrappedSeenKey] ?: 0) >= WrappedConstants.YEAR
        // El resumen es del año en curso: solo se ofrece en diciembre
        val isWrappedSeason = LocalDate.now().month == Month.DECEMBER

        isWrappedSeason && (!seen || showWrappedPref)
    }.stateIn(viewModelScope, SharingStarted.Lazily, false)

    fun markWrappedAsSeen() {
        viewModelScope.launch(Dispatchers.IO) {
            context.dataStore.edit {
                it[WrappedSeenKey] = WrappedConstants.YEAR
            }
        }
    }
    // Track last processed cookie to avoid unnecessary updates
    private var lastProcessedCookie: String? = null
    // Track if we're currently processing account data
    private var isProcessingAccountData = false

    private suspend fun getDailyDiscover() {
        if (BuildConfig.DEBUG) android.util.Log.d("DailyDiscover", "getDailyDiscover started")
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val likedSongs = database.likedSongsByCreateDateAsc().first()
        
        var seeds = likedSongs.shuffled().distinctBy { it.id }.take(5)
        if (BuildConfig.DEBUG) android.util.Log.d("DailyDiscover", "Liked seeds count: ${seeds.size}")
        
        if (seeds.isEmpty()) {
            // First fallback: Recent listening history
            seeds = database.events().first().map { it.song }.shuffled().distinctBy { it.id }.take(5)
            if (BuildConfig.DEBUG) android.util.Log.d("DailyDiscover", "History seeds count: ${seeds.size}")
        }

        if (seeds.isEmpty()) {
            // Final fallback: Use backend to request generic top songs to seed a discovery mix for new users
            val fallbackSeeds = mutableListOf<Song>()
            if (BuildConfig.DEBUG) android.util.Log.d("DailyDiscover", "Requesting top songs from backend as fallback seeds")
            com.music.innertube.YouTube.searchSummary("top songs").onSuccess { result ->
                val songs = result.summaries.flatMap { it.items }.filterIsInstance<com.music.innertube.models.SongItem>()
                if (BuildConfig.DEBUG) android.util.Log.d("DailyDiscover", "Backend search returned ${songs.size} SongItems")
                songs.filter { !hideVideoSongs || !it.isVideoSong }.shuffled().take(5).forEach { song ->
                    fallbackSeeds.add(
                        Song(
                            song = com.gracie.music.db.entities.SongEntity(
                                id = song.id,
                                title = song.title,
                                duration = -1,
                                thumbnailUrl = song.thumbnail
                            ),
                            artists = song.artists.map { com.gracie.music.db.entities.ArtistEntity(id = it.id ?: "", name = it.name) }
                        )
                    )
                }
            }.onFailure {
                android.util.Log.e("DailyDiscover", "Backend search failed", it)
            }
            seeds = fallbackSeeds
            if (BuildConfig.DEBUG) android.util.Log.d("DailyDiscover", "Final fallback seeds count: ${seeds.size}")
        }

        if (seeds.isEmpty()) {
            android.util.Log.e("DailyDiscover", "All seed sources empty, aborting")
            return // Last resort fail safe
        }

        // Use a synchronized list to collect results safely from concurrent coroutines
        val items = java.util.Collections.synchronizedList(mutableListOf<DailyDiscoverItem>())

        kotlinx.coroutines.coroutineScope {
            seeds.map { seed ->
                launch(Dispatchers.IO) {
                    val nextResult = com.music.innertube.YouTube.next(com.music.innertube.models.WatchEndpoint(videoId = seed.id)).getOrNull()
                    if (nextResult != null && nextResult.items.isNotEmpty()) {
                        val recommendations = nextResult.items
                            .filter { item ->
                                if (hideVideoSongs && item.isVideoSong) return@filter false
                                if (item.explicit) return@filter false
                                true
                            }
                            .shuffled()

                        // Simple check to avoid immediate duplicate of seed
                        val recommendation = recommendations.firstOrNull { rec ->
                            rec.id != seed.id
                        }

                        if (recommendation != null) {
                            items.add(
                                DailyDiscoverItem(
                                    seed = seed,
                                    recommendation = recommendation,
                                    relatedEndpoint = nextResult.relatedEndpoint
                                )
                            )
                        }
                    } else {
                        if (BuildConfig.DEBUG) android.util.Log.d("DailyDiscover", "No next endpoint or items for seed ${seed.id}")
                    }
                }
            }.forEach { it.join() }
        }

        val finalizedItems = items.toList().distinctBy { it.recommendation.id }.shuffled()
        if (BuildConfig.DEBUG) android.util.Log.d("DailyDiscover", "Finalized dailyDiscover items size: ${finalizedItems.size}")
        dailyDiscover.value = finalizedItems
    }

    /**
     * Phase 1 quick picks: purely local DB, zero network calls.
     * Publishes immediately so the UI always has something to show on launch.
     */
    private suspend fun getQuickPicksLocal() {
        val t0 = System.currentTimeMillis()
        if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase1] getQuickPicksLocal() START")

        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase1] prefs read in ${System.currentTimeMillis() - t0}ms")

        when (quickPicksEnum.first()) {
            QuickPicks.QUICK_PICKS -> {
                val tRelated = System.currentTimeMillis()
                val relatedSongs = database.quickPicks().first().filterVideoSongs(hideVideoSongs)
                if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase1] quickPicks DB query: ${System.currentTimeMillis() - tRelated}ms | count=${relatedSongs.size}")

                val tForgotten = System.currentTimeMillis()
                val forgotten = database.forgottenFavorites().first().filterVideoSongs(hideVideoSongs).take(8)
                if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase1] forgottenFavorites DB query: ${System.currentTimeMillis() - tForgotten}ms | count=${forgotten.size}")

                // Only local sources — no network calls here
                var combined = (relatedSongs + forgotten)
                    .distinctBy { it.id }
                    .shuffled()
                    .take(20)

                // ── Fallback Tier 1: liked songs ──────────────────────────────────────
                // quickPicks uses related_song_map which is empty until songs are played
                // via the related pipeline. Fall back to liked songs for new/fresh users.
                if (combined.isEmpty()) {
                    val tLiked = System.currentTimeMillis()
                    val likedSongs = database.likedSongsByCreateDateAsc().first()
                        .filterVideoSongs(hideVideoSongs).shuffled().take(20)
                    if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase1][FALLBACK-1] liked songs: ${System.currentTimeMillis() - tLiked}ms | count=${likedSongs.size}")
                    combined = likedSongs
                }

                // ── Fallback Tier 2: most-played songs (any time window) ───────────────
                // If user has neither related nor liked songs, use play history.
                if (combined.isEmpty()) {
                    val tPlayed = System.currentTimeMillis()
                    val fromTimeStamp = System.currentTimeMillis() - 86400000L * 365 // past year
                    val mostPlayed = database.mostPlayedSongs(fromTimeStamp, limit = 20).first()
                        .filterVideoSongs(hideVideoSongs).shuffled().take(20)
                    if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase1][FALLBACK-2] mostPlayed songs: ${System.currentTimeMillis() - tPlayed}ms | count=${mostPlayed.size}")
                    combined = mostPlayed
                }

                // ── Fallback Tier 3: any song in library ─────────────────────────────
                // Last resort — at minimum show something from the library.
                if (combined.isEmpty()) {
                    val tLib = System.currentTimeMillis()
                    val librarySongs = database.songsByCreateDateAsc().first()
                        .filterVideoSongs(hideVideoSongs).shuffled().take(20)
                    if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase1][FALLBACK-3] library songs: ${System.currentTimeMillis() - tLib}ms | count=${librarySongs.size}")
                    combined = librarySongs
                }

                if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase1] final source for combined: ${combined.size} songs")

                quickPicks.value = combined.ifEmpty { relatedSongs.shuffled().take(20) }
                if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase1] quickPicks.value SET with ${quickPicks.value?.size} items — total elapsed ${System.currentTimeMillis() - t0}ms")
            }
            QuickPicks.LAST_LISTEN -> {
                val tEvent = System.currentTimeMillis()
                val song = database.events().first().firstOrNull()?.song
                if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase1][LAST_LISTEN] events query: ${System.currentTimeMillis() - tEvent}ms | recentSong=${song?.id}")

                if (song != null && database.hasRelatedSongs(song.id)) {
                    val tRelated = System.currentTimeMillis()
                    quickPicks.value = database.getRelatedSongs(song.id).first().filterVideoSongs(hideVideoSongs).shuffled().take(20)
                    if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase1][LAST_LISTEN] relatedSongs query: ${System.currentTimeMillis() - tRelated}ms | count=${quickPicks.value?.size}")
                } else {
                    if (BuildConfig.DEBUG) android.util.Log.w("QP_TIMING", "[Phase1][LAST_LISTEN] no related songs found for song=${song?.id} — quickPicks stays null")
                }
            }
        }
        if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase1] getQuickPicksLocal() END — total ${System.currentTimeMillis() - t0}ms")
    }

    /**
     * Phase 2 quick picks enrichment: fetches YouTube-similar songs and merges
     * them into the already-displayed local quick picks list, silently in background.
     */
    private suspend fun enrichQuickPicksFromNetwork() {
        val t0 = System.currentTimeMillis()
        if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase2] enrichQuickPicksFromNetwork() START — quickPicks already has ${quickPicks.value?.size} items")

        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        if (quickPicksEnum.first() != QuickPicks.QUICK_PICKS) {
            if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase2] skipped — mode is not QUICK_PICKS")
            return
        }

        val recentSong = database.events().first().firstOrNull()?.song
        if (recentSong == null) {
            if (BuildConfig.DEBUG) android.util.Log.w("QP_TIMING", "[Phase2] no recent song in events — skipping network enrichment")
            return
        }
        if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase2] seed song=${recentSong.id} (${recentSong.title})")

        val tNext = System.currentTimeMillis()
        val ytSimilarSongs = mutableListOf<Song>()
        val endpoint = YouTube.next(WatchEndpoint(videoId = recentSong.id)).getOrNull()?.relatedEndpoint
        if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase2] YouTube.next() took ${System.currentTimeMillis() - tNext}ms | endpoint=${endpoint?.browseId}")

        if (endpoint == null) {
            if (BuildConfig.DEBUG) android.util.Log.w("QP_TIMING", "[Phase2] no relatedEndpoint returned — skipping")
            return
        }

        val tRelated = System.currentTimeMillis()
        YouTube.related(endpoint).onSuccess { page ->
            if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase2] YouTube.related() took ${System.currentTimeMillis() - tRelated}ms | page.songs=${page.songs.size}")
            page.songs.take(10).forEach { ytSong ->
                database.song(ytSong.id).first()?.let { localSong ->
                    if (!hideVideoSongs || !localSong.song.isVideo) {
                        ytSimilarSongs.add(localSong)
                    }
                }
            }
        }.onFailure {
            android.util.Log.e("QP_TIMING", "[Phase2] YouTube.related() FAILED after ${System.currentTimeMillis() - tRelated}ms", it)
        }

        if (ytSimilarSongs.isNotEmpty()) {
            // Merge enriched network songs into the already-visible local list
            val existing = quickPicks.value.orEmpty()
            quickPicks.value = (existing + ytSimilarSongs)
                .distinctBy { it.id }
                .shuffled()
                .take(20)
            if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase2] quickPicks enriched → ${quickPicks.value?.size} items total")
        } else {
            if (BuildConfig.DEBUG) android.util.Log.w("QP_TIMING", "[Phase2] no new local matches from YT results — quickPicks unchanged")
        }
        if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase2] enrichQuickPicksFromNetwork() END — total ${System.currentTimeMillis() - t0}ms")
    }

    /** Listas creadas por otras personas, buscadas a partir de lo que más se escucha. */
    private suspend fun getCommunityPlaylists() {
        val fromTimeStamp = System.currentTimeMillis() - 86400000L * 7 * 4
        val artistSeeds = database.mostPlayedArtists(fromTimeStamp, limit = 10).first()
            .filter { it.artist.isYouTubeArtist }
            .ifEmpty { database.artistsByCreateDateAsc().first().take(5) }
            .map { it.artist.name }
        val songSeeds = database.mostPlayedSongs(fromTimeStamp, limit = 5).first()
            .ifEmpty { database.likedSongsByCreateDateAsc().first().take(5) }

        val found = java.util.Collections.synchronizedList(mutableListOf<PlaylistItem>())

        suspend fun search(query: String) {
            YouTube.search(query, YouTube.SearchFilter.FILTER_COMMUNITY_PLAYLIST).onSuccess { result ->
                found.addAll(result.items.filterIsInstance<PlaylistItem>().filter { it.isFromCommunity() })
            }
        }

        coroutineScope {
            val queries = artistSeeds.shuffled().take(3).map { "$it playlist" } +
                songSeeds.shuffled().take(2).map { it.title }
            queries.forEach { query -> launch { search(query) } }

            songSeeds.shuffled().take(2).forEach { seed ->
                launch {
                    val endpoint = YouTube.next(WatchEndpoint(videoId = seed.id)).getOrNull()?.relatedEndpoint
                        ?: return@launch
                    YouTube.related(endpoint).onSuccess { page ->
                        found.addAll(page.playlists.filter { it.isFromCommunity() })
                    }
                }
            }
        }

        // Si hay poco (app recién instalada), completar con búsquedas generales
        for (query in listOf("top playlist", "hits playlist", "best music playlist", "chill playlist").shuffled()) {
            if (found.size >= 25) break
            search(query)
        }

        val playlists = found.toList()
            .distinctBy { it.id }
            .filterYoutubeShorts(context.dataStore.get(HideYoutubeShortsKey, false))
            .shuffled()
            .take(25)
        // Sin conexión se conserva lo que ya se estaba mostrando
        if (playlists.isNotEmpty()) communityPlaylists.value = playlists
    }

    /**
     * Phase 1: Reads all local DB data and immediately drops the loading indicator.
     * Guarantees the UI shows real content before any network call is made.
     */
    private suspend fun loadLocalDataPhase() {
        val t0 = System.currentTimeMillis()
        if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase1] loadLocalDataPhase() START")

        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)

        // DB-only — no network, publishes quickPicks instantly
        getQuickPicksLocal()
        if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase1] getQuickPicksLocal() returned at ${System.currentTimeMillis() - t0}ms — quickPicks=${quickPicks.value?.size} items")

        val tForgotten = System.currentTimeMillis()
        forgottenFavorites.value = database.forgottenFavorites().first()
            .filterVideoSongs(hideVideoSongs).shuffled().take(20)
        if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase1] forgottenFavorites loaded in ${System.currentTimeMillis() - tForgotten}ms")

        val fromTimeStamp = System.currentTimeMillis() - 86400000L * 7 * 2
        val tKeep = System.currentTimeMillis()
        val keepListeningSongs = database.mostPlayedSongs(fromTimeStamp, limit = 15, offset = 5).first()
            .filterVideoSongs(hideVideoSongs).shuffled().take(10)
        val keepListeningAlbums = database.mostPlayedAlbums(fromTimeStamp, limit = 8, offset = 2).first()
            .filter { it.album.thumbnailUrl != null }.shuffled().take(5)
        val keepListeningArtists = database.mostPlayedArtists(fromTimeStamp).first()
            .filter { it.artist.isYouTubeArtist && it.artist.thumbnailUrl != null }.shuffled().take(5)
        keepListening.value = (keepListeningSongs + keepListeningAlbums + keepListeningArtists).shuffled()
        if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase1] keepListening loaded in ${System.currentTimeMillis() - tKeep}ms")

        allLocalItems.value = (quickPicks.value.orEmpty() + forgottenFavorites.value.orEmpty() + keepListening.value.orEmpty())
            .filter { it is Song || it is Album }

        if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "[Phase1] loadLocalDataPhase() END — total ${System.currentTimeMillis() - t0}ms — quickPicks is ${if (quickPicks.value.isNullOrEmpty()) "EMPTY ⚠️" else "OK (${quickPicks.value?.size} items) ✓"}")
    }

    /**
     * Fetches all three recommendation sources (artists, songs, albums) concurrently
     * using async/awaitAll, replacing the previous sequential mapNotNull chains.
     */
    private suspend fun loadSimilarRecommendations() {
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val fromTimeStamp = System.currentTimeMillis() - 86400000L * 7 * 2

        coroutineScope {
            val artistDeferreds = database.mostPlayedArtists(fromTimeStamp, limit = 15).first()
                .filter { it.artist.isYouTubeArtist }
                .shuffled().take(4)
                .map { artist ->
                    async(Dispatchers.IO) {
                        val items = mutableListOf<YTItem>()
                        YouTube.artist(artist.id).onSuccess { page ->
                            page.sections.takeLast(3).forEach { section -> items += section.items }
                        }
                        SimilarRecommendation(
                            title = artist,
                            items = items
                                .distinctBy { item -> item.id }
                                .filterExplicit(hideExplicit)
                                .filterVideoSongs(hideVideoSongs)
                                .shuffled()
                                .take(12)
                                .ifEmpty { return@async null }
                        )
                    }
                }

            val songDeferreds = database.mostPlayedSongs(fromTimeStamp, limit = 15).first()
                .filter { it.album != null }
                .shuffled().take(3)
                .map { song ->
                    async(Dispatchers.IO) {
                        val endpoint = YouTube.next(WatchEndpoint(videoId = song.id)).getOrNull()?.relatedEndpoint
                            ?: return@async null
                        val page = YouTube.related(endpoint).getOrNull() ?: return@async null
                        SimilarRecommendation(
                            title = song,
                            items = (page.songs.shuffled().take(10) +
                                    page.albums.shuffled().take(5) +
                                    page.artists.shuffled().take(3) +
                                    page.playlists.shuffled().take(3))
                                .distinctBy { it.id }
                                .filterExplicit(hideExplicit)
                                .filterVideoSongs(hideVideoSongs)
                                .shuffled()
                                .ifEmpty { return@async null }
                        )
                    }
                }

            val results = (artistDeferreds + songDeferreds).awaitAll()
            similarRecommendations.value = results.filterNotNull().shuffled()
        }
    }

    /**
     * Phase 2: Fires all network sections concurrently.
     * Because isLoading is already false, each section streams into the UI
     * as its data arrives — no spinner blocking the user.
     */
    private suspend fun loadNetworkDataPhase(extrasDelayMs: Long) {
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)

        coroutineScope {
            // Prioridad: home + explore primero. Lo pesado va más abajo con delay.
            launch(Dispatchers.IO) {
                YouTube.home().onSuccess { initialPage ->
                    val initialCnrSection = initialPage.sections.find { it.title.contains("cover", true) && it.title.contains("remix", true) }
                    if (initialCnrSection != null) {
                        showCoversAndRemixes(initialCnrSection)
                    } else {
                        // YouTube no siempre la manda: se arma con una búsqueda
                        launch(Dispatchers.IO) { loadFallbackCoversAndRemixes() }
                    }

                    // Set initial home structure so UI resolves instantly
                    homePage.value = initialPage.copy(
                        sections = initialPage.sections.mapNotNull { section ->
                            if (section == initialCnrSection) return@mapNotNull null
                            if (section.isRemovedFromHome()) return@mapNotNull null
                            val filteredItems = section.items
                                .filterExplicit(hideExplicit)
                                .filterVideoSongs(hideVideoSongs)
                                .filterYoutubeShorts(hideYoutubeShorts)
                            if (filteredItems.isEmpty()) null else section.copy(items = filteredItems)
                        }
                    )
                    
                    // Asynchronously fetch continuations if "Quick picks" is missing 
                    // This way it won't block the rest of the home sections from rendering!
                    launch(Dispatchers.IO) {
                        var hasQuickPicks = initialPage.sections.any { it.title.equals("Quick picks", ignoreCase = true) }
                        var currentContinuation = initialPage.continuation
                        var fetchCount = 0
                        
                        while (!hasQuickPicks && currentContinuation != null && fetchCount < 2) {
                            val nextSectionsResponse = YouTube.home(currentContinuation).getOrNull() ?: break
                            
                            val nextCnrSection = nextSectionsResponse.sections.find { it.title.contains("cover", true) && it.title.contains("remix", true) }
                            nextCnrSection?.let { showCoversAndRemixes(it) }
                            homePage.value = nextSectionsResponse.copy(
                                chips = homePage.value?.chips,
                                sections = (homePage.value?.sections.orEmpty() + nextSectionsResponse.sections).mapNotNull { section ->
                                    if (section == nextCnrSection) return@mapNotNull null
                                    if (section.isRemovedFromHome()) return@mapNotNull null
                                    val filteredItems = section.items.filterExplicit(hideExplicit).filterVideoSongs(hideVideoSongs).filterYoutubeShorts(hideYoutubeShorts)
                                    if (filteredItems.isEmpty()) null else section.copy(items = filteredItems)
                                }
                            )
                            
                            hasQuickPicks = nextSectionsResponse.sections.any { it.title.equals("Quick picks", ignoreCase = true) }
                            currentContinuation = nextSectionsResponse.continuation
                            fetchCount++
                        }
                    }
                }.onFailure { reportException(it) }
            }
            launch(Dispatchers.IO) {
                YouTube.explore().onSuccess { page ->
                    explorePage.value = page.copy(
                        newReleaseAlbums = page.newReleaseAlbums.filterExplicit(hideExplicit)
                    )
                }.onFailure { reportException(it) }
            }
            if (YouTube.cookie != null) {
                launch(Dispatchers.IO) { loadAccountPlaylists() }
            }

            // Tras dar prioridad a home/explore: enriquece picks y lanza lo pesado
            launch(Dispatchers.IO) { enrichQuickPicksFromNetwork() }
            launch(Dispatchers.IO) {
                delay(extrasDelayMs)
                loadSimilarRecommendations()
            }
            launch(Dispatchers.IO) {
                delay(extrasDelayMs)
                getDailyDiscover()
            }
            communityJob?.cancel()
            communityJob = viewModelScope.launch(Dispatchers.IO) {
                delay(extrasDelayMs)
                getCommunityPlaylists()
            }
        }

        // Update combined YT items once all network data has settled
        allYtItems.value = similarRecommendations.value?.flatMap { it.items }.orEmpty() +
                homePage.value?.sections?.flatMap { it.items }.orEmpty()
    }

    private suspend fun load(isStartup: Boolean = false) {
        val t0 = System.currentTimeMillis()
        if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "========================================")
        if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "load() START — isLoading=true")

        isLoading.value = true

        // Phase 1: Local DB only — UI renders immediately after this
        loadLocalDataPhase()
        isLoading.value = false
        if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "load() Phase1 complete at ${System.currentTimeMillis() - t0}ms — isLoading=false — quickPicks=${quickPicks.value?.size} items")
        if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", ">>> UI should now show Quick Picks at this point <<<")

        // Si la app abre en otra pantalla (p. ej. Biblioteca), lo de internet de Inicio espera su turno
        if (isStartup &&
            context.dataStore.get(DefaultOpenTabKey).toEnum(NavigationTab.HOME) != NavigationTab.HOME
        ) {
            delay(App.STARTUP_EXTRAS_DELAY_MS)
        }

        // Phase 2: All network sections in parallel — streams in progressively
        loadNetworkDataPhase(if (isStartup) App.STARTUP_EXTRAS_DELAY_MS else 0L)
        if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "load() Phase2 complete at ${System.currentTimeMillis() - t0}ms — total load done")
        if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "========================================")
    }

    private val _isLoadingMore = MutableStateFlow(false)
    /** Muestra la sección "covers y remixes" respetando los filtros del usuario. */
    private fun showCoversAndRemixes(section: HomePage.Section) {
        val items = section.items
            .filterExplicit(context.dataStore.get(HideExplicitKey, false))
            .filterVideoSongs(context.dataStore.get(HideVideoSongsKey, false))
        // La sección solo dibuja canciones
        if (items.any { it is com.music.innertube.models.SongItem }) {
            coversAndRemixes.value = section.copy(items = items)
        }
    }

    private suspend fun loadFallbackCoversAndRemixes() {
        YouTube.searchSummary("music covers and remixes").onSuccess { result ->
            // Sin filtrar por el título del bloque: cambia con el idioma
            val songs = result.summaries.flatMap { it.items }
                .filterIsInstance<com.music.innertube.models.SongItem>()
                .filter { it.musicVideoType?.contains("PODCAST", ignoreCase = true) != true }
                .filter { (it.duration ?: 0) < 600 }
                .distinctBy { it.id }
                .shuffled()
                .take(20)
            showCoversAndRemixes(
                HomePage.Section(
                    title = context.getString(R.string.covers_and_remixes),
                    label = null,
                    thumbnail = null,
                    endpoint = null,
                    items = songs,
                )
            )
        }.onFailure { reportException(it) }
    }

    fun loadMoreYouTubeItems(continuation: String?) {
        if (continuation == null || _isLoadingMore.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isLoadingMore.value = true
            val hideExplicit = context.dataStore.get(HideExplicitKey, false)
            val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
            val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)
            val nextSections = YouTube.home(continuation).getOrNull() ?: run {
                _isLoadingMore.value = false
                return@launch
            }

            val cnrSection = nextSections.sections.find { it.title.contains("cover", true) && it.title.contains("remix", true) }
            cnrSection?.let { showCoversAndRemixes(it) }
            homePage.value = nextSections.copy(
                chips = homePage.value?.chips,
                sections = (homePage.value?.sections.orEmpty() + nextSections.sections).mapNotNull { section ->
                    if (section == cnrSection) return@mapNotNull null
                    if (section.isRemovedFromHome()) return@mapNotNull null
                    val filteredItems = section.items.filterExplicit(hideExplicit).filterVideoSongs(hideVideoSongs).filterYoutubeShorts(hideYoutubeShorts)
                    if (filteredItems.isEmpty()) null else section.copy(items = filteredItems)
                }
            )
            _isLoadingMore.value = false
        }
    }

    fun toggleChip(chip: HomePage.Chip?) {
        if (chip == null || chip == selectedChip.value && previousHomePage.value != null) {
            homePage.value = previousHomePage.value
            previousHomePage.value = null
            selectedChip.value = null
            return
        }

        if (selectedChip.value == null) {
            previousHomePage.value = homePage.value
        }

        viewModelScope.launch(Dispatchers.IO) {
            val hideExplicit = context.dataStore.get(HideExplicitKey, false)
            val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
            val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)
            val nextSections = YouTube.home(params = chip.endpoint?.params).getOrNull() ?: return@launch

            homePage.value = nextSections.copy(
                chips = homePage.value?.chips,
                sections = nextSections.sections.filterNot { it.isRemovedFromHome() }.map { section ->
                    section.copy(items = section.items.filterExplicit(hideExplicit).filterVideoSongs(hideVideoSongs).filterYoutubeShorts(hideYoutubeShorts))
                }
            )
            selectedChip.value = chip
        }
    }

    private suspend fun loadAccountPlaylists() {
        val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)
        YouTube.library("FEmusic_liked_playlists").completed().onSuccess {
            accountPlaylists.value = it.items.filterIsInstance<PlaylistItem>()
                .filterNot { it.id == "SE" }
                .filterYoutubeShorts(hideYoutubeShorts)
        }.onFailure {
            reportException(it)
        }
    }

    fun refresh() {
        if (isRefreshing.value) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                isRefreshing.value = true
                load()
            } finally {
                isRefreshing.value = false
            }
        }
        // Run sync when user manually refreshes
        viewModelScope.launch(Dispatchers.IO) {
            syncUtils.tryAutoSync()
        }
    }

    init {

        viewModelScope.launch(Dispatchers.IO) {
            if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "init: ViewModel created — waiting for cookie")
            val cookie = context.dataStore.data.map { it[InnerTubeCookieKey] }.firstOrNull()
            if (!cookie.isNullOrEmpty()) {
                YouTube.cookie = cookie
            }
            val tInit = System.currentTimeMillis()
            load(isStartup = true)
            if (BuildConfig.DEBUG) android.util.Log.d("QP_TIMING", "init: load() fully completed in ${System.currentTimeMillis() - tInit}ms")
        }

        // Run sync in separate coroutine with cooldown to avoid blocking UI
        viewModelScope.launch(Dispatchers.IO) {
            syncUtils.tryAutoSync()
        }

        // Prepare wrapped data in background
        viewModelScope.launch(Dispatchers.IO) {
            showWrappedCard.collect { shouldShow ->
                if (shouldShow && !wrappedManager.state.value.isDataReady) {
                    try {
                        // El resumen anual es pesado: no se prepara mientras la app está abriendo
                        delay(App.STARTUP_EXTRAS_DELAY_MS)
                        wrappedManager.prepare()
                        val state = wrappedManager.state.first { it.isDataReady }
                        val trackMap = state.trackMap
                        if (trackMap.isNotEmpty()) {
                            val firstTrackId = trackMap.entries.first().value
                            wrappedAudioService.prepareTrack(firstTrackId)
                        }
                    } catch (e: Exception) {
                        reportException(e)
                    }
                }
            }
        }

        // Listen for cookie changes and reload account data
        viewModelScope.launch(Dispatchers.IO) {
            context.dataStore.data
                .map { it[InnerTubeCookieKey] }
                .collect { cookie ->
                    // Avoid processing if already processing
                    if (isProcessingAccountData) return@collect

                    // Always process cookie changes, even if same value (for logout/login scenarios)
                    lastProcessedCookie = cookie
                    isProcessingAccountData = true

                    try {
                        if (cookie != null && cookie.isNotEmpty()) {

                            // Update YouTube.cookie manually to ensure it's set
                            YouTube.cookie = cookie

                            // Fetch new account data
                            YouTube.accountInfo().onSuccess { info ->
                                accountName.value = info.name
                                accountImageUrl.value = info.thumbnailUrl
                            }.onFailure {
                                reportException(it)
                            }
                        } else {
                            accountName.value = "Guest"
                            accountImageUrl.value = null
                            accountPlaylists.value = null
                        }
                    } finally {
                        isProcessingAccountData = false
                    }
                }
        }

        // Listen for HideYoutubeShorts preference changes and reload account playlists instantly
        viewModelScope.launch(Dispatchers.IO) {
            context.dataStore.data
                .map { it[HideYoutubeShortsKey] ?: false }
                .distinctUntilChanged()
                .collect {
                    if (YouTube.cookie != null && accountPlaylists.value != null) {
                        loadAccountPlaylists()
                    }
                }
        }
    }
}

/** Secciones de YouTube que esta app no muestra en Home: "Listen again" y "Station / Listen together". */
private fun HomePage.Section.isRemovedFromHome(): Boolean =
    title.equals("Listen again", ignoreCase = true) ||
        title.equals("Listen together", ignoreCase = true) ||
        label.equals("Station", ignoreCase = true)

/** Descarta las listas hechas por YouTube (incluidas radios y álbumes). */
private fun PlaylistItem.isFromCommunity(): Boolean =
    author?.name !in listOf("YouTube Music", "YouTube", "Playlist") &&
        !id.startsWith("RD") &&
        !id.startsWith("OLAK")
