/**
 * Gracie Music
 * Busca el video de una canción. La búsqueda de coincidencias es la de Gracie Music;
 * las direcciones se piden con el módulo innertube de la app.
 * Licensed under GPL-3.0 | See git history for contributors
 */
package com.gracie.music.utils.videomode

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.ContentMetadata
import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import com.music.innertube.models.YouTubeClient
import com.music.innertube.models.response.PlayerResponse
import com.gracie.music.models.MediaMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

private const val TAG = "VideoMode"
private const val MAX_VIDEO_HEIGHT = 720
private const val MAX_DURATION_DIFF_SEC = 180

/** Con más diferencia, el audio de la canción quedaría desfasado del video. */
private const val SYNC_DURATION_DIFF_SEC = 3

private val counterpartCache = ConcurrentHashMap<String, String>()

data class VideoCandidate(val url: String, val userAgent: String, val cacheKey: String)

/** Videos ya vistos (canción -> claves de la caché), para poder verlos sin conexión. */
const val MUSIC_VIDEO_PREFS = "music_video_map"

/** Las direcciones de YouTube caducan: solo se reutilizan un rato. */
private const val STREAM_MEMORY_MS = 30 * 60 * 1000L

private val resolvedMemory = ConcurrentHashMap<String, Pair<Long, ResolvedVideo>>()

private val DISQUALIFIED_VARIANTS = listOf(
    "remix", "cover", "karaoke", "instrumental", "slowed", "reverb", "nightcore",
    "mashup", "reaction", "lyric", "lyrics", "lyrical", "status", "whatsapp", "teaser",
    "trailer", "behind the scenes", "tutorial", "parody", "unplugged", "acoustic",
    "lofi", "lo-fi", "8d audio", "jukebox", "full album", "non stop", "nonstop",
    "subtitulado", "sub espanol", "sub español", "traducida", "legendado",
    "commercial", "halftime", "concert", "sped up", "amv", "가사", "자막", "해석",
)

