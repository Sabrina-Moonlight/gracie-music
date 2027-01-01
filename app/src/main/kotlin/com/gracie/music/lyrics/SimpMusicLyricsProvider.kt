/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Source and response format as used by Metrolist (GPL-3.0).
 */
package com.gracie.music.lyrics

import android.content.Context
import com.gracie.music.constants.EnableSimpMusicKey
import com.gracie.music.utils.dataStore
import com.gracie.music.utils.get
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs

object SimpMusicLyricsProvider : LyricsProvider {
    override val name = "SimpMusic"

    private val client by lazy { HttpClient(OkHttp) }
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }
    private val videoIdPattern = Regex("[A-Za-z0-9_-]{11}")
    private val creditPattern = Regex("""^(\[[\d:.]+])*\s*Synced by Noob\.exe$""", RegexOption.IGNORE_CASE)

    override fun isEnabled(context: Context): Boolean =
        context.dataStore[EnableSimpMusicKey] ?: true

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> =
        try {
            require(videoIdPattern.matches(id)) { "Not a YouTube video" }
            val response = client.get("https://api-lyrics.simpmusic.org/v1/$id") {
                header("User-Agent", "SimpMusicLyrics/1.0")
                header("Accept", "application/json")
            }
            check(response.status.isSuccess()) { "Lyrics unavailable (${response.status.value})" }
            val body = json.decodeFromString<Response>(response.bodyAsText())
            check(body.type == "success") { "Lyrics unavailable" }
            val best = if (duration > 0) {
                body.data.minByOrNull { abs((it.durationSeconds ?: 0) - duration) }
            } else {
                body.data.firstOrNull()
            }
            val lyrics = (best?.richSyncLyrics?.takeIf { it.isNotBlank() } ?: best?.syncedLyrics)
                ?.lines()
                ?.filterNot { creditPattern.matches(it.trim()) }
                ?.joinToString("\n")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            Result.success(checkNotNull(lyrics) { "Lyrics unavailable" })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    @Serializable
    private data class Response(
        val type: String = "",
        val data: List<Track> = emptyList(),
    )

    @Serializable
    private data class Track(
        val durationSeconds: Int? = null,
        val richSyncLyrics: String? = null,
        val syncedLyrics: String? = null,
    )
}
