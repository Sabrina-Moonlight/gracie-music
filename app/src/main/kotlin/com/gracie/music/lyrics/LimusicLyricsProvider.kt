/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Source and response format as used by Metrolist (GPL-3.0).
 */
package com.gracie.music.lyrics

import android.content.Context
import com.gracie.music.constants.EnableLimusicKey
import com.gracie.music.utils.dataStore
import com.gracie.music.utils.get
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

object LimusicLyricsProvider : LyricsProvider {
    override val name = "Limusic"

    private val client by lazy { HttpClient(OkHttp) }
    private val json = Json { ignoreUnknownKeys = true }
    private val videoIdPattern = Regex("[A-Za-z0-9_-]{11}")

    override fun isEnabled(context: Context): Boolean =
        context.dataStore[EnableLimusicKey] ?: true

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> =
        try {
            require(videoIdPattern.matches(id)) { "Not a YouTube video" }
            val response = client.get("https://lyrics.limusic.app/v1/lyrics/$id") {
                header("User-Agent", "GracieMusic")
            }
            check(response.status.isSuccess()) { "Lyrics unavailable (${response.status.value})" }
            Result.success(checkNotNull(toLyrics(response.bodyAsText(), id)) { "Lyrics unavailable" })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    /** Converts the Limusic JSON to the app's line + word timing format. */
    internal fun toLyrics(body: String, videoId: String): String? {
        val data = json.decodeFromString<Response>(body)
        if (data.videoId != videoId || data.instrumental || data.lines.isEmpty()) return null

        // No timing at all: plain text
        if (data.lines.all { it.start == null && it.words.isNullOrEmpty() }) {
            return data.lines.joinToString("\n") { it.text }.trim().ifBlank { null }
        }

        return buildString {
            data.lines.forEach { line ->
                val words = line.words.orEmpty()
                val start = line.start ?: words.minOfOrNull { it.start } ?: return@forEach
                val (backing, lead) = words.partition { it.bg }
                val agent = line.agent?.takeIf { it.isNotBlank() }?.let { "{agent:$it}" }.orEmpty()
                if (backing.isEmpty() || lead.isEmpty()) {
                    val bg = if (backing.isNotEmpty()) "{bg}" else ""
                    appendTimedLine(start, agent + bg, line.text, words)
                } else {
                    appendTimedLine(start, agent, lead.joinToString("") { it.text }, lead)
                    appendTimedLine(backing.first().start, "{bg}", backing.joinToString("") { it.text }, backing)
                }
            }
        }.trim().ifBlank { null }
    }

    private fun StringBuilder.appendTimedLine(startMs: Long, tags: String, text: String, words: List<Word>) {
        val time = String.format(
            Locale.US,
            "[%02d:%02d.%02d]",
            startMs / 60_000,
            startMs / 1000 % 60,
            startMs % 1000 / 10,
        )
        append(time).append(tags).append(text.replace('\n', ' ').trim()).append('\n')

        val timed = words.mapIndexedNotNull { index, word ->
            val clean = word.text.replace('\n', ' ').trim()
            if (clean.isEmpty()) return@mapIndexedNotNull null
            // A syllable stuck to the next one belongs to the same word
            val closesWord = index == words.lastIndex ||
                word.text.last().isWhitespace() ||
                words[index + 1].text.firstOrNull()?.isWhitespace() == true
            val escaped = clean.replace("%", "%25").replace(":", "%3A").replace("|", "%7C")
            "$escaped:${word.start / 1000.0}:${word.end / 1000.0}:${if (closesWord) 1 else 0}"
        }
        if (timed.isNotEmpty()) append('<').append(timed.joinToString("|")).append(">\n")
    }

    @Serializable
    private data class Response(
        @SerialName("video_id") val videoId: String,
        val instrumental: Boolean = false,
        val lines: List<Line> = emptyList(),
    )

    @Serializable
    private data class Line(
        val text: String = "",
        @SerialName("time_ms") val start: Long? = null,
        val words: List<Word>? = null,
        val agent: String? = null,
    )

    @Serializable
    private data class Word(
        val text: String,
        @SerialName("start_ms") val start: Long,
        @SerialName("end_ms") val end: Long,
        val bg: Boolean = false,
    )
}
