/**
 * Gracie Music
 * Carátulas animadas (Apple Music, Tidal y GracieMusic).
 * La búsqueda y la comprobación de coincidencias siguen la lógica de Gracie Music.
 * Licensed under GPL-3.0 | See git history for contributors
 */
package com.gracie.music.ui.player

import com.gracie.music.BuildConfig

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.gracie.music.LocalPlayerConnection
import com.gracie.music.Motionartwork.Motionartwork
import com.gracie.music.Motionartwork.apple.AppleMusicMotionartworkProvider
import com.gracie.music.Motionartwork.normalizeForComparison
import com.gracie.music.Motionartwork.tidal.TidalMotionartworkProvider
import com.gracie.music.Motionartwork.graciemusic.GracieMusicMotionartworkProvider
import com.gracie.music.constants.AlbumCanvasEnabledKey
import com.gracie.music.constants.CanvasLoadOnlyWifiKey
import com.gracie.music.constants.CanvasThumbnailAnimationKey
import com.gracie.music.constants.MotionartworkSource
import com.gracie.music.constants.MotionartworkSourceKey
import com.gracie.music.models.MediaMetadata
import com.gracie.music.utils.isWifiConnected
import com.gracie.music.utils.rememberEnumPreference
import com.gracie.music.utils.rememberPreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.util.Locale

/** Carátulas ya encontradas, para no volver a pedirlas. */
internal const val ANIMATED_COVER_PREFS = "motion_artwork_map"

private object CoverStore {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    fun get(context: Context, key: String): Motionartwork? {
        val raw = context.getSharedPreferences(ANIMATED_COVER_PREFS, Context.MODE_PRIVATE)
            .getString(key, null) ?: return null
        return runCatching { json.decodeFromString<Motionartwork>(raw) }.getOrNull()
    }

