/**
 * vivimusic Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.music.vivi.lyrics

import android.content.Context
import android.util.LruCache

import com.music.vivi.constants.LyricsPrioritizeSyncAccuracyKey
import com.music.vivi.constants.LyricsProviderOrderKey
import com.music.vivi.constants.PreferredLyricsProvider
import com.music.vivi.constants.PreferredLyricsProviderKey
import com.music.vivi.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import com.music.vivi.localmedia.isLocalMediaId
import com.music.vivi.extensions.toEnum
import com.music.vivi.models.MediaMetadata
import com.music.vivi.utils.NetworkConnectivityObserver
import com.music.vivi.utils.dataStore
import com.music.vivi.utils.reportException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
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
    private var currentLyricsJob: Job? = null

    private val helperScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeFetches = mutableMapOf<String, Deferred<LyricsWithProvider>>()
    private val fetchesMutex = Mutex()

    private val _cacheClearCount = MutableStateFlow(0)

    /** Sube cada vez que se borra el caché de letras; la precarga lo escucha para volver a buscar. */
    val cacheClearCount: StateFlow<Int> = _cacheClearCount.asStateFlow()

    /** Vacía el caché en memoria y olvida las búsquedas en curso, para que se busque de nuevo. */
    suspend fun clearCache() {
        cache.evictAll()
        fetchesMutex.withLock { activeFetches.clear() }
        _cacheClearCount.value = _cacheClearCount.value + 1
    }

    /** Borra del caché solo la letra de esta canción y cancela su búsqueda en curso, si la hay. */
    suspend fun clearCache(mediaId: String) {
        cache.remove(mediaId)
        fetchesMutex.withLock { activeFetches.remove(mediaId)?.cancel() }
    }

    /**
     * Para la precarga en segundo plano: prueba los proveedores UNO A UNO, en el orden que la
     * persona configuró, y se queda con la primera letra que encuentre. Única excepción: con
     * "priorizar precisión" activado, sigue un rato más por si otro proveedor la trae por sílabas
     * o, en su defecto, con una sincronía mejor que la primera.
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
        var fallback: LyricsResult? = null
        var syllableSearchEnd = Long.MAX_VALUE
        for (provider in resolveLyricsProviders()) {
            if (System.currentTimeMillis() >= syllableSearchEnd) break
            val needsVideoId = provider === YouTubeLyricsProvider ||
                provider === YouTubeSubtitleLyricsProvider
            if (!provider.isEnabled(context) || (needsVideoId && mediaMetadata.id.isLocalMediaId())) continue
            val found = try {
                withTimeoutOrNull(
                    if (provider === YouLyPlusLyricsProvider || provider === LyricsifyLyricsProvider) YOULYPLUS_FETCH_TIMEOUT_MS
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
                if (!prioritizeSync || hasSyllables(found)) {
                    cache.put(mediaMetadata.id, listOf(LyricsResult(provider.name, found)))
                    return LyricsWithProvider(found, provider.name)
                }
                val best = fallback
                if (best == null) {
                    fallback = LyricsResult(provider.name, found)
                    syllableSearchEnd = System.currentTimeMillis() + PRELOAD_SYLLABLE_SEARCH_MS
                } else if (syncRank(found) > syncRank(best.lyrics)) {
                    // Por palabra gana a por línea, y por línea a texto sin tiempos.
                    fallback = LyricsResult(provider.name, found)
                }
            }
        }
        val first = fallback ?: return LyricsWithProvider(LYRICS_NOT_FOUND, "Unknown")
        cache.put(mediaMetadata.id, listOf(first))
        return LyricsWithProvider(first.lyrics, first.providerName)
    }

    fun isOnline(): Boolean = try {
        networkConnectivity.isCurrentlyConnected()
    } catch (e: Exception) {
        true
    }

    /** Ya trae sílabas: no hay nada mejor que buscar. */
    fun hasBestSync(lyrics: String): Boolean = hasSyllables(lyrics)

    /** ¿[candidate] está mejor sincronizada que [current]? Sílaba > palabra > línea > sin tiempos. */
    fun isBetterSynced(candidate: String, current: String): Boolean {
        fun rank(lyrics: String) = if (hasSyllables(lyrics)) 3 else syncRank(lyrics)
        return rank(candidate) > rank(current)
    }

    private fun syncRank(lyrics: String): Int = try {
        when (LyricsUtils.getSyncType(lyrics)) {
            LyricsUtils.SyncType.WORD -> 2
            LyricsUtils.SyncType.LINE -> 1
            LyricsUtils.SyncType.NONE -> 0
        }
    } catch (e: Exception) {
        reportException(e)
        0
    }

    private fun hasSyllables(lyrics: String): Boolean = try {
        LyricsUtils.hasProviderSyllables(lyrics)
    } catch (e: Exception) {
        reportException(e)
        false
    }

    suspend fun getLyrics(mediaMetadata: MediaMetadata): LyricsWithProvider {
        // No cancelamos currentLyricsJob aquí: ese trabajo es la búsqueda manual de letras,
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
                                        if (provider === YouLyPlusLyricsProvider || provider === LyricsifyLyricsProvider) YOULYPLUS_FETCH_TIMEOUT_MS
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
                    var bestSyncType = LyricsUtils.SyncType.NONE
                    var bestIndex = Int.MAX_VALUE
                    var bestHasSyllables = false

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

                            if (!prioritizeSync) {
                                if (index < bestIndex) {
                                    bestLyrics = lyrics
                                    bestProvider = providerName
                                    bestIndex = index
                                    if (index == 0) break
                                    deadline = minOf(deadline, System.currentTimeMillis() + 500L)
                                }
                            } else {
                                val syncType = try {
                                    LyricsUtils.getSyncType(lyrics)
                                } catch (e: Exception) {
                                    reportException(e)
                                    LyricsUtils.SyncType.NONE
                                }

                                if (syncType == LyricsUtils.SyncType.WORD) {
                                    // Por sílaba gana a por palabra; a igualdad, el orden de proveedores.
                                    val syllables = hasSyllables(lyrics)
                                    val isFirstWord = bestSyncType != LyricsUtils.SyncType.WORD
                                    val isBetter = isFirstWord ||
                                        (syllables && !bestHasSyllables) ||
                                        (syllables == bestHasSyllables && index < bestIndex)
                                    if (isBetter) {
                                        bestLyrics = lyrics
                                        bestProvider = providerName
                                        bestSyncType = syncType
                                        bestIndex = index
                                        bestHasSyllables = syllables
                                    }
                                    if (bestHasSyllables) {
                                        if (bestIndex == 0) break
                                        deadline = minOf(deadline, System.currentTimeMillis() + 400L)
                                    } else if (isFirstWord) {
                                        // Se espera un poco por si otro proveedor la trae por sílabas.
                                        deadline = minOf(hardDeadline, System.currentTimeMillis() + SYLLABLE_WAIT_MS)
                                    }
                                } else if (syncType == LyricsUtils.SyncType.LINE) {
                                    val isBetter = bestSyncType == LyricsUtils.SyncType.NONE ||
                                        (bestSyncType == LyricsUtils.SyncType.LINE && index < bestIndex)
                                    if (isBetter) {
                                        bestLyrics = lyrics
                                        bestProvider = providerName
                                        bestSyncType = syncType
                                        bestIndex = index
                                    }
                                    if (bestSyncType == LyricsUtils.SyncType.LINE) {
                                        // Se espera por si otro proveedor la trae por palabra o sílaba.
                                        deadline = minOf(deadline, System.currentTimeMillis() + LINE_WAIT_MS)
                                    }
                                } else {
                                    if (bestLyrics == LYRICS_NOT_FOUND) {
                                        bestLyrics = lyrics
                                        bestProvider = providerName
                                        bestSyncType = syncType
                                        bestIndex = index
                                        deadline = minOf(deadline, System.currentTimeMillis() + 1200L)
                                    } else if (bestSyncType == LyricsUtils.SyncType.NONE && index < bestIndex) {
                                        bestLyrics = lyrics
                                        bestProvider = providerName
                                        bestIndex = index
                                    }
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
                                        bestLyrics = lyrics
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

    suspend fun getAllLyrics(
        mediaId: String,
        songTitle: String,
        songArtists: String,
        duration: Int,
        album: String? = null,
        callback: (LyricsResult) -> Unit,
    ) {
        currentLyricsJob?.cancel()

        val cacheKey = "$songArtists-$songTitle".replace(" ", "")
        cache.get(cacheKey)?.takeIf { it.isNotEmpty() }?.let { results ->
            results.forEach {
                callback(it)
            }
            return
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
            // Still try to proceed in case of false negative
            return
        }

        val allResult = mutableListOf<LyricsResult>()
        val providers = resolveLyricsProviders()
        currentLyricsJob = CoroutineScope(SupervisorJob()).launch {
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
                                channels[i].trySend(LyricsResult(provider.name, lyrics))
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
                    allResult += result
                    callback(result)
                }
            }
            // Solo se guarda si la búsqueda terminó completa y encontró algo;
            // así una búsqueda cortada o vacía no se queda guardada.
            if (isActive && allResult.isNotEmpty()) cache.put(cacheKey, allResult)
        }

        currentLyricsJob?.join()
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
        // En la precarga (sin prisa): cuánto se sigue buscando sílabas tras la primera letra.
        private const val PRELOAD_SYLLABLE_SEARCH_MS = 8_000L
        // YouLyPlus (varios servidores) y Lyricsify (varias páginas) suelen tardar más.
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