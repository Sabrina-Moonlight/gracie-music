/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.playback

import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest

import android.content.Context
import android.net.ConnectivityManager
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.media3.database.DatabaseProvider
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import com.music.innertube.YouTube
import com.gracie.music.constants.AudioQuality
import com.gracie.music.constants.AudioQualityKey
import com.gracie.music.constants.LyricsAudioSyllablesKey
import com.gracie.music.constants.LyricsAutoSyllablesKey
import com.gracie.music.constants.IpVersionKey
import com.music.innertube.models.IpVersion
import okhttp3.Dns
import java.net.InetAddress
import java.net.Inet4Address
import java.net.Inet6Address
import com.gracie.music.db.MusicDatabase
import com.gracie.music.db.entities.FormatEntity
import com.gracie.music.db.entities.LyricsEntity
import com.gracie.music.lyrics.LyricsAudioEnvelopeStore
import com.gracie.music.lyrics.LyricsHelper
import com.gracie.music.models.toMediaMetadata
import com.gracie.music.db.entities.SongEntity
import com.gracie.music.di.DownloadCache
import com.gracie.music.di.PlayerCache
import com.gracie.music.ui.utils.resize
import com.gracie.music.utils.InnerTubeXPlayer
import com.gracie.music.utils.YTPlayerUtils
import com.gracie.music.utils.dataStore
import com.gracie.music.utils.enumPreference
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import timber.log.Timber
import java.time.LocalDateTime
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadUtil
@Inject
constructor(
    @ApplicationContext context: Context,
    val database: MusicDatabase,
    val databaseProvider: DatabaseProvider,
    @DownloadCache val downloadCache: SimpleCache,
    @PlayerCache val playerCache: SimpleCache,
    private val lyricsHelper: LyricsHelper,
) {
    private val connectivityManager = requireNotNull(context.getSystemService<ConnectivityManager>()) { "ConnectivityManager unavailable" }
    private val audioQuality by enumPreference(context, AudioQualityKey, AudioQuality.AUTO)
    private val ipVersion by enumPreference(context, IpVersionKey, IpVersion.AUTO)
    private val songUrlCache = StreamUrlCache()
    // Keep a reference to context so we can read DataStore prefs for JioSaavn support
    private val appContext: Context = context

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val downloads = MutableStateFlow<Map<String, Download>>(emptyMap())

    private val dataSourceFactory =
        ResolvingDataSource.Factory(
            CacheDataSource
                .Factory()
                .setCache(playerCache)
                .setCacheWriteDataSinkFactory(null) // PREVENTS DEADLOCKS! Don't write to playerCache here; just read from it!
                .setUpstreamDataSourceFactory(
                    OkHttpDataSource.Factory(
                        OkHttpClient.Builder()
                            .dns(object : Dns {
                                override fun lookup(hostname: String): List<InetAddress> {
                                    val addresses = Dns.SYSTEM.lookup(hostname)
                                    return when (this@DownloadUtil.ipVersion) {
                                        IpVersion.IPV4 -> addresses.filter { it is Inet4Address }.ifEmpty { addresses }
                                        IpVersion.IPV6 -> addresses.filter { it is Inet6Address }.ifEmpty { addresses }
                                        IpVersion.AUTO -> addresses
                                    }
                                }
                            })
                            .proxy(YouTube.proxy)
                            .proxyAuthenticator { _, response ->
                                YouTube.proxyAuth?.let { auth ->
                                    response.request.newBuilder()
                                        .header("Proxy-Authorization", auth)
                                        .build()
                                } ?: response.request
                            }
                            .build(),
                    ),
                ),
        ) { dataSpec ->
            val mediaId = dataSpec.key ?: error("No media id")
            val length = if (dataSpec.length >= 0) dataSpec.length else 1

            if (playerCache.isCached(mediaId, dataSpec.position, length)) {
                return@Factory dataSpec
            }

            songUrlCache[mediaId]?.let { cachedStream ->
                return@Factory dataSpec
                    .withUri(cachedStream.url.toUri())
                    .withRequestHeaders(dataSpec.httpRequestHeaders + cachedStream.requestHeaders)
            }
            Timber.tag("DownloadDiagnostics").w("No valid cached URL found for $mediaId. Triggering heavy network playback resolution!")
            val cacheGeneration = songUrlCache.generation(mediaId)

            val playbackData = runBlocking(Dispatchers.IO) {
                YTPlayerUtils.playerResponseForPlayback(
                    mediaId,
                    audioQuality = audioQuality,
                    connectivityManager = connectivityManager,
                    // Pass context so the JioSaavn intercept fires when the toggle is ON
                    context = appContext,
                )
            }.getOrThrow()
            val format = playbackData.format

            val actualContentLength = format.contentLength ?: run {
                var length: Long? = null
                val client = OkHttpClient.Builder()
                    .proxy(YouTube.proxy)
                    .proxyAuthenticator { _, response ->
                        YouTube.proxyAuth?.let { auth ->
                            response.request.newBuilder()
                                .header("Proxy-Authorization", auth)
                                .build()
                        } ?: response.request
                    }
                    .build()
                val request = okhttp3.Request.Builder()
                    .head()
                    .url(playbackData.streamUrl)
                    .apply {
                        playbackData.streamHeaders.forEach { (name, value) ->
                            header(name, value)
                        }
                    }
                    .build()
                client.newCall(request).execute().use { response ->
                    length = response.header("Content-Length")?.toLongOrNull()
                }
                length ?: error("Failed to retrieve content length")
            }

            database.query {
                upsert(
                    FormatEntity(
                        id = mediaId,
                        itag = format.itag,
                        mimeType = format.mimeType.split(";")[0],
                        codecs = format.mimeType.split("codecs=").getOrNull(1)?.removeSurrounding("\"") ?: "mp4a.40.2",
                        bitrate = format.bitrate,
                        sampleRate = format.audioSampleRate,
                        contentLength = actualContentLength,
                        loudnessDb = playbackData.audioConfig?.loudnessDb,
                        perceptualLoudnessDb = playbackData.audioConfig?.perceptualLoudnessDb,
                        playbackUrl = playbackData.playbackTracking?.videostatsPlaybackUrl?.baseUrl
                    ),
                )

                val now = LocalDateTime.now()
                // Metadata registration only — dateDownload is intentionally NOT set here.
                // It belongs solely to onDownloadChanged()'s STATE_COMPLETED branch below,
                // which only fires once the download has actually finished.
                val existing = getSongByIdBlocking(mediaId)?.song

                val updatedSong = existing ?: SongEntity(
                    id = mediaId,
                    title = playbackData.videoDetails?.title ?: "Unknown",
                    duration = playbackData.videoDetails?.lengthSeconds?.toIntOrNull() ?: 0,
                    thumbnailUrl = playbackData.videoDetails?.thumbnail?.thumbnails?.lastOrNull()?.url?.resize(1200, 1200),
                    dateDownload = null,
                    isDownloaded = false
                )

                upsert(updatedSong)
            }

            val streamUrl = if (playbackData.isSaavnStream) {
                playbackData.streamUrl
            } else {
                "${playbackData.streamUrl}&range=0-${actualContentLength}"
            }

            songUrlCache.put(
                mediaId = mediaId,
                url = streamUrl,
                requestHeaders = playbackData.streamHeaders,
                clientName = playbackData.streamClient,
                expiresInSeconds = playbackData.streamExpiresInSeconds,
                expectedGeneration = cacheGeneration,
            )
            dataSpec
                .withUri(streamUrl.toUri())
                .withRequestHeaders(dataSpec.httpRequestHeaders + playbackData.streamHeaders)
        }

    val downloadNotificationHelper =
        DownloadNotificationHelper(context, ExoDownloadService.CHANNEL_ID)

    @OptIn(DelicateCoroutinesApi::class)
    val downloadManager: DownloadManager =
        DownloadManager(
            context,
            databaseProvider,
            downloadCache,
            dataSourceFactory,
            Executor(Runnable::run)
        ).apply {
            maxParallelDownloads = 3
            addListener(
                object : DownloadManager.Listener {
                    override fun onDownloadChanged(
                        downloadManager: DownloadManager,
                        download: Download,
                        finalException: Exception?,
                    ) {
                        Timber.tag("DownloadDiagnostics").d(
                            "onDownloadChanged [%s]: state = %s, progress = %.2f%%, exception = %s",
                            download.request.id,
                            downloadStateToString(download.state),
                            download.percentDownloaded,
                            finalException?.message ?: "None"
                        )
                        
                        if (download.state == Download.STATE_FAILED && finalException.isExpiredStreamError()) {
                            // Se anota la "puerta" rechazada para que al volver a descargar use otra.
                            songUrlCache.clientName(download.request.id)?.let { client ->
                                InnerTubeXPlayer.markStreamClientFailed(download.request.id, client)
                            }
                            songUrlCache.invalidate(download.request.id)
                        }

                        downloads.update { map ->
                            map.toMutableMap().apply {
                                set(download.request.id, download)
                            }
                        }

                        scope.launch {
                            when (download.state) {
                                Download.STATE_COMPLETED -> {
                                    database.updateDownloadedInfo(download.request.id, true, LocalDateTime.now())
                                    cacheArtworkFor(download.request.id)
                                    downloadLyricsFor(download.request.id)
                                    prepareSyllableAudioFor(download.request.id)
                                }
                                Download.STATE_FAILED,
                                Download.STATE_STOPPED,
                                Download.STATE_REMOVING -> {
                                    database.updateDownloadedInfo(download.request.id, false, null)
                                }
                                else -> {
                                }
                            }
                        }
                    }

                    override fun onDownloadRemoved(
                        downloadManager: DownloadManager,
                        download: Download,
                    ) {
                        val downloadId = download.request.id
                        Timber.tag("DownloadDiagnostics").d("onDownloadRemoved [%s]: App requested download removal", downloadId)
                        songUrlCache.invalidate(downloadId)

                        scope.launch {
                            runCatching {
                                database.updateDownloadedInfo(downloadId, false, null)
                            }.onSuccess {
                                downloads.update { map ->
                                    map.toMutableMap().apply {
                                        remove(downloadId)
                                    }
                                }
                                Timber.tag("DownloadUtil").d("Successfully removed download $downloadId from in-memory map")
                            }.onFailure { error ->
                                Timber.tag("DownloadUtil").e(error, "Failed to update database for removed download $downloadId, keeping in-memory entry")
                            }
                        }
                    }
                }
            )
        }

    init {
        val result = mutableMapOf<String, Download>()
        val cursor = downloadManager.downloadIndex.getDownloads()
        while (cursor.moveToNext()) {
            result[cursor.download.request.id] = cursor.download
        }
        downloads.value = result
        prepareOldDownloads()
    }

    fun getDownload(songId: String): Flow<Download?> = downloads.map { it[songId] }

    /**
     * Las canciones descargadas antes de existir esto (o cuyos datos borró el teléfono) se preparan
     * de una en una, un rato después de abrir la app. Empieza por las más nuevas.
     */
    private fun prepareOldDownloads() {
        scope.launch {
            delay(OLD_DOWNLOADS_START_DELAY_MS)
            val ids = downloads.value.values
                .filter { it.state == Download.STATE_COMPLETED }
                .sortedByDescending { it.updateTimeMs }
                .take(MAX_OLD_DOWNLOADS)
                .map { it.request.id }
            val checked = appContext.getSharedPreferences(OLD_LYRICS_PREFS, Context.MODE_PRIVATE)
            for (id in ids) {
                var worked = false
                // La letra de cada descarga antigua se revisa una sola vez.
                if (!checked.getBoolean(id, false)) {
                    worked = true
                    if (improveSavedLyrics(id)) checked.edit().putBoolean(id, true).apply()
                }
                if (!LyricsAudioEnvelopeStore.isPrepared(appContext, id)) {
                    worked = true
                    prepareSyllableAudioFor(id)
                }
                if (worked) delay(OLD_DOWNLOADS_PAUSE_MS)
            }
        }
    }

    /**
     * Cambia la letra guardada de una descarga solo si se encuentra una mejor sincronizada, o la
     * guarda si no tenía. No toca las escritas a mano ni las traducidas. Devuelve false si no se
     * pudo consultar (sin internet, error), para reintentar la próxima vez.
     */
    private suspend fun improveSavedLyrics(songId: String): Boolean {
        try {
            val existing = database.lyrics(songId).first()
            val saved = existing?.lyrics?.takeIf { it != LyricsEntity.LYRICS_NOT_FOUND }
            if (existing != null && saved != null &&
                (existing.provider == "Manual" || existing.translatedLyrics.isNotBlank() ||
                    lyricsHelper.hasBestSync(saved))
            ) {
                return true
            }
            val song = database.getSongByIdBlocking(songId) ?: return true
            val metadata = song.toMediaMetadata()
            if (metadata.title.isBlank() || metadata.artists.isEmpty()) return true
            val result = lyricsHelper.getLyricsInProviderOrder(metadata)
            if (result.lyrics.isBlank() || result.lyrics == LyricsEntity.LYRICS_NOT_FOUND) {
                // Con internet y sin resultado no se repite en cada arranque; sin internet, sí.
                return lyricsHelper.isOnline()
            }
            if (saved == null || lyricsHelper.isBetterSynced(result.lyrics, saved)) {
                database.query { upsert(LyricsEntity(songId, result.lyrics, result.provider)) }
            } else {
                // No hay mejor: al menos se le quitan los tiempos rotos a la que había.
                val cleaned = lyricsHelper.withoutBrokenTiming(saved, metadata.duration)
                if (cleaned != saved) {
                    database.query { upsert(LyricsEntity(songId, cleaned, existing?.provider ?: result.provider)) }
                }
            }
            return true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag("DownloadDiagnostics").w(e, "No se pudo mejorar la letra de $songId")
            return false
        }
    }

    /** Analiza el audio de una descarga para "Ajustar sílabas al audio", si ese ajuste está activado. */
    private suspend fun prepareSyllableAudioFor(songId: String) {
        try {
            val preferences = appContext.dataStore.data.first()
            val enabled = (preferences[LyricsAutoSyllablesKey] ?: true) &&
                (preferences[LyricsAudioSyllablesKey] ?: true)
            if (!enabled) return
            val length = database.format(songId).first()?.contentLength
            LyricsAudioEnvelopeStore.load(appContext, songId, length)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag("DownloadDiagnostics").w(e, "No se pudo analizar el audio de $songId")
        }
    }

    fun release() {
        scope.cancel()
    }

    /**
     * Guarda la carátula en los tamaños que piden las pantallas (cada tamaño es otra dirección),
     * para que las descargas se vean sin conexión.
     */
    private fun cacheArtworkFor(songId: String) {
        val url = database.getSongByIdBlocking(songId)?.song?.thumbnailUrl ?: return
        listOf(url, url.resize(120, 120), url.resize(544, 544), url.resize(1200, 1200))
            .distinct()
            .forEach {
                val request = ImageRequest.Builder(appContext)
                    .data(it)
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
                SingletonImageLoader.get(appContext).enqueue(request)
            }
    }

    /** Al terminar una descarga, busca y guarda su letra (orden de proveedores de los ajustes). */
    private suspend fun downloadLyricsFor(songId: String) {
        try {
            val existing = database.lyrics(songId).first()
            val song = database.getSongByIdBlocking(songId) ?: return
            val metadata = song.toMediaMetadata()
            if (existing != null && existing.lyrics != LyricsEntity.LYRICS_NOT_FOUND) {
                // La que ya había solo se conserva sin buscar si es válida o es obra de la persona.
                if (existing.provider != "Manual" && existing.translatedLyrics.isBlank() &&
                    !lyricsHelper.isValidSynced(existing.lyrics, metadata.duration)
                ) {
                    improveSavedLyrics(songId)
                }
                return
            }
            if (metadata.title.isBlank() || metadata.artists.isEmpty()) return
            val result = lyricsHelper.getLyricsInProviderOrder(metadata)
            if (result.lyrics.isBlank() || result.lyrics == LyricsEntity.LYRICS_NOT_FOUND) return
            database.query { upsert(LyricsEntity(songId, result.lyrics, result.provider)) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag("DownloadDiagnostics").w(e, "No se pudo guardar la letra de $songId")
        }
    }

    private companion object {
        const val OLD_DOWNLOADS_START_DELAY_MS = 30_000L
        // Analizar audio gasta procesador y batería: se descansa entre canciones para no frenar la app.
        const val OLD_DOWNLOADS_PAUSE_MS = 10_000L
        // Menos que el máximo que guarda LyricsAudioEnvelopeStore, para no borrar y rehacer sin fin.
        const val MAX_OLD_DOWNLOADS = 800
        // "_v2": las descargas ya revisadas se revisan otra vez con el filtro de letras rotas.
        const val OLD_LYRICS_PREFS = "old_downloads_lyrics_v2"
    }

    private fun Throwable?.isExpiredStreamError(): Boolean {
        var current = this
        while (current != null) {
            if (current is HttpDataSource.InvalidResponseCodeException &&
                current.responseCode in setOf(401, 403, 404, 410)
            ) {
                return true
            }
            current = current.cause
        }
        return false
    }
}

private fun downloadStateToString(state: Int): String {
    return when (state) {
        Download.STATE_QUEUED -> "QUEUED"
        Download.STATE_STOPPED -> "STOPPED"
        Download.STATE_DOWNLOADING -> "DOWNLOADING"
        Download.STATE_COMPLETED -> "COMPLETED"
        Download.STATE_FAILED -> "FAILED"
        Download.STATE_REMOVING -> "REMOVING"
        Download.STATE_RESTARTING -> "RESTARTING"
        else -> "UNKNOWN ($state)"
    }
}

/** La misma consulta se reutiliza entre redibujos; solo cambia si cambia la canción. */
@Composable
fun DownloadUtil.rememberDownload(songId: String): Flow<Download?> =
    remember(this, songId) { getDownload(songId) }
