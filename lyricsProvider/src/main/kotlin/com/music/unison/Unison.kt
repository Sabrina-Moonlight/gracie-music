/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Orden de búsqueda, lectura de la respuesta y limpieza del LRC adaptados del código de
 * Metrolist (UnisonProvider). La salida sigue siendo el formato actual de la app.
 */
package com.music.unison

import com.music.unison.models.LyricsData
import com.music.unison.models.LyricsResponse
import com.music.unison.models.SearchResponse
import com.gracie.music.betterlyrics.TTMLParser
import com.music.lrclib.LrcLib
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlin.math.abs

/**
 * Unison Lyrics Library
 * Crowdsourced lyrics API: https://unison.boidu.dev
 * Data licensed under ODbL-1.0. Attribution required:
 * "Lyrics from Unison (https://unison.boidu.dev)"
 */
object Unison {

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
            defaultRequest {
                url("https://unison.betterlyrics.org")
            }
            expectSuccess = false
        }
    }

    // ─── Title / artist cleanup ───────────────────────────────────────────────

    private val titleCleanupPatterns = listOf(
        Regex("""^\s*[\[(【《〈＜].*?[\])】》〉＞]\s*"""),
        Regex("""\s*[\[(【《〈＜].*?(official|video|audio|lyrics|lyric|visualizer|hd|hq|4k|remaster|remix|live|acoustic|version|edit|extended|radio|clean|explicit).*?[\])】》〉＞]""", RegexOption.IGNORE_CASE),
        Regex("""\s*\|.*$"""),
        Regex("""\s*-\s*(official|video|audio|lyrics|lyric|visualizer).*$""", RegexOption.IGNORE_CASE),
        Regex("""\s*\(feat\..*?\)""", RegexOption.IGNORE_CASE),
        Regex("""\s*\(ft\..*?\)""", RegexOption.IGNORE_CASE),
        Regex("""\s*feat\..*$""", RegexOption.IGNORE_CASE),
        Regex("""\s*\bft\..*$""", RegexOption.IGNORE_CASE),
    )

    private val artistSeparators =
        listOf(" & ", " and ", ", ", " x ", " X ", " feat. ", " feat ", " ft. ", " ft ", " featuring ", " with ")

    private fun cleanTitle(title: String): String {
        var cleaned = title.trim()
        for (pattern in titleCleanupPatterns) cleaned = cleaned.replace(pattern, "")
        return cleaned.trim()
    }

    private fun cleanArtist(artist: String): String {
        var cleaned = artist.trim()
        for (sep in artistSeparators) {
            if (cleaned.contains(sep, ignoreCase = true)) {
                cleaned = cleaned.split(sep, ignoreCase = true, limit = 2)[0]
                break
            }
        }
        return cleaned.trim()
    }

    // ─── API calls ───────────────────────────────────────────────────────────

    private const val MAX_LYRICS_RESPONSE_CHARS = 1024 * 1024
    private const val DURATION_TOLERANCE = 5.0
    private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * Pide una letra (/lyrics o /lyrics/:id): pide JSON, descarta respuestas de más de 1 MB,
     * 404/204 = sin letra y 503 se reintenta un par de veces. Devuelve null si no hay letra usable.
     */
    private suspend fun fetchBest(
        videoId: String? = null,
        song: String? = null,
        artist: String? = null,
        id: Long? = null,
    ): LyricsData? = runCatching {
        var body: String? = null
        for (attempt in 0..2) {
            val response: HttpResponse = client.get(if (id != null) "/lyrics/$id" else "/lyrics") {
                if (videoId != null) parameter("v", videoId)
                if (song != null) parameter("song", song)
                if (!artist.isNullOrBlank()) parameter("artist", artist)
                header("Accept", "application/json")
            }
            if (response.status == HttpStatusCode.ServiceUnavailable && attempt < 2) {
                delay(500L shl attempt)
                continue
            }
            if (!response.status.isSuccess()) return@runCatching null
            body = response.bodyAsText().takeIf { it.length <= MAX_LYRICS_RESPONSE_CHARS }
            break
        }
        val parsed = lenientJson.decodeFromString<LyricsResponse>(body ?: return@runCatching null)
        parsed.takeIf { it.success }?.data?.takeIf { !it.lyrics.isNullOrBlank() }
    }.getOrNull()

    /**
     * Todas las coincidencias de /lyrics/search. Sin álbum ni duración: Unison solo admite ±2 s y
     * el video de YouTube casi nunca mide lo mismo; la duración se revisa aquí con más margen.
     */
    private suspend fun search(song: String, artist: String): List<LyricsData> = runCatching {
        client.get("/lyrics/search") {
            parameter("song", song)
            if (artist.isNotBlank()) parameter("artist", artist)
        }.body<SearchResponse>().takeIf { it.success }?.data ?: emptyList()
    }.getOrDefault(emptyList())

    // ─── Format helpers ──────────────────────────────────────────────────────

    private val lrcTimeTag = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

    /**
     * Como Metrolist: una línea con varias marcas de tiempo se repite en cada una, se quitan las
     * líneas vacías y se ordena por tiempo. Si el LRC ya trae marcas de palabra (<...>) se deja tal cual.
     */
    private fun normalizeLrc(lrc: String): String {
        if (lrc.contains('<')) return lrc
        val entries = mutableListOf<Pair<Long, String>>()
        lrc.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            val matches = lrcTimeTag.findAll(line).toList()
            if (matches.isEmpty()) return@forEach
            val text = line.substring(matches.last().range.last + 1).trim()
            if (text.isEmpty()) return@forEach
            matches.forEach { m ->
                val min = m.groupValues[1].toLongOrNull() ?: return@forEach
                val sec = m.groupValues[2].toLongOrNull() ?: return@forEach
                val frac = when (m.groupValues[3].length) {
                    0 -> 0L
                    1 -> m.groupValues[3].toLong() * 100
                    2 -> m.groupValues[3].toLong() * 10
                    else -> m.groupValues[3].take(3).toLong()
                }
                entries.add((min * 60_000 + sec * 1_000 + frac) to text)
            }
        }
        if (entries.isEmpty()) return lrc
        return entries.sortedBy { it.first }.joinToString("\n") { (ms, text) ->
            String.format(java.util.Locale.US, "[%02d:%02d.%02d]%s", ms / 60_000, (ms % 60_000) / 1000, (ms % 1000) / 10, text)
        }
    }

    /**
     * Converts raw lyrics text to the format the player expects.
     * - TTML → parsed & converted to LRC+word-timing via TTMLParser
     * - LRC → limpiado con la lógica de Metrolist
     * - plain → returned as-is
     */
    private fun convertLyrics(raw: String, format: String?): String? {
        val isTtml = format?.lowercase() == "ttml" || raw.trimStart().startsWith("<tt", ignoreCase = true)
        return when {
            isTtml -> {
                val parsed = TTMLParser.parseTTML(raw)
                // Si no se puede leer, no se muestra el código XML como si fuera la letra
                if (parsed.isNotEmpty()) TTMLParser.toLRC(parsed) else null
            }
            format?.lowercase() == "lrc" -> normalizeLrc(raw)
            else -> raw
        }
    }

    /** Letra lista para el reproductor; si el resultado vino sin texto, se pide por su número. */
    private suspend fun lyricsOf(item: LyricsData): String? {
        val full = if (item.lyrics.isNullOrBlank() && item.id > 0) fetchBest(id = item.id) ?: return null else item
        val raw = full.lyrics?.takeIf { it.isNotBlank() } ?: return null
        return convertLyrics(raw, full.format)
    }

    private fun fitsDuration(item: LyricsData, duration: Int): Boolean {
        val found = item.duration ?: return true
        return duration <= 0 || found <= 0 || abs(found - duration) <= DURATION_TOLERANCE
    }

    /** Título limpio y sin el "Artista - " que traen muchos videos de YouTube. */
    private fun songTitle(title: String, artist: String): String {
        val cleaned = cleanTitle(title)
        val prefix = "$artist - "
        return if (artist.isNotBlank() && cleaned.startsWith(prefix, ignoreCase = true)) {
            cleaned.substring(prefix.length).trim()
        } else {
            cleaned
        }
    }

    // ─── Public API ──────────────────────────────────────────────────────────

    /**
     * Busca a la vez por video y por título+artista (el video manda) y, si no, en la búsqueda
     * general. Fuera del video exacto, la duración debe parecerse.
     */
    suspend fun getLyrics(
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
        videoId: String? = null,
    ): Result<String> = runCatching {
        val cleanedArtist = cleanArtist(artist)
        val cleanedTitle = songTitle(title, cleanedArtist)

        // A la vez, para no gastar el poco tiempo que da la búsqueda automática
        val direct = coroutineScope {
            val byName = async {
                fetchBest(song = cleanedTitle, artist = cleanedArtist)?.takeIf { fitsDuration(it, duration) }
            }
            val byVideo = videoId?.takeIf { it.isNotBlank() }?.let { fetchBest(videoId = it) }
            if (byVideo != null) {
                byName.cancel()
                byVideo
            } else {
                byName.await()
            }
        }
        direct?.let { item -> lyricsOf(item)?.let { return@runCatching it } }

        // Respaldo final: la búsqueda general, solo con resultados de esta canción y artista
        val results = search(cleanedTitle, cleanedArtist).filter {
            LrcLib.isWantedSong(cleanedTitle, artist, it.song, it.artist) && fitsDuration(it, duration)
        }
        for (item in sortResults(results, cleanedTitle, cleanedArtist, duration).take(3)) {
            lyricsOf(item)?.let { return@runCatching it }
        }
        throw IllegalStateException("Lyrics unavailable")
    }

    /**
     * Iterates all viable results and delivers each lyrics string to [callback].
     * Useful for the "pick best" editor mode in the app.
     */
    suspend fun getAllLyrics(
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
        videoId: String? = null,
        callback: (String) -> Unit,
    ) {
        val cleanedArtist = cleanArtist(artist)
        val cleanedTitle = songTitle(title, cleanedArtist)
        val delivered = mutableSetOf<String>()

        // Primero la del video exacto
        videoId?.takeIf { it.isNotBlank() }?.let { fetchBest(videoId = it) }?.let { item ->
            lyricsOf(item)?.let { if (delivered.add(it)) callback(it) }
        }

        val sorted = sortResults(search(cleanedTitle, cleanedArtist), cleanedTitle, cleanedArtist, duration)
        for (item in sorted) {
            currentCoroutineContext().ensureActive()
            if (delivered.size >= 5) break
            lyricsOf(item)?.let { if (delivered.add(it)) callback(it) }
        }
    }

    // ─── Ranking helpers ─────────────────────────────────────────────────────

    private fun sortResults(
        results: List<LyricsData>,
        title: String,
        artist: String,
        duration: Int,
    ): List<LyricsData> {
        return results.sortedByDescending { item ->
            var score = (item.effectiveScore ?: item.score ?: 0.0) * 0.4

            val titleSim = stringSimilarity(title, item.song ?: "")
            val artistSim = stringSimilarity(artist, item.artist ?: "")
            score += (titleSim + artistSim) / 2.0 * 0.4

            // Prefer synced lyrics
            if (item.syncType == "linesync" || item.syncType == "richsync") score += 0.1

            // Duration proximity bonus (±2 s full, ±10 s partial)
            if (duration > 0 && item.duration != null) {
                val diff = abs(item.duration - duration)
                score += when {
                    diff <= 2  -> 0.1
                    diff <= 10 -> 0.05
                    else       -> 0.0
                }
            }

            score
        }
    }

    private fun stringSimilarity(a: String, b: String): Double {
        val s1 = a.trim().lowercase()
        val s2 = b.trim().lowercase()
        return when {
            s1 == s2                    -> 1.0
            s1.isEmpty() || s2.isEmpty() -> 0.0
            s1.contains(s2) || s2.contains(s1) -> 0.8
            else -> {
                val maxLen = maxOf(s1.length, s2.length)
                1.0 - (levenshtein(s1, s2).toDouble() / maxLen)
            }
        }
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) dp[i][0] = i
        for (j in 0..b.length) dp[0][j] = j
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[i][j] = minOf(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost)
            }
        }
        return dp[a.length][b.length]
    }
}