private fun normalizeText(text: String, stripPipeSuffix: Boolean = true): String =
    text.lowercase()
        .replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ")
        .let { if (stripPipeSuffix) it.replace(Regex("""\|.*$"""), " ") else it }
        .replace(Regex("""[^a-z0-9\s]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()

private fun isDisqualifiedVariant(trackTitle: String, candidateTitle: String): Boolean {
    val trackLower = trackTitle.lowercase()
    val candLower = candidateTitle.lowercase()
    return DISQUALIFIED_VARIANTS.any { variant ->
        candLower.contains(variant) && !trackLower.contains(variant)
    }
}

fun resolveAdaptiveVideoMaxHeight(context: Context): Int {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return MAX_VIDEO_HEIGHT
    val network = cm.activeNetwork ?: return 360
    val caps = cm.getNetworkCapabilities(network) ?: return 360
    val isMetered = cm.isActiveNetworkMetered
    val downKbps = caps.linkDownstreamBandwidthKbps

    return when {
        downKbps >= 5_000 -> 720
        !isMetered -> 720
        downKbps >= 2_000 -> 480
        else -> 360
    }.also {
        Timber.tag(TAG).d("Adaptive video maxHeight=${it}p (metered=$isMetered, downKbps=$downKbps)")
    }
}

suspend fun findMusicVideoId(mediaMetadata: MediaMetadata): String? =
    withContext(Dispatchers.IO) {
        counterpartCache[mediaMetadata.id]?.let { cached ->
            Timber.tag(TAG).d("Cache hit videoId=$cached for '${mediaMetadata.title}' (${mediaMetadata.id})")
            return@withContext cached
        }

        // Run official /next counterpart and fallback search in parallel to cut startup latency.
        coroutineScope {
            val counterpartDeferred = async {
                YouTube.musicVideoCounterpart(mediaMetadata.id)
                    .onFailure { Timber.tag(TAG).d(it, "Counterpart lookup failed for ${mediaMetadata.id}") }
                    .getOrNull()
            }
            val searchDeferred = async {
                searchMusicVideoId(mediaMetadata)
            }

            val officialCounterpart = counterpartDeferred.await()
            if (!officialCounterpart.isNullOrBlank()) {
                searchDeferred.cancel()
                counterpartCache[mediaMetadata.id] = officialCounterpart
                Timber.tag(TAG).d("Matched official counterpart videoId=$officialCounterpart for '${mediaMetadata.title}' (${mediaMetadata.id})")
                return@coroutineScope officialCounterpart
            }

            val matched = searchDeferred.await()
            if (!matched.isNullOrBlank()) {
                counterpartCache[mediaMetadata.id] = matched
            }
            matched
        }
    }

private suspend fun searchMusicVideoId(mediaMetadata: MediaMetadata): String? {
    val title = mediaMetadata.title.trim()
    if (title.isBlank()) return null

    val trackArtistIds = mediaMetadata.artists.mapNotNull { it.id }.toSet()
    val trackArtistNames = mediaMetadata.artists
        .map { normalizeText(it.name) }
        .filter { it.isNotBlank() }
        .toSet()
    val artistsQuery = mediaMetadata.artists.take(3).joinToString(" ") { it.name.trim() }
    val query = listOf(title, artistsQuery, "official video").filter { it.isNotBlank() }.joinToString(" ")

    val items = YouTube.search(query, YouTube.SearchFilter.FILTER_VIDEO)
        .onFailure { Timber.tag(TAG).d(it, "Music video search failed for '$query'") }
        .getOrNull()?.items.orEmpty()
        .filterIsInstance<SongItem>()
    if (items.isEmpty()) return null

    val coreTrackTitle = normalizeText(title)
    val trackWords = coreTrackTitle.split(" ").filter { it.length >= 2 }.toSet()
    val targetDuration = mediaMetadata.duration.takeIf { it > 0 }

    val best = items
        .mapIndexedNotNull { index, item ->
            if (item.id == mediaMetadata.id) return@mapIndexedNotNull item to 100
            if (isDisqualifiedVariant(title, item.title)) return@mapIndexedNotNull null

            val itemDuration = item.duration
            if (targetDuration != null && itemDuration != null && abs(itemDuration - targetDuration) > MAX_DURATION_DIFF_SEC) {
                return@mapIndexedNotNull null
            }

            val coreCandidateTitle = normalizeText(item.title)
            val fullCandidateTitle = normalizeText(item.title, stripPipeSuffix = false)
            val titleMatches = coreCandidateTitle == coreTrackTitle ||
                coreCandidateTitle.contains(coreTrackTitle) ||
                (trackWords.isNotEmpty() && trackWords.all { coreCandidateTitle.contains(it) })
            if (!titleMatches) return@mapIndexedNotNull null

            val artistIdMatch = trackArtistIds.isNotEmpty() &&
                item.artists.any { it.id != null && it.id in trackArtistIds }
            val artistNameMatch = trackArtistNames.isNotEmpty() &&
                item.artists.any { normalizeText(it.name) in trackArtistNames }
            val artistInTitle = trackArtistNames.any { it.length >= 3 && fullCandidateTitle.contains(it) }
            if (trackArtistNames.isNotEmpty() && !artistIdMatch && !artistNameMatch && !artistInTitle) {
                return@mapIndexedNotNull null
            }

            var score = 0
            if (coreCandidateTitle == coreTrackTitle) score += 8
            else if (coreCandidateTitle.contains(coreTrackTitle)) score += 4
            else score += 2
            if (artistIdMatch) score += 12
            if (artistNameMatch) score += 8
            if (artistInTitle && !artistIdMatch && !artistNameMatch) score += 2
            if (item.title.contains("official", ignoreCase = true)) score += 4
            if (item.title.contains("video", ignoreCase = true)) score += 2
            if (index < 3) score += (3 - index)
            if (targetDuration != null && itemDuration != null) {
                val diff = abs(itemDuration - targetDuration)
                if (diff <= 5) score += 3 else if (diff <= 20) score += 1
            }
            item to score
        }
        .maxByOrNull { it.second }

    Timber.tag(TAG).d(
        "Matched videoId=${best?.first?.id} ('${best?.first?.title}', score=${best?.second}) for '${mediaMetadata.title}' (${mediaMetadata.id})"
    )
    return best?.first?.id
}

/** [audioVideoId] no es null cuando hay que oír el audio del video para que vaya sincronizado. */
data class ResolvedVideo(val candidates: List<VideoCandidate>, val audioVideoId: String?)

private val NO_VIDEO = ResolvedVideo(emptyList(), null)

/** Olvida las direcciones guardadas de una canción (por ejemplo, si fallaron al reproducir). */
fun forgetVideo(songId: String) {
    resolvedMemory.keys.removeAll { it.substringBeforeLast('|') == songId }
}

/**
 * Busca el video de una canción. Reutiliza lo buscado hace poco (así la siguiente canción
 * ya está lista) y, si no hay conexión, usa el video guardado entero en la caché.
 */
suspend fun resolveVideo(context: Context, cache: Cache, metadata: MediaMetadata, maxHeight: Int): ResolvedVideo =
    withContext(Dispatchers.IO) {
        val memoryKey = "${metadata.id}|$maxHeight"
        resolvedMemory[memoryKey]
            ?.takeIf { System.currentTimeMillis() - it.first < STREAM_MEMORY_MS }
            ?.let { return@withContext it.second }

        val found = try {
            searchVideo(metadata, maxHeight)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "No se pudo buscar el video")
            NO_VIDEO
        }
        val prefs = context.getSharedPreferences(MUSIC_VIDEO_PREFS, Context.MODE_PRIVATE)
        if (found.candidates.isEmpty()) return@withContext offlineVideo(cache, prefs.getString(metadata.id, null))

        resolvedMemory[memoryKey] = System.currentTimeMillis() to found
        // Sin conexión solo vale un video que va con el audio normal de la canción
        if (found.audioVideoId == null) {
            val old = prefs.getString(metadata.id, null)?.split(',').orEmpty()
            val keys = (found.candidates.map { it.cacheKey } + old).distinct()
            prefs.edit().putString(metadata.id, keys.joinToString(",")).apply()
        }
        found
    }

private fun offlineVideo(cache: Cache, saved: String?): ResolvedVideo {
    val key = saved?.split(',')?.firstOrNull { key ->
        val length = ContentMetadata.getContentLength(cache.getContentMetadata(key))
        length > 0 && cache.isCached(key, 0, length)
    } ?: return NO_VIDEO
    // Todo sale de la caché: esta dirección nunca se llega a pedir
    return ResolvedVideo(listOf(VideoCandidate("https://offline.invalid/$key", "", key)), null)
}

private suspend fun searchVideo(metadata: MediaMetadata, maxHeight: Int): ResolvedVideo =
    withContext(Dispatchers.IO) {
        // Si la canción ya es un video, se usa el suyo: coincide exactamente con el audio.
        val videoId = if (metadata.isVideoSong) {
            metadata.id
        } else {
            findMusicVideoId(metadata)?.takeIf { it != metadata.id } ?: return@withContext NO_VIDEO
        }
        var sameLength = true
        val candidates = listOf(YouTubeClient.VISIONOS, YouTubeClient.ANDROID_VR_1_65_10, YouTubeClient.IOS)
            .mapNotNull { client ->
                val response = YouTube.player(videoId, client = client)
                    .onFailure { Timber.tag(TAG).d(it, "Sin respuesta de ${client.clientName}") }
                    .getOrNull()
                    ?.takeIf { it.playabilityStatus.status == "OK" }
                    ?: return@mapNotNull null
                val format = response.streamingData?.adaptiveFormats.orEmpty()
                    .filter {
                        !it.isAudio && it.url != null && it.mimeType.startsWith("video/mp4") &&
                            (it.height ?: Int.MAX_VALUE) <= maxHeight
                    }
                    // H.264 (avc1) lo decodifica cualquier teléfono.
                    .maxWithOrNull(
                        compareBy<PlayerResponse.StreamingData.Format>({ "avc1" in it.mimeType }, { it.height ?: 0 })
                    )
                    ?: return@mapNotNull null
                val url = format.url ?: return@mapNotNull null
                if (videoId != metadata.id) {
                    val length = response.videoDetails?.lengthSeconds?.toIntOrNull()
                    sameLength = length != null && metadata.duration > 0 &&
                        abs(length - metadata.duration) <= SYNC_DURATION_DIFF_SEC
                }
                VideoCandidate(url, client.userAgent, "${videoId}_${format.itag}")
            }
        ResolvedVideo(candidates, videoId.takeUnless { sameLength })
    }
