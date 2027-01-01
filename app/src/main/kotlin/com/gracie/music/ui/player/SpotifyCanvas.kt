/**
 * Gracie Music
 * Spotify Canvas: video corto en bucle como fondo del reproductor.
 * Licensed under GPL-3.0 | See git history for contributors
 */
package com.gracie.music.ui.player

import com.gracie.music.BuildConfig

import com.gracie.music.utils.isWifiConnected
import com.gracie.music.utils.get
import com.gracie.music.utils.dataStore
import com.gracie.music.constants.CanvasLoadOnlyWifiKey
import android.content.Context
import android.view.TextureView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.music.spotify.Spotify
import com.music.spotify.SpotifyCanvasProvider
import com.gracie.music.LocalPlayerConnection
import com.gracie.music.constants.PlayerBackgroundStyle
import com.gracie.music.constants.SpotifyCanvasEnabledKey
import com.gracie.music.constants.SpotifySessionKey
import com.gracie.music.models.MediaMetadata
import com.gracie.music.utils.SpotifySessionManager
import com.gracie.music.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

/** Direcciones de Canvas ya encontradas (id de canción -> url), para no volver a pedirlas. */
internal const val SPOTIFY_CANVAS_URL_PREFS = "spotify_canvas_url_map"

/** Canciones sin Canvas en esta sesión. */
private val songsWithoutCanvas = mutableSetOf<String>()

internal object SpotifyCanvasState {
    /** true solo cuando el video ya se está dibujando: si falla, el reproductor queda normal. */
    var ready by mutableStateOf(false)
}

/** Con Canvas en pantalla se usa BLUR para que textos y botones se vean sobre el video. */
internal fun canvasAwareBackground(stored: PlayerBackgroundStyle): PlayerBackgroundStyle =
    if (SpotifyCanvasState.ready || VideoModeState.active) PlayerBackgroundStyle.BLUR else stored

@Composable
internal fun rememberSpotifyCanvasUrl(metadata: MediaMetadata?, playerOpen: Boolean): String? {
    val context = LocalContext.current
    val enabled by rememberPreference(SpotifyCanvasEnabledKey, false)
    val session by rememberPreference(SpotifySessionKey, "")
    val active = enabled && session.isNotBlank()
    var url by remember(metadata?.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(metadata?.id, active, playerOpen) {
        if (!active) {
            url = null
            return@LaunchedEffect
        }
        val song = metadata ?: return@LaunchedEffect
        if (!playerOpen || url != null || song.id in songsWithoutCanvas) return@LaunchedEffect
        url = withContext(Dispatchers.IO) { findCanvasUrl(context, song) }
    }
    return if (active && !VideoModeState.active) url else null
}

private suspend fun findCanvasUrl(context: Context, song: MediaMetadata): String? {
    val prefs = context.getSharedPreferences(SPOTIFY_CANVAS_URL_PREFS, Context.MODE_PRIVATE)
    prefs.getString(song.id, null)?.let { return it }
    val wifiOnly = context.dataStore.get(CanvasLoadOnlyWifiKey, false)
    if (wifiOnly && !isWifiConnected(context)) return null

    val token = SpotifySessionManager.getValidAccessToken(context) ?: return null
    val query = "${song.title} ${song.artists.joinToString { it.name }}"
    val trackId = Spotify.searchTrackRest(query) ?: Spotify.searchTrack(query)?.id ?: return null

    return SpotifyCanvasProvider.getCanvasUrl(trackId, token)
        .onSuccess { prefs.edit().putString(song.id, it).apply() }
        .onFailure {
            // Solo se recuerda "no tiene" cuando Spotify respondió sin video (no por fallos de red).
            if (it.message?.contains("not found") == true) songsWithoutCanvas.add(song.id)
            if (BuildConfig.DEBUG) Timber.d(it, "SpotifyCanvas: sin video para ${song.title}")
        }
        .getOrNull()
}

/**
 * Capa de video del fondo.
 * [visible] se apaga con letras o cola abiertas (el video queda en pausa debajo).
 */
@Composable
internal fun SpotifyCanvasLayer(
    url: String?,
    isPlaying: Boolean,
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    if (url == null) return
    val cache = LocalPlayerConnection.current?.service?.spotifyCanvasCache
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val visibility by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(400),
        label = "canvasVisibility"
    )
    key(url) {
        CanvasVideo(
            url = url,
            play = isPlaying && visible && lifecycleState.isAtLeast(Lifecycle.State.STARTED),
            cache = cache,
            modifier = modifier.alpha(visibility),
        )
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun CanvasVideo(
    url: String,
    play: Boolean,
    cache: SimpleCache?,
    modifier: Modifier,
) {
    val context = LocalContext.current
    var ratio by remember { mutableFloatStateOf(9f / 16f) }
    var rendered by remember { mutableStateOf(false) }

    val player = remember {
        val upstream = DefaultDataSource.Factory(context)
        val dataSource = if (cache != null) {
            CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(upstream)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        } else {
            upstream
        }
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(dataSource))
            .build()
            .apply {
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                setMediaItem(MediaItem.fromUri(url))
                prepare()
            }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    ratio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }

            override fun onRenderedFirstFrame() {
                rendered = true
                SpotifyCanvasState.ready = true
            }

            override fun onPlayerError(error: PlaybackException) {
                if (BuildConfig.DEBUG) Timber.d(error, "SpotifyCanvas: no se pudo reproducir")
                rendered = false
                SpotifyCanvasState.ready = false
                // Una dirección caducada se vuelve a pedir la próxima vez.
                val prefs = context.getSharedPreferences(SPOTIFY_CANVAS_URL_PREFS, Context.MODE_PRIVATE)
                prefs.all.filterValues { it == url }.keys.forEach { prefs.edit().remove(it).apply() }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
            SpotifyCanvasState.ready = false
        }
    }

    LaunchedEffect(play) { player.playWhenReady = play }

    val fadeIn by animateFloatAsState(
        targetValue = if (rendered) 1f else 0f,
        animationSpec = tween(800),
        label = "canvasFadeIn"
    )

    CroppedVideo(player = player, ratio = ratio, modifier = modifier.alpha(fadeIn)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.35f),
                        0.45f to Color.Black.copy(alpha = 0.15f),
                        1f to Color.Black.copy(alpha = 0.8f)
                    )
                )
        )
    }
}

/** Video recortado al centro: llena el hueco sin deformarse. */
@Composable
internal fun CroppedVideo(
    player: ExoPlayer,
    ratio: Float,
    modifier: Modifier = Modifier,
    overlay: @Composable () -> Unit = {},
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
        contentAlignment = Alignment.Center
    ) {
        val wider = maxWidth / maxHeight > ratio
        val width = if (wider) maxWidth else maxHeight * ratio
        val height = if (wider) maxWidth / ratio else maxHeight
        AndroidView(
            factory = { TextureView(it).also(player::setVideoTextureView) },
            onRelease = { player.clearVideoTextureView(it) },
            modifier = Modifier.requiredSize(width, height)
        )
        overlay()
    }
}
