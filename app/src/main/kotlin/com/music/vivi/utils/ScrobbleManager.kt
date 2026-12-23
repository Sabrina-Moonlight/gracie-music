package com.music.vivi.utils

import android.content.Context
import android.os.SystemClock
import com.music.lastfm.LastFM
import com.music.lastfm.models.PendingScrobble
import com.music.listenbrainz.ListenBrainz
import com.music.vivi.constants.EnableListenBrainzScrobblingKey
import com.music.vivi.constants.ListenBrainzUseNowPlayingKey
import com.music.vivi.constants.EnableLastFMScrobblingKey
import com.music.vivi.constants.LastFMUseNowPlaying
import com.music.vivi.models.MediaMetadata
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Registra en Last.fm y ListenBrainz con la regla de Last.fm: canciones de más de 30 s, al escuchar
 * la mitad o 4 minutos (lo que llegue antes). Las pausas no cuentan.
 */
class ScrobbleManager(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private var songId: String? = null
    private var job: Job? = null
    private var playedMs = 0L
    private var segmentStart = 0L
    private var startedAt = 0L
    private var sent = false

    /** Se llama cuando cambia la canción, la duración o el estado de reproducción. */
    fun update(metadata: MediaMetadata?, durationMs: Long, isPlaying: Boolean) {
        if (metadata?.id != songId) {
            reset()
            songId = metadata?.id
        }
        if (metadata == null || sent) return
        if (!isPlaying) {
            pause()
            return
        }
        if (job != null) return
        // La duración del reproductor puede no estar lista todavía
        val seconds = if (durationMs > 0) (durationMs / 1000).toInt() else metadata.duration
        if (seconds <= 30) return

        if (startedAt == 0L) {
            startedAt = System.currentTimeMillis() / 1000
            sendNowPlaying(metadata)
        }
        segmentStart = SystemClock.elapsedRealtime()
        val remaining = minOf(seconds * 500L, 240_000L) - playedMs
        job = scope.launch {
            delay(remaining)
            sent = true
            // Se lanza aparte para que cambiar de canción no cancele el envío
            send(metadata, seconds, startedAt)
        }
    }

    /** Olvida la canción actual (cambio de canción o repetición). */
    fun reset() {
        job?.cancel()
        job = null
        songId = null
        playedMs = 0L
        startedAt = 0L
        sent = false
    }

    private fun pause() {
        val running = job ?: return
        running.cancel()
        job = null
        playedMs += SystemClock.elapsedRealtime() - segmentStart
    }

    private fun send(metadata: MediaMetadata, seconds: Int, timestamp: Long) {
        val pending = PendingScrobble(
            artist = metadata.artists.joinToString { it.name },
            track = metadata.title,
            timestamp = timestamp,
            album = metadata.album?.title,
            duration = seconds,
        )
        if (context.dataStore.get(EnableLastFMScrobblingKey, false) && LastFM.sessionKey != null) {
            scope.launch {
                if (LastFM.scrobble(listOf(pending)).isFailure) {
                    ScrobbleCache.save(context, pending)
                }
            }
        }
        if (context.dataStore.get(EnableListenBrainzScrobblingKey, false)) {
            scope.launch { ListenBrainz.scrobbleOrSave(context.filesDir, pending) }
        }
    }

    private fun sendNowPlaying(metadata: MediaMetadata) {
        val artist = metadata.artists.joinToString { it.name }
        val duration = metadata.duration.takeIf { it > 0 }
        if (context.dataStore.get(EnableLastFMScrobblingKey, false) &&
            context.dataStore.get(LastFMUseNowPlaying, false) &&
            LastFM.sessionKey != null
        ) {
            scope.launch {
                LastFM.updateNowPlaying(artist, metadata.title, metadata.album?.title, duration = duration)
            }
        }
        if (context.dataStore.get(EnableListenBrainzScrobblingKey, false) &&
            context.dataStore.get(ListenBrainzUseNowPlayingKey, false) &&
            ListenBrainz.token != null
        ) {
            scope.launch {
                ListenBrainz.updateNowPlaying(artist, metadata.title, metadata.album?.title, duration)
            }
        }
    }
}
