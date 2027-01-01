/**
 * Gracie Music
 * Modo video: el video se ve mudo encima de la carátula y sigue al audio del reproductor.
 * Licensed under GPL-3.0 | See git history for contributors
 */
package com.gracie.music.ui.player

import com.gracie.music.BuildConfig

import android.view.TextureView
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import com.music.innertube.YouTube
import com.gracie.music.LocalPlayerConnection
import com.gracie.music.R
import com.gracie.music.constants.EnableVideoStreamingKey
import com.gracie.music.constants.VideoModeKey
import com.gracie.music.extensions.metadata
import com.gracie.music.constants.VideoQuality
import com.gracie.music.constants.VideoQualityKey
import com.gracie.music.models.MediaMetadata
import com.gracie.music.utils.rememberEnumPreference
import com.gracie.music.utils.rememberPreference
import com.gracie.music.utils.videomode.VideoCandidate
import com.gracie.music.utils.videomode.forgetVideo
import com.gracie.music.utils.videomode.resolveAdaptiveVideoMaxHeight
import com.gracie.music.utils.videomode.resolveVideo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import timber.log.Timber
import kotlin.math.abs

/** Video de la canción actual, compartido por todas las vistas del reproductor. */
internal object VideoModeState {
    var songId by mutableStateOf<String?>(null)
    var candidates by mutableStateOf<List<VideoCandidate>>(emptyList())
    var index by mutableStateOf(0)
    var quality = VideoQuality.AUTO
    var playerOpen by mutableStateOf(false)

    val current: VideoCandidate? get() = candidates.getOrNull(index)

    /** true mientras hay un video que mostrar: se ocultan Canvas y carátulas animadas. */
    val active: Boolean get() = current != null

    fun set(id: String?, found: List<VideoCandidate>) {
        songId = id
        candidates = found
        index = 0
    }
}

@Composable
internal fun VideoModeController(metadata: MediaMetadata?, playerOpen: Boolean) {
    val context = LocalContext.current
    val service = LocalPlayerConnection.current?.service ?: return
    val videoMode by rememberPreference(VideoModeKey, false)
    val videoAllowed by rememberPreference(EnableVideoStreamingKey, true)
    val enabled = videoMode && videoAllowed
    val quality by rememberEnumPreference(VideoQualityKey, VideoQuality.AUTO)
    val failedAudioId by service.videoAudioFailedId.collectAsState()

    LaunchedEffect(playerOpen) { VideoModeState.playerOpen = playerOpen }

    LaunchedEffect(metadata?.id, enabled, playerOpen, quality) {
        if (!enabled || metadata == null) {
            service.clearVideoAudio()
            service.videoAudioFailedId.value = null
            VideoModeState.set(null, emptyList())
            return@LaunchedEffect
        }
        val sameSong = VideoModeState.songId == metadata.id
        if (sameSong && VideoModeState.active && VideoModeState.quality == quality) return@LaunchedEffect
        if (!sameSong || !VideoModeState.active) service.clearVideoAudio()
        VideoModeState.set(metadata.id, emptyList())
        if (!playerOpen) return@LaunchedEffect

        val found = try {
            val maxHeight = quality.maxHeight.takeIf { it > 0 } ?: resolveAdaptiveVideoMaxHeight(context)
            resolveVideo(context, service.musicVideoCache, metadata, maxHeight)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Timber.d(e, "Modo video: no se pudo buscar")
            null
        }
        val audioId = found?.audioVideoId
        var candidates = found?.candidates.orEmpty()
        if (candidates.isNotEmpty() && audioId != null) {
            if (!service.setVideoAudio(metadata.id, audioId)) candidates = emptyList()
        } else {
            service.clearVideoAudio()
        }
        VideoModeState.quality = quality
        VideoModeState.set(metadata.id, candidates)
        if (candidates.isEmpty()) {
            Toast.makeText(context, R.string.video_not_available, Toast.LENGTH_SHORT).show()
        }
    }

    // Con un video en pantalla, se busca ya el de la canción siguiente
    LaunchedEffect(metadata?.id, VideoModeState.active, enabled, playerOpen, quality) {
        if (!enabled || !playerOpen || !VideoModeState.active) return@LaunchedEffect
        delay(1500) // deja que la cola se asiente tras el cambio de canción
        val index = service.player.nextMediaItemIndex
        if (index == C.INDEX_UNSET) return@LaunchedEffect
        val next = service.player.getMediaItemAt(index).metadata ?: return@LaunchedEffect
        val maxHeight = quality.maxHeight.takeIf { it > 0 } ?: resolveAdaptiveVideoMaxHeight(context)
        resolveVideo(context, service.musicVideoCache, next, maxHeight)
    }

    // Si falla el audio del video o el propio video, queda la carátula con el audio normal.
    LaunchedEffect(failedAudioId, VideoModeState.active) {
        val failedVideo = VideoModeState.candidates.isNotEmpty() && !VideoModeState.active
        if (failedVideo && VideoModeState.songId == metadata?.id) service.clearVideoAudio()
        if (failedAudioId != null && failedAudioId == VideoModeState.songId && VideoModeState.active) {
            VideoModeState.set(failedAudioId, emptyList())
            Toast.makeText(context, R.string.video_not_available, Toast.LENGTH_SHORT).show()
        }
    }
}