    fun put(context: Context, key: String, cover: Motionartwork) {
        context.getSharedPreferences(ANIMATED_COVER_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(key, json.encodeToString(cover))
            .apply()
    }
}

/** Carátula animada de la canción actual, compartida por todas las vistas del reproductor. */
private object SongCover {
    var songId by mutableStateOf<String?>(null)
    var cover by mutableStateOf<Motionartwork?>(null)
}

@Composable
internal fun rememberSongAnimatedCover(metadata: MediaMetadata?, playerOpen: Boolean): Motionartwork? {
    val context = LocalContext.current
    val enabled by rememberPreference(CanvasThumbnailAnimationKey, true)
    val source by rememberEnumPreference(MotionartworkSourceKey, MotionartworkSource.AUTO)
    val wifiOnly by rememberPreference(CanvasLoadOnlyWifiKey, false)
    var cover by remember(metadata?.id, source) { mutableStateOf<Motionartwork?>(null) }

    LaunchedEffect(metadata?.id, source, enabled, playerOpen) {
        val song = metadata ?: return@LaunchedEffect
        if (!enabled || !playerOpen || cover != null) return@LaunchedEffect
        val key = "${song.id}:${source.name}"
        cover = withContext(Dispatchers.IO) {
            CoverStore.get(context, key)
                ?: if (wifiOnly && !isWifiConnected(context)) {
                    null
                } else {
                    findSongCover(song, source)?.also { CoverStore.put(context, key, it) }
                }
        }
    }

    val current = if (enabled) cover else null
    LaunchedEffect(metadata?.id, current) {
        SongCover.songId = metadata?.id
        SongCover.cover = current
    }
    return current
}

/** Dibuja la carátula animada encima de la imagen, solo si es la de [songId]. */
@Composable
internal fun SongAnimatedCover(
    songId: String?,
    modifier: Modifier = Modifier,
    tall: Boolean = false,
    visible: Boolean = true,
) {
    if (VideoModeState.active) return
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val cover = SongCover.cover.takeIf { songId != null && SongCover.songId == songId } ?: return
    AnimatedCover(cover, isPlaying && visible, modifier, tall)
}

@Composable
internal fun rememberAlbumAnimatedCover(albumTitle: String, artistName: String): Motionartwork? {
    val context = LocalContext.current
    val enabled by rememberPreference(AlbumCanvasEnabledKey, false)
    val wifiOnly by rememberPreference(CanvasLoadOnlyWifiKey, false)
    var cover by remember(albumTitle, artistName) { mutableStateOf<Motionartwork?>(null) }

    LaunchedEffect(albumTitle, artistName, enabled) {
        if (!enabled || cover != null || albumTitle.isBlank() || artistName.isBlank()) return@LaunchedEffect
        val key = "album|$albumTitle|$artistName"
        cover = withContext(Dispatchers.IO) {
            CoverStore.get(context, key)
                ?: if (wifiOnly && !isWifiConnected(context)) {
                    null
                } else {
                    findAlbumCover(albumTitle, artistName)?.also { CoverStore.put(context, key, it) }
                }
        }
    }
    return if (enabled) cover else null
}

private fun storefront(): String =
    Locale.getDefault().country.takeIf { it.length == 2 }?.lowercase(Locale.ROOT) ?: "us"

/** Un proveedor que falla no debe impedir probar el siguiente. */
private suspend fun attempt(block: suspend () -> Motionartwork?): Motionartwork? =
    try {
        block()?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (BuildConfig.DEBUG) Timber.d(e, "Carátula animada: proveedor no disponible")
        null
    }

private suspend fun findSongCover(song: MediaMetadata, source: MotionartworkSource): Motionartwork? {
    val title = song.title
    val artist = song.artists.joinToString { it.name }
    val album = song.album?.title
    if (title.isBlank() || artist.isBlank()) return null

    suspend fun matching(block: suspend () -> Motionartwork?) =
        attempt(block)?.takeIf { matches(it, title, artist, album.orEmpty()) }

    val apple: suspend () -> Motionartwork? = {
        AppleMusicMotionartworkProvider.getBySongArtist(title, artist, album, storefront())
    }
    val tidal: suspend () -> Motionartwork? = { TidalMotionartworkProvider.getBySongArtist(title, artist, album) }
    val gracie: suspend () -> Motionartwork? = {
        GracieMusicMotionartworkProvider.getBySongArtist(title, artist, album.orEmpty())
    }

    return when (source) {
        MotionartworkSource.AUTO -> matching(apple) ?: matching(tidal) ?: matching(gracie)
        MotionartworkSource.APPLE_MUSIC -> matching(apple)
        MotionartworkSource.TIDAL -> matching(tidal)
        MotionartworkSource.GRACIEMUSIC -> matching(gracie)
    }
}

private suspend fun findAlbumCover(album: String, artist: String): Motionartwork? {
    fun Motionartwork.sameAlbum(): Boolean {
        val wanted = splitArtists(artist)
        val found = this.artist?.let { splitArtists(it) }
        val artistOk = found == null || (wanted.isNotEmpty() && found.containsAll(wanted))
        return artistOk && albumName?.trim().equals(album.trim(), ignoreCase = true)
    }
    return attempt { AppleMusicMotionartworkProvider.getByAlbumArtist(album, artist, storefront()) }
        ?.takeIf { it.sameAlbum() }
        ?: attempt { TidalMotionartworkProvider.getByAlbumArtist(album, artist) }?.takeIf { it.sameAlbum() }
}

/** Título, artistas y álbum deben coincidir, para no mostrar la carátula de otra canción. */
private fun matches(cover: Motionartwork, title: String, artist: String, album: String): Boolean {
    val foundArtist = cover.artist
    val artistOk = foundArtist == null || splitArtists(artist).let { wanted ->
        val found = splitArtists(foundArtist)
        wanted.isNotEmpty() && wanted.size == found.size && found.containsAll(wanted)
    }
    val titleOk = cover.name?.let { it.normalizeForComparison() == title.normalizeForComparison() } ?: true
    val albumOk = album.isNotBlank() &&
        cover.albumName?.normalizeForComparison() == album.normalizeForComparison()
    return artistOk && titleOk && albumOk
}

private val artistSeparator = Regex(
    "(?:\\s*,\\s*|\\s*&\\s*|\\s+×\\s+|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)",
    RegexOption.IGNORE_CASE,
)

private fun splitArtists(raw: String): List<String> =
    raw.split(artistSeparator).map { it.normalizeForComparison() }.filter { it.isNotBlank() }

/** Video en bucle y sin sonido. Si la primera dirección falla, prueba la segunda. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun AnimatedCover(
    cover: Motionartwork,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    tall: Boolean = false,
) {
    val urls = remember(cover, tall) {
        listOfNotNull(cover.animatedTall.takeIf { tall }, cover.animated, cover.videoUrl)
            .filter { it.isNotBlank() }
            .distinct()
    }
    if (urls.isEmpty()) return

    val context = LocalContext.current
    val cache = LocalPlayerConnection.current?.service?.motionArtworkCache
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var index by remember(urls) { mutableStateOf(0) }
    var rendered by remember(urls) { mutableStateOf(false) }
    var ratio by remember(urls) { mutableFloatStateOf(1f) }

    val player = remember(urls) {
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
            }

            override fun onPlayerError(error: PlaybackException) {
                if (BuildConfig.DEBUG) Timber.d(error, "Carátula animada: no se pudo reproducir")
                rendered = false
                if (index < urls.lastIndex) index++
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player, index) {
        val url = urls[index]
        // Apple entrega listas .m3u8; el resto son videos .mp4
        val type = if (url.substringBefore('?').endsWith(".mp4", ignoreCase = true)) {
            MimeTypes.VIDEO_MP4
        } else {
            MimeTypes.APPLICATION_M3U8
        }
        player.setMediaItem(MediaItem.Builder().setUri(url).setMimeType(type).build())
        player.prepare()
    }

    val play = isPlaying && lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    LaunchedEffect(player, play) { player.playWhenReady = play }

    val fadeIn by animateFloatAsState(
        targetValue = if (rendered) 1f else 0f,
        animationSpec = tween(300),
        label = "coverFadeIn"
    )
    CroppedVideo(player = player, ratio = ratio, modifier = modifier.alpha(fadeIn))
}
