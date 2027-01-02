/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */
package com.gracie.music.betterlyrics

import com.gracie.music.betterlyrics.models.TTMLResponse
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.client.request.parameter
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json

object BetterLyrics {
    private val client by lazy {
        HttpClient(CIO) {
            install(ContentNegotiation) {
                json(
                    Json {
                        isLenient = true
                        ignoreUnknownKeys = true
                    },
                )
            }

            install(HttpTimeout) {
                requestTimeoutMillis = 15000
                connectTimeoutMillis = 10000
                socketTimeoutMillis = 15000
            }

            defaultRequest {
                url("https://lyrics-api.boidu.dev")
            }

            expectSuccess = false
        }
    }

    // Igual que Metrolist: respuestas de más de 1 MB se descartan.
    private const val MAX_LYRICS_RESPONSE_CHARS = 1024 * 1024

    private const val LYRICS_PATH = "/getLyrics"

    /** Misma API, pero con los tiempos de QQ Music (karaoke con tiempo por palabra). */
    private const val PORTATO_PATH = "/qq/getLyrics"

    private suspend fun fetchTTML(
        artist: String,
        title: String,
        duration: Int = -1,
        album: String? = null,
        path: String = LYRICS_PATH,
    ): String? = runCatching {
        val response = client.get(path) {
            parameter("s", title)
            parameter("a", artist)
            if (duration > 0) {
                parameter("d", duration)
            }
            if (!album.isNullOrBlank()) {
                parameter("al", album)
            }
            header("Accept", "application/json")
        }
        if (response.status == HttpStatusCode.OK) {
            val body = response.bodyAsText()
            if (body.length > MAX_LYRICS_RESPONSE_CHARS) {
                null
            } else {
                Json { ignoreUnknownKeys = true }.decodeFromString<TTMLResponse>(body).ttml.takeIf { it.isNotBlank() }
            }
        } else {
            null
        }
    }.getOrNull()

    // Cuánto tiene la petición con álbum para ganar antes de aceptar la que va sin álbum.
    private const val ALBUM_PRIORITY_MS = 2_000L

    /**
     * Pide con álbum y sin álbum a la vez y prefiere la de álbum. Antes iban en fila y la app
     * (que espera 3,5 s) cortaba la segunda antes de que respondiera.
     */
    private suspend fun fetchTTMLWithFallback(
        artist: String,
        title: String,
        duration: Int,
        album: String?,
        path: String = LYRICS_PATH,
    ): String? {
        val trimmedAlbum = album?.trim()?.takeIf { it.isNotEmpty() }
            ?: return fetchTTML(artist, title, duration, null, path)
        return coroutineScope {
            val withAlbum = async { fetchTTML(artist, title, duration, trimmedAlbum, path) }
            val withoutAlbum = async { fetchTTML(artist, title, duration, null, path) }
            // "" = respondió sin letra; null = todavía no responde.
            val inTime = withTimeoutOrNull(ALBUM_PRIORITY_MS) { withAlbum.await().orEmpty() }
            val result = if (!inTime.isNullOrEmpty()) {
                inTime
            } else {
                withoutAlbum.await() ?: withAlbum.await()
            }
            withAlbum.cancel()
            withoutAlbum.cancel()
            result
        }
    }

    suspend fun getLyrics(
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
    ) = runCatching {
        // Use exact title and artist - no normalization to ensure correct sync
        // Normalizing can return wrong lyrics (e.g., radio edit vs original)
        val ttml = fetchTTMLWithFallback(artist, title, duration, album)
            ?: throw IllegalStateException("Lyrics unavailable")
        
        val parsedLines = TTMLParser.parseTTML(ttml)
        if (parsedLines.isEmpty()) {
            throw IllegalStateException("Failed to parse lyrics")
        }
        
        TTMLParser.toLRC(parsedLines)
    }

    suspend fun getAllLyrics(
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
        callback: (String) -> Unit,
    ) {
        getLyrics(title, artist, duration, album)
            .onSuccess { lrcString ->
                callback(lrcString)
            }
    }

    /** Letra de BetterLyrics con los tiempos de QQ Music (Portato). */
    suspend fun getPortatoLyrics(
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
    ) = runCatching {
        val ttml = fetchTTMLWithFallback(artist, title, duration, album, PORTATO_PATH)
            ?: throw IllegalStateException("Portato lyrics unavailable")

        val parsedLines = TTMLParser.parseTTML(ttml)
        if (parsedLines.isEmpty()) {
            throw IllegalStateException("Failed to parse portato lyrics")
        }

        TTMLParser.toLRC(parsedLines)
    }

    suspend fun getAllPortatoLyrics(
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
        callback: (String) -> Unit,
    ) {
        getPortatoLyrics(title, artist, duration, album)
            .onSuccess { lrcString ->
                callback(lrcString)
            }
    }
}