/** Dibuja el video encima de la carátula, solo si es el de [songId]. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun SongVideo(songId: String?, modifier: Modifier = Modifier) {
    val candidate = VideoModeState.current
    if (candidate == null || songId == null || VideoModeState.songId != songId) return
    val playerConnection = LocalPlayerConnection.current ?: return
    val context = LocalContext.current
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val visible = VideoModeState.playerOpen && lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    var rendered by remember(candidate) { mutableStateOf(false) }
    var ratio by remember(candidate) { mutableFloatStateOf(16f / 9f) }

    val cache = playerConnection.service.musicVideoCache
    val video = remember(candidate) {
        val client = OkHttpClient.Builder().proxy(YouTube.proxy).build()
        val dataSource = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(OkHttpDataSource.Factory(client).setUserAgent(candidate.userAgent))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            setMediaSource(
                ProgressiveMediaSource.Factory(dataSource)
                    .createMediaSource(
                        MediaItem.Builder()
                            .setUri(candidate.url)
                            .setCustomCacheKey(candidate.cacheKey)
                            .build()
                    )
            )
            seekTo(playerConnection.player.currentPosition)
            prepare()
        }
    }

    DisposableEffect(video) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    ratio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }

            override fun onRenderedFirstFrame() {
                rendered = true
            }

            override fun onPlayerError(error: PlaybackException) {
                if (BuildConfig.DEBUG) Timber.d(error, "Modo video: no se pudo reproducir")
                // Probar la siguiente dirección; sin más, queda la carátula.
                if (VideoModeState.current == candidate) {
                    forgetVideo(songId)
                    VideoModeState.index++
                    if (!VideoModeState.active) {
                        Toast.makeText(context, R.string.video_not_available, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        video.addListener(listener)
        onDispose {
            video.removeListener(listener)
            video.release()
        }
    }

    // El audio manda: el video se acelera o frena un poco, o salta si se aleja mucho.
    LaunchedEffect(video, isPlaying, visible) {
        video.playWhenReady = isPlaying && visible
        while (visible) {
            val main = playerConnection.player
            if (main.currentMediaItem?.mediaId == songId && video.playbackState == Player.STATE_READY) {
                val drift = video.currentPosition - main.currentPosition
                val speed = main.playbackParameters.speed
                val limit = if (isPlaying) 1500L else 300L
                if (abs(drift) > limit && main.currentPosition < video.duration) {
                    video.seekTo(main.currentPosition)
                    delay(1000)
                } else {
                    val correction = when {
                        drift > 100 -> 0.95f
                        drift < -100 -> 1.05f
                        else -> 1f
                    }
                    video.playbackParameters = PlaybackParameters(speed * correction)
                }
            }
            delay(500)
        }
    }

    val fadeIn by animateFloatAsState(
        targetValue = if (rendered) 1f else 0f,
        animationSpec = tween(300),
        label = "videoFadeIn",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .alpha(fadeIn)
            .background(Color.Black),
    ) {
        key(video) {
            AndroidView(
                factory = { viewContext ->
                    AspectRatioFrameLayout(viewContext).apply {
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        val texture = TextureView(viewContext)
                        addView(texture)
                        video.setVideoTextureView(texture)
                    }
                },
                update = { view -> view.setAspectRatio(ratio) },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
