/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.lyrics

import android.content.Context
import android.util.LruCache

import com.gracie.music.constants.LyricsPrioritizeSyncAccuracyKey
import com.gracie.music.constants.LyricsProviderOrderKey
import com.gracie.music.constants.PreferredLyricsProvider
import com.gracie.music.constants.PreferredLyricsProviderKey
import com.gracie.music.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import com.gracie.music.localmedia.isLocalMediaId
import com.gracie.music.extensions.toEnum
import com.gracie.music.models.MediaMetadata
import com.gracie.music.utils.NetworkConnectivityObserver
import com.gracie.music.utils.dataStore
import com.gracie.music.utils.reportException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LyricsHelper
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val networkConnectivity: NetworkConnectivityObserver,
) {
    /**
     * Resolves the ordered list of lyrics providers from the user's saved priority order.
     * Falls back to migrating the legacy [PreferredLyricsProvider] enum if the new order
     * preference has not been written yet, ensuring a smooth upgrade for existing users.
     */
    private suspend fun resolveLyricsProviders(): List<LyricsProvider> {
        val preferences = context.dataStore.data.first()
        val orderString = preferences[LyricsProviderOrderKey].orEmpty()

        if (orderString.isNotBlank()) {
            // Los proveedores nuevos que no estén en el orden guardado van al final.
            val saved = LyricsProviderRegistry.deserializeProviderOrder(orderString)
            val complete = saved + LyricsProviderRegistry.getDefaultProviderOrder().filter { it !in saved }
            return complete.mapNotNull { LyricsProviderRegistry.getProviderByName(it) }
        }

        // Migration path: place the old preferred provider first in the default order
        val preferredEnum = preferences[PreferredLyricsProviderKey]
            .toEnum(PreferredLyricsProvider.PAXSENIX)
        val preferredName = LyricsProviderRegistry.getProviderNameForEnum(preferredEnum)
        val defaultOrder = LyricsProviderRegistry.getDefaultProviderOrder()
        val migratedOrder = listOf(preferredName) + defaultOrder.filter { it != preferredName }
        return migratedOrder.mapNotNull { LyricsProviderRegistry.getProviderByName(it) }
    }



    private val cache = LruCache<String, List<LyricsResult>>(MAX_CACHE_SIZE)
    // Búsquedas manuales (terminadas o en curso): aparte, para poder borrarlas al volver a buscar
    private val searchCache = LruCache<String, ManualSearch>(MAX_CACHE_SIZE)
    private var currentSearch: ManualSearch? = null

    private data class SearchState(val results: List<LyricsResult> = emptyList(), val done: Boolean = false)

    private class ManualSearch {
        val state = MutableStateFlow(SearchState())
        lateinit var job: Job

        /** En curso, o terminada con resultados. Una cortada o vacía se repite. */
        val isReusable: Boolean
            get() = !job.isCancelled && (!state.value.done || state.value.results.isNotEmpty())
    }

    private val helperScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeFetches = mutableMapOf<String, Deferred<LyricsWithProvider>>()
    private val fetchesMutex = Mutex()

    private val _cacheClearCount = MutableStateFlow(0)

    /** Sube cada vez que se borra el caché de letras; la precarga lo escucha para volver a buscar. */
    val cacheClearCount: StateFlow<Int> = _cacheClearCount.asStateFlow()

    /** Vacía el caché en memoria y olvida las búsquedas en curso, para que se busque de nuevo. */
    suspend fun clearCache() {
        cache.evictAll()
        clearSearches()
        fetchesMutex.withLock { activeFetches.clear() }
        _cacheClearCount.value = _cacheClearCount.value + 1
    }

    /** Borra del caché solo la letra de esta canción y cancela su búsqueda en curso, si la hay. */
    suspend fun clearCache(mediaId: String) {
        cache.remove(mediaId)
        clearSearches()
        fetchesMutex.withLock { activeFetches.remove(mediaId)?.cancel() }
    }

    private fun clearSearches() = synchronized(searchCache) {
        currentSearch?.job?.cancel()
        currentSearch = null
        searchCache.evictAll()
    }

    /** Calidad real de una letra, y la letra ya limpia si sus tiempos estaban rotos. */
    private fun rate(lyrics: String, durationSec: Int): LyricsQuality.Result {
        val result = LyricsQuality.analyze(lyrics, durationSec)
        return if (result.tier == LyricsQuality.WORD && hasSyllables(result.lyrics)) {
            result.copy(tier = LyricsQuality.SYLLABLE)
        } else {
            result
        }
    }

    /**
     * Para descargas y precarga: prueba los proveedores UNO A UNO en el orden configurado y se
     * queda con la MEJOR letra válida; el orden solo desempata. Texto sin tiempos (o con tiempos
     * rotos) solo se usa si nadie la trae sincronizada. Con "priorizar precisión" apagado vale la
     * primera sincronizada.
     */
    suspend fun getLyricsInProviderOrder(mediaMetadata: MediaMetadata): LyricsWithProvider {
        cache.get(mediaMetadata.id)?.firstOrNull()?.let {
            return LyricsWithProvider(it.lyrics, it.providerName)
        }
        val isNetworkAvailable = try {
            networkConnectivity.isCurrentlyConnected()
        } catch (e: Exception) {
            true
        }
        if (!isNetworkAvailable) return LyricsWithProvider(LYRICS_NOT_FOUND, "Unknown")

        val prioritizeSync = context.dataStore.data.first()[LyricsPrioritizeSyncAccuracyKey] ?: true
        var best: LyricsResult? = null
        var bestTier = LyricsQuality.NONE
        var searchEnd = Long.MAX_VALUE
        for (provider in resolveLyricsProviders()) {
            if (System.currentTimeMillis() >= searchEnd) break
            val needsVideoId = provider === YouTubeLyricsProvider ||
                provider === YouTubeSubtitleLyricsProvider
            if (!provider.isEnabled(context) || (needsVideoId && mediaMetadata.id.isLocalMediaId())) continue
            val found = try {
                withTimeoutOrNull(
                    if (provider === YouLyPlusLyricsProvider) YOULYPLUS_FETCH_TIMEOUT_MS
                    else PROVIDER_FETCH_TIMEOUT_MS
                ) {
                    provider.getLyrics(
                        mediaMetadata.id,
                        mediaMetadata.title,
                        mediaMetadata.artists.joinToString { it.name },
                        mediaMetadata.duration,
                        mediaMetadata.album?.title,
                    ).onFailure { reportException(it) }
                        .getOrNull()
                        ?.takeIf { it.isNotBlank() && it != LYRICS_NOT_FOUND }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                reportException(e)
                null
            }
            if (found != null) {
                val rated = rate(found, mediaMetadata.duration)
                if (rated.tier > bestTier) {
                    val firstSynced = bestTier < LyricsQuality.LINE && rated.tier >= LyricsQuality.LINE
                    val firstOfAll = bestTier == LyricsQuality.NONE
                    best = LyricsResult(provider.name, rated.lyrics)
                    bestTier = rated.tier
                    if (bestTier == LyricsQuality.SYLLABLE || (!prioritizeSync && bestTier >= LyricsQuality.LINE)) break
                    if (firstSynced) {
                        searchEnd = System.currentTimeMillis() + PRELOAD_SYLLABLE_SEARCH_MS
                    } else if (firstOfAll) {
                        searchEnd = System.currentTimeMillis() + PRELOAD_PLAIN_SEARCH_MS
                    }
                }
            }
        }
        val result = best ?: return LyricsWithProvider(LYRICS_NOT_FOUND, "Unknown")
        cache.put(mediaMetadata.id, listOf(result))
        return LyricsWithProvider(result.lyrics, result.providerName)
    }

    fun isOnline(): Boolean = try {
        networkConnectivity.isCurrentlyConnected()
    } catch (e: Exception) {
        true
    }

    /** Ya trae sílabas: no hay nada mejor que buscar. */
    fun hasBestSync(lyrics: String): Boolean = hasSyllables(lyrics)

    /** ¿[candidate] es mejor que [current]? Sílaba > palabra > línea > sin tiempos o rota. */
    fun isBetterSynced(candidate: String, current: String): Boolean =
        rate(candidate, 0).tier > rate(current, 0).tier

    /** ¿Está sincronizada y con tiempos que sirven? */
    fun isValidSynced(lyrics: String, durationSec: Int): Boolean =
        rate(lyrics, durationSec).tier >= LyricsQuality.LINE

    /** La letra sin los tiempos rotos (00:00 y similares); si están bien, igual que llegó. */
    fun withoutBrokenTiming(lyrics: String, durationSec: Int): String =
        rate(lyrics, durationSec).lyrics.ifEmpty { lyrics }

    private fun hasSyllables(lyrics: String): Boolean = try {
        LyricsUtils.hasProviderSyllables(lyrics)
    } catch (e: Exception) {
        reportException(e)
        false
    }

    suspend fun getLyrics(mediaMetadata: MediaMetadata): LyricsWithProvider {
        // No cancelamos currentSearch aquí: ese trabajo es la búsqueda manual de letras,
        // y la precarga en segundo plano la cortaba a la mitad.
        val cached = cache.get(mediaMetadata.id)?.firstOrNull()
        if (cached != null) {
            return LyricsWithProvider(cached.lyrics, cached.providerName)
        }

        // Check network connectivity before making network requests
        // Use synchronous check as fallback if flow doesn't emit
        val isNetworkAvailable = try {
            networkConnectivity.isCurrentlyConnected()
        } catch (e: Exception) {
            // If network check fails, try to proceed anyway
            true
        }
        
        if (!isNetworkAvailable) {
            // Still proceed but return not found to avoid hanging
            return LyricsWithProvider(LYRICS_NOT_FOUND, "Unknown")
        }

        val cacheKey = mediaMetadata.id
        val deferred = fetchesMutex.withLock {
            activeFetches.getOrPut(cacheKey) {
                helperScope.async {
                    val preferences = context.dataStore.data.first()
                    val prioritizeSync = preferences[LyricsPrioritizeSyncAccuracyKey] ?: true
                    
                    val providers = resolveLyricsProviders()
                    
                    val channel = kotlinx.coroutines.channels.Channel<Triple<Int, String, String>>(kotlinx.coroutines.channels.Channel.UNLIMITED)
                    
                    // Genius solo da texto sin tiempos: no entra en la carrera, se usa de último recurso
                    // (más abajo) si ningún otro proveedor encontró letra.
                    val jobs = providers.mapIndexedNotNull { index, provider ->
                        if (provider === GeniusLyricsProvider) return@mapIndexedNotNull null
                        // Los proveedores de YouTube buscan por id de video: no aplican a archivos locales.
                        val needsVideoId = provider === YouTubeLyricsProvider ||
                            provider === YouTubeSubtitleLyricsProvider
                        if (provider.isEnabled(context) && !(needsVideoId && mediaMetadata.id.isLocalMediaId())) {
                            launch {
                                try {
                                    // Si un proveedor tarda más de 3,5 s, se sigue sin él.
                                    withTimeoutOrNull(
                                        if (provider === YouLyPlusLyricsProvider) YOULYPLUS_FETCH_TIMEOUT_MS
                                        else PROVIDER_FETCH_TIMEOUT_MS
                                    ) {
                                        val result = provider.getLyrics(
                                            mediaMetadata.id,
                                            mediaMetadata.title,
                                            mediaMetadata.artists.joinToString { it.name },
                                            mediaMetadata.duration,
                                            mediaMetadata.album?.title,
                                        )
                                        result.onSuccess { lyrics ->
                                            if (lyrics.isNotBlank() && lyrics != LYRICS_NOT_FOUND) {
                                                channel.send(Triple(index, provider.name, lyrics))
                                            }
                                        }.onFailure {
                                            reportException(it)
                                        }
                                    }
                                } catch (e: Exception) {
                                    reportException(e)
                                }
                            }
                        } else null
                    }

                    launch {
                        kotlinx.coroutines.joinAll(*jobs.toTypedArray())
                        channel.close()
                    }

                    var bestLyrics = LYRICS_NOT_FOUND
                    var bestProvider = "Unknown"
                    var bestScore = LyricsQuality.NONE
                    var bestIndex = Int.MAX_VALUE
                    // Con "priorizar precisión" apagado, cualquier sincronizada válida vale lo mismo.
                    val topScore = if (prioritizeSync) LyricsQuality.SYLLABLE else LyricsQuality.LINE

                    try {
                        val hardDeadline = System.currentTimeMillis() + 5000L
                        var deadline = hardDeadline

                        while (System.currentTimeMillis() < deadline) {
                            val remainingTime = (deadline - System.currentTimeMillis()).coerceAtLeast(1L)
                            val item = withTimeoutOrNull(remainingTime) {
                                channel.receiveCatching()
                            } ?: break

                            val triple = item.getOrNull() ?: break
                            val (index, providerName, lyrics) = triple

                            val rated = rate(lyrics, mediaMetadata.duration)
                            val score = minOf(rated.tier, topScore)
                            if (score == LyricsQuality.NONE) continue
                            val improved = score > bestScore
                            if (improved || (score == bestScore && index < bestIndex)) {
                                bestLyrics = rated.lyrics
                                bestProvider = providerName
                                bestScore = score
                                bestIndex = index
                            }
                            if (bestScore == topScore && bestIndex == 0) break
                            if (improved) {
                                // Se espera un poco por si otro la trae mejor. Con texto plano no se
                                // acorta la espera: hay que dar tiempo a las sincronizadas.
                                val now = System.currentTimeMillis()
                                deadline = when {
                                    score == LyricsQuality.SYLLABLE -> minOf(deadline, now + 400L)
                                    score == LyricsQuality.WORD -> minOf(hardDeadline, now + SYLLABLE_WAIT_MS)
                                    score == LyricsQuality.LINE ->
                                        minOf(hardDeadline, now + if (prioritizeSync) LINE_WAIT_MS else 500L)
                                    else -> deadline
                                }
                            }
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        reportException(e)
                    } finally {
                        jobs.forEach { it.cancel() }
                        channel.close()
                    }

                    // Último recurso: Genius (texto sin sincronizar), solo si nadie más encontró letra.
                    if (bestLyrics == LYRICS_NOT_FOUND &&
                        GeniusLyricsProvider in providers &&
                        GeniusLyricsProvider.isEnabled(context)
                    ) {
                        try {
                            withTimeoutOrNull(GENIUS_FETCH_TIMEOUT_MS) {
                                GeniusLyricsProvider.getLyrics(
                                    mediaMetadata.id,
                                    mediaMetadata.title,
                                    mediaMetadata.artists.joinToString { it.name },
                                    mediaMetadata.duration,
                                    mediaMetadata.album?.title,
                                ).onSuccess { lyrics ->
                                    if (lyrics.isNotBlank() && lyrics != LYRICS_NOT_FOUND) {
                                        bestLyrics = withoutBrokenTiming(lyrics, mediaMetadata.duration)
                                        bestProvider = GeniusLyricsProvider.name
                                    }
                                }.onFailure { reportException(it) }
                            }
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            reportException(e)
                        }
                    }

                    if (bestLyrics != LYRICS_NOT_FOUND) {
                        cache.put(cacheKey, listOf(LyricsResult(bestProvider, bestLyrics)))
                    }
                    LyricsWithProvider(bestLyrics, bestProvider)
                }
            }
        }

        return try {
            deferred.await()
        } finally {
            fetchesMutex.withLock {
                activeFetches.remove(cacheKey)
            }
        }
    }

    // Lo último que se buscó a mano en cada canción, mientras la app siga abierta
    private val manualQueries = mutableMapOf<String, Pair<String, String>>()

    fun rememberQuery(mediaId: String, songTitle: String, songArtists: String) {
        manualQueries[mediaId] = songTitle to songArtists
    }

    /** Título y artista de la última búsqueda manual de esta canción, o null si no hubo. */
    fun rememberedQuery(mediaId: String): Pair<String, String>? = manualQueries[mediaId]

    /** Olvida la búsqueda manual guardada de esta canción y texto, para pedirla otra vez. */
    fun forgetSearch(mediaId: String, songTitle: String, songArtists: String) {
        synchronized(searchCache) {
            searchCache.remove("$mediaId|$songArtists|$songTitle")?.job?.cancel()
        }
    }

    /**
     * Búsqueda manual. Sigue sola aunque se cierre la ventana o se elija un resultado: al volver
     * a abrirla salen al momento los que ya llegaron y se sigue esperando a los que faltan.
     */
    suspend fun getAllLyrics(
        mediaId: String,
        songTitle: String,
        songArtists: String,
        duration: Int,
        album: String? = null,
        callback: (LyricsResult) -> Unit,
    ) {
        val key = "$mediaId|$songArtists|$songTitle"
        var search = synchronized(searchCache) { searchCache.get(key)?.takeIf { it.isReusable } }

        if (search == null) {
            val isNetworkAvailable = try {
                networkConnectivity.isCurrentlyConnected()
            } catch (e: Exception) {
                // If network check fails, try to proceed anyway
                true
            }
            if (!isNetworkAvailable) return

            val providers = resolveLyricsProviders()
            search = synchronized(searchCache) {
                currentSearch?.job?.cancel()
                startSearch(providers, mediaId, songTitle, songArtists, duration, album).also {
                    currentSearch = it
                    searchCache.put(key, it)
                }
            }
        }

        var sent = 0
        search.state.first { state ->
            state.results.drop(sent).forEach(callback)
            sent = state.results.size
            state.done
        }
    }

    private fun startSearch(
        providers: List<LyricsProvider>,
        mediaId: String,
        songTitle: String,
        songArtists: String,
        duration: Int,
        album: String?,
    ): ManualSearch {
        val search = ManualSearch()
        search.job = helperScope.launch {
            // Todos los proveedores buscan a la vez, cada uno guarda sus resultados en su propio canal.
            val enabled = providers.filter { it.isEnabled(context) }
            val channels = enabled.map {
                kotlinx.coroutines.channels.Channel<LyricsResult>(kotlinx.coroutines.channels.Channel.UNLIMITED)
            }
            enabled.forEachIndexed { i, provider ->
                launch {
                    try {
                        // Si un proveedor tarda demasiado, se sigue con los de abajo.
                        withTimeoutOrNull(PROVIDER_TIMEOUT_MS) {
                            provider.getAllLyrics(mediaId, songTitle, songArtists, duration, album) { lyrics ->
                                channels[i].trySend(LyricsResult(provider.name, withoutBrokenTiming(lyrics, duration)))
                            }
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Catch network-related exceptions like UnresolvedAddressException
                        reportException(e)
                    } finally {
                        channels[i].close()
                    }
                }
            }
            // Se muestran en el orden de prioridad: los de un proveedor solo salen
            // cuando los de los proveedores de arriba ya terminaron de salir.
            for (channel in channels) {
                for (result in channel) {
                    // Un mismo proveedor a veces trae dos veces la misma letra.
                    search.state.update {
                        if (result in it.results) it else it.copy(results = it.results + result)
                    }
                }
            }
        }
        // También si se corta: así quien esté esperando no se queda colgado.
        search.job.invokeOnCompletion { search.state.update { it.copy(done = true) } }
        return search
    }

    companion object {
        private const val MAX_CACHE_SIZE = 3
        private const val PROVIDER_TIMEOUT_MS = 15_000L
        private const val PROVIDER_FETCH_TIMEOUT_MS = 3_500L
        // Genius hace dos peticiones (buscar y descargar la página): necesita algo más de tiempo.
        private const val GENIUS_FETCH_TIMEOUT_MS = 5_000L
        // Cuánto se espera una letra por sílabas cuando ya hay una por palabra.
        private const val SYLLABLE_WAIT_MS = 1_500L
        // Cuánto se espera algo mejor cuando lo primero que llega es una letra por línea.
        private const val LINE_WAIT_MS = 2_000L
        // En la precarga: cuánto se sigue buscando una sincronizada si solo hay texto plano.
        private const val PRELOAD_PLAIN_SEARCH_MS = 30_000L
        // En la precarga (sin prisa): cuánto se sigue buscando sílabas tras la primera letra.
        private const val PRELOAD_SYLLABLE_SEARCH_MS = 8_000L
        // YouLyPlus (varios servidores) suele tardar más.
        private const val YOULYPLUS_FETCH_TIMEOUT_MS = 4_800L
    }
}

data class LyricsResult(
    val providerName: String,
    val lyrics: String,
)

data class LyricsWithProvider(
    val lyrics: String,
    val provider: String,
)