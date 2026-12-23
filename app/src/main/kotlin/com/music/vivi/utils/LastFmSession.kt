package com.music.vivi.utils

import android.content.Context
import com.music.lastfm.LastFM
import com.music.lastfm.models.PendingFavorite
import com.music.listenbrainz.ListenBrainz
import com.music.vivi.constants.ListenBrainzTokenKey
import com.music.vivi.constants.LastFMApiKeyKey
import com.music.vivi.constants.LastFMSecretKey
import com.music.vivi.constants.LastFMSessionKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Carga la clave y la sesión guardadas en el cliente de Last.fm. */
fun restoreLastFmSession(context: Context) {
    LastFM.initialize(
        apiKey = context.dataStore.get(LastFMApiKeyKey, ""),
        secret = context.dataStore.get(LastFMSecretKey, ""),
    )
    LastFM.sessionKey = context.dataStore.get(LastFMSessionKey, "").ifEmpty { null }
    ListenBrainz.token = context.dataStore.get(ListenBrainzTokenKey, "").ifEmpty { null }
}

/** Envía lo que quedó pendiente por falta de internet. */
suspend fun flushLastFmPending(context: Context) = withContext(Dispatchers.IO) {
    if (ListenBrainz.token != null) ListenBrainz.flushPending(context.filesDir)
    if (LastFM.sessionKey == null) return@withContext

    val scrobbles = ScrobbleCache.read(context)
    if (scrobbles.isNotEmpty() && LastFM.scrobble(scrobbles).isSuccess) {
        ScrobbleCache.remove(context, scrobbles)
    }

    val sent = mutableListOf<PendingFavorite>()
    for (favorite in FavoriteCache.read(context)) {
        val result = LastFM.setLoveStatus(favorite.artist, favorite.track, favorite.isFavorite)
        if (result.isSuccess) sent.add(favorite)
    }
    if (sent.isNotEmpty()) FavoriteCache.remove(context, sent)
}
