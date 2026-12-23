package com.music.vivi.ui.player

import android.view.TextureView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import com.music.vivi.Motionartwork.Motionartwork
import com.music.vivi.Motionartwork.apple.AppleMusicMotionartworkProvider
import com.music.vivi.Motionartwork.normalizeForComparison
import com.music.vivi.Motionartwork.tidal.TidalMotionartworkProvider
import com.music.vivi.constants.AnimatedCoversKey
import com.music.vivi.models.MediaMetadata
import com.music.vivi.utils.rememberPreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.Locale

/** Vídeos ya encontrados mientras la app está abierta. */
private val foundCovers = java.util.concurrent.ConcurrentHashMap<String, String>()

/**
 * Vídeo en bucle y sin sonido encima de la carátula. Si está apagado o no hay
 * vídeo para la canción no dibuja nada y se sigue viendo la carátula normal.
 */
@Composable
fun AnimatedCover(
    metadata: MediaMetadata?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val enabled by rememberPreference(AnimatedCoversKey, false)
    if (!enabled || metadata == null) return

    if (!rememberIsStarted()) return

    var url by remember(metadata.id) { mutableStateOf(foundCovers[metadata.id]) }
    LaunchedEffect(metadata.id) {
        if (url != null) return@LaunchedEffect
        url = findCover(metadata)?.also { foundCovers[metadata.id] = it }
    }
    url?.let { LoopingVideo(it, isPlaying, modifier) }
}

private suspend fun findCover(metadata: MediaMetadata): String? = withContext(Dispatchers.IO) {
    val album = metadata.album?.title?.takeIf { it.isNotBlank() } ?: return@withContext null
    val title = metadata.title
    val artist = metadata.artists.joinToString { it.name }
    val storefront = Locale.getDefault().country.lowercase(Locale.ROOT).ifBlank { "us" }

    fun Motionartwork?.validUrl() = this
        ?.takeIf { validateMotionartworkMatch(it, title, artist, album) }
        ?.preferredAnimationUrl
        ?.takeIf { it.isNotBlank() }

    try {
        AppleMusicMotionartworkProvider.getBySongArtist(title, artist, album, storefront).validUrl()
            ?: TidalMotionartworkProvider.getBySongArtist(title, artist, album).validUrl()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Timber.w(e, "Animated cover lookup failed")
        null
    }
}

private fun validateMotionartworkMatch(
    artwork: Motionartwork,
    requestedTitle: String,
    requestedArtist: String,
    requestedAlbum: String
): Boolean {
    val artist = artwork.artist
    val name = artwork.name
    val albumName = artwork.albumName

    val artistMatches = if (artist != null && requestedArtist.isNotBlank()) {
        val requestedList = splitAndNormalizeArtists(requestedArtist)
        val resultList = splitAndNormalizeArtists(artist)
        requestedList.isNotEmpty() && resultList.isNotEmpty() &&
            requestedList.size == resultList.size &&
            requestedList.all { req -> resultList.any { res -> res == req } }
    } else true

    val songMatches = if (name != null && requestedTitle.isNotBlank()) {
        name.normalizeForComparison() == requestedTitle.normalizeForComparison()
    } else true

    val albumMatches = if (albumName != null && requestedAlbum.isNotBlank()) {
        albumName.normalizeForComparison() == requestedAlbum.normalizeForComparison()
    } else false

    return artistMatches && songMatches && albumMatches
}

private fun splitAndNormalizeArtists(raw: String): List<String> {
    return raw.split(
        Regex(
            "(?:\\s*,\\s*|\\s*&\\s*|\\s+×\\s+|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)",
            RegexOption.IGNORE_CASE,
        )
    ).map { it.normalizeForComparison() }
        .filter { it.isNotBlank() }
}

/** Con la app en segundo plano no se descarga ni se reproduce el vídeo. */
@Composable
internal fun rememberIsStarted(): Boolean {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var started by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            started = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return started
}

/** Vídeo mudo en bucle que rellena el hueco sin deformarse. */
@Composable
internal fun LoopingVideo(url: String, isPlaying: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    var ready by remember(url) { mutableStateOf(false) }
    var ratio by remember(url) { mutableStateOf(1f) }
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            setMediaItem(MediaItem.fromUri(url))
            prepare()
        }
    }
    DisposableEffect(player) {
        player.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.height > 0) {
                    ratio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }

            override fun onRenderedFirstFrame() {
                ready = true
            }

            override fun onPlayerError(error: PlaybackException) {
                ready = false
            }
        })
        onDispose { player.release() }
    }
    LaunchedEffect(player, isPlaying) { player.playWhenReady = isPlaying }

    val opacity by animateFloatAsState(if (ready) 1f else 0f, label = "animatedCover")
    androidx.compose.runtime.key(player) {
        AndroidView(
            factory = { viewContext ->
                AspectRatioFrameLayout(viewContext).apply {
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    addView(TextureView(viewContext).also(player::setVideoTextureView))
                }
            },
            update = { it.setAspectRatio(ratio) },
            modifier = modifier.clipToBounds().alpha(opacity),
        )
    }
}
