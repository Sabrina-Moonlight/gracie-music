package com.music.vivi.ui.player

import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import com.music.innertube.YouTube
import com.music.vivi.LocalPlayerConnection
import com.music.vivi.constants.MusicVideoKey
import com.music.vivi.models.MediaMetadata
import com.music.vivi.utils.rememberPreference
import com.vivimusic.tubex.TubeX
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

private class VideoStream(val url: String, val headers: Map<String, String>) {
    val createdAt = System.currentTimeMillis()
}

/** Los enlaces de YouTube caducan: se reutilizan solo un rato. */
private const val STREAM_TTL_MS = 10 * 60 * 1000L
private const val MAX_HEIGHT = 480
private const val MAX_DRIFT_MS = 700L
private val streams = ConcurrentHashMap<String, VideoStream>()

/**
 * Videoclip sin sonido encima de la carátula, siguiendo el tiempo de la canción.
 * El audio no se toca. Si está apagado o no hay vídeo se dibuja [fallback].
 */
@Composable
fun MusicVideoCover(
    metadata: MediaMetadata?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit,
) {
    val enabled by rememberPreference(MusicVideoKey, false)
    if (!enabled || metadata == null) {
        fallback()
        return
    }
    if (!rememberIsStarted()) return

    var stream by remember(metadata.id) {
        mutableStateOf(streams[metadata.id]?.takeIf { System.currentTimeMillis() - it.createdAt < STREAM_TTL_MS })
    }
    var unavailable by remember(metadata.id) { mutableStateOf(false) }
    LaunchedEffect(metadata.id) {
        if (stream != null) return@LaunchedEffect
        val found = findStream(metadata)
        if (found == null) {
            unavailable = true
        } else {
            streams[metadata.id] = found
            stream = found
        }
    }

    val current = stream
    if (unavailable) {
        fallback()
    } else if (current != null) {
        key(current) {
            SyncedVideo(metadata.id, current, isPlaying, modifier) {
                streams.remove(metadata.id)
                unavailable = true
            }
        }
    }
}

private suspend fun findStream(metadata: MediaMetadata): VideoStream? = withContext(Dispatchers.IO) {
    try {
        val videoId = if (metadata.isVideoSong) {
            metadata.id
        } else {
            YouTube.musicVideoCounterpart(metadata.id).getOrNull()
        } ?: return@withContext null

        TubeX.cookie = YouTube.cookie
        TubeX.visitorData = YouTube.visitorData
        TubeX.gl = YouTube.locale.gl
        TubeX.hl = YouTube.locale.hl
        TubeX.proxy = YouTube.proxy

        TubeX.resolveVideoStream(videoId = videoId, maxHeight = MAX_HEIGHT)
            .getOrNull()
            ?.let { VideoStream(it.streamUrl, it.streamHeaders) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Timber.w(e, "Music video lookup failed")
        null
    }
}

@Composable
private fun SyncedVideo(
    mediaId: String,
    stream: VideoStream,
    isPlaying: Boolean,
    modifier: Modifier,
    onError: () -> Unit,
) {
    val context = LocalContext.current
    val connection = LocalPlayerConnection.current ?: return
    var ready by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf(false) }
    var ratio by remember { mutableStateOf(16f / 9f) }
    val video = remember {
        val source = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(stream.headers)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(source))
            .build()
            .apply {
                volume = 0f
                setMediaItem(MediaItem.fromUri(stream.url))
                prepare()
            }
    }
    DisposableEffect(video) {
        video.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.height > 0) {
                    ratio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }

            override fun onRenderedFirstFrame() {
                ready = true
            }

            override fun onPlayerError(error: PlaybackException) {
                Timber.w(error, "Music video playback failed")
                onError()
            }
        })
        onDispose { video.release() }
    }
    LaunchedEffect(video, isPlaying) { video.playWhenReady = isPlaying }
    LaunchedEffect(video) {
        while (true) {
            val audio = connection.service.playerFlow.value ?: connection.player
            var wait = 500L
            if (audio.currentMediaItem?.mediaId == mediaId) {
                val target = audio.currentPosition
                val length = video.duration
                // Si el videoclip es más corto que la canción, al acabar vuelve la carátula.
                ended = length > 0 && target >= length
                if (!ended && video.playbackState != Player.STATE_BUFFERING &&
                    abs(video.currentPosition - target) > MAX_DRIFT_MS
                ) {
                    video.seekTo(target)
                    // Margen para que cargue antes de volver a corregir.
                    wait = 2_500L
                }
            }
            delay(wait)
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clipToBounds()
            .alpha(if (ready && !ended) 1f else 0f)
            .background(Color.Black),
    ) {
        AndroidView(
            factory = { viewContext ->
                AspectRatioFrameLayout(viewContext).apply {
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    addView(TextureView(viewContext).also(video::setVideoTextureView))
                }
            },
            update = { it.setAspectRatio(ratio) },
        )
    }
}
