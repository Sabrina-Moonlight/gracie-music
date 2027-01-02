/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */
package com.music.lrclib

import com.music.lrclib.models.Track
import com.music.lrclib.models.bestMatchingFor
import com.music.lrclib.models.bestMatchingForRelaxed
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

object LrcLib {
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
                url("https://lrclib.net")
            }

            expectSuccess = true
        }
    }

    // Patterns to clean from title
    private val titleCleanupPatterns = listOf(
        Regex("""\s*\(.*?(official|video|audio|lyrics|lyric|visualizer|hd|hq|4k|remaster|remix|live|acoustic|version|edit|extended|radio|clean|explicit).*?\)""", RegexOption.IGNORE_CASE),
        Regex("""\s*\[.*?(official|video|audio|lyrics|lyric|visualizer|hd|hq|4k|remaster|remix|live|acoustic|version|edit|extended|radio|clean|explicit).*?\]""", RegexOption.IGNORE_CASE),
        Regex("""\s*【.*?】"""),
        Regex("""\s*\|.*$"""),
        Regex("""\s*-\s*(official|video|audio|lyrics|lyric|visualizer).*$""", RegexOption.IGNORE_CASE),
        Regex("""\s*\(feat\..*?\)""", RegexOption.IGNORE_CASE),
        Regex("""\s*\(ft\..*?\)""", RegexOption.IGNORE_CASE),
        Regex("""\s*feat\..*$""", RegexOption.IGNORE_CASE),
        Regex("""\s*ft\..*$""", RegexOption.IGNORE_CASE),
    )

    // Patterns to extract primary artist
    private val artistSeparators = listOf(" & ", " and ", ", ", " x ", " X ", " feat. ", " feat ", " ft. ", " ft ", " featuring ", " with ")

    private fun cleanTitle(title: String): String {
        var cleaned = title.trim()
        for (pattern in titleCleanupPatterns) {
            cleaned = cleaned.replace(pattern, "")
        }
        return cleaned.trim()
    }

    private fun cleanArtist(artist: String): String {
        var cleaned = artist.trim()
        // Get primary artist (first one before any separator)
        for (separator in artistSeparators) {
            if (cleaned.contains(separator, ignoreCase = true)) {
                cleaned = cleaned.split(separator, ignoreCase = true, limit = 2)[0]
                break
            }
        }
        return cleaned.trim()
    }

    private suspend fun queryLyricsWithParams(
        trackName: String? = null,
        artistName: String? = null,
        albumName: String? = null,
        query: String? = null,
    ): List<Track> = runCatching {
        client.get("/api/search") {
            if (query != null) parameter("q", query)
            if (trackName != null) parameter("track_name", trackName)
            if (artistName != null) parameter("artist_name", artistName)
            if (albumName != null) parameter("album_name", albumName)
        }.body<List<Track>>()
    }.getOrDefault(emptyList())

    // Como Metrolist: en la búsqueda automática, la letra debe ser de la misma canción y artista.
    private val COMBINING_ACCENTS = Regex("""\p{InCombiningDiacriticalMarks}+""")
    private val APOSTROPHES = Regex("""['’‘`´]""")
    private val NOT_WORD = Regex("""[^\p{L}\p{M}\p{N}]+""")
    private val BRACKETS = Regex("""\(.*?\)|\[.*?\]|【.*?】""")
    private val FEAT_TAIL = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s.*$""", RegexOption.IGNORE_CASE)
    private val ARTIST_SPLIT = Regex("""[,&/+、]|\b(?:feat\.?|ft\.?|featuring|with|and|x)\b""", RegexOption.IGNORE_CASE)
    private val CHANNEL_SUFFIX = Regex("""\s*-\s*topic$|vevo$""", RegexOption.IGNORE_CASE)

    private fun normalizeForMatch(text: String): String =
        Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(COMBINING_ACCENTS, "")
            .replace(APOSTROPHES, "") // "Don't" y "Dont" son lo mismo
            .replace(NOT_WORD, " ")
            .trim()

    private fun coreTitle(title: String): String {
        val core = normalizeForMatch(title.replace(BRACKETS, " ").replace(FEAT_TAIL, ""))
        return core.ifEmpty { normalizeForMatch(title) }
    }

    private fun containsWords(text: String, words: String): Boolean = " $text ".contains(" $words ")

    internal fun isSameSong(
        wantedTitle: String,
        wantedArtist: String,
        foundTitle: String,
        foundArtist: String,
    ): Boolean {
        val wanted = coreTitle(wantedTitle)
        val found = coreTitle(foundTitle)
        if (wanted.isEmpty() || found.isEmpty()) return false
        if (!containsWords(wanted, found) && !containsWords(found, wanted)) return false

        fun artists(raw: String) =
            raw.replace(CHANNEL_SUFFIX, "").split(ARTIST_SPLIT).map(::normalizeForMatch).filter { it.isNotEmpty() }
        val wantedArtists = artists(wantedArtist)
        if (wantedArtists.isEmpty()) return true
        val foundArtists = artists(foundArtist)
        return wantedArtists.any { w ->
            foundArtists.any { f ->
                w.replace(" ", "") == f.replace(" ", "") || (w.length >= 4 && f.length >= 4 && (w.contains(f) || f.contains(w)))
            }
        }
    }

    /**
     * Para buscadores que a veces traen otra canción (KuGou, LrcCx): ¿es la buscada? Solo se compara
     * cuando ambos textos usan letras latinas, porque suelen escribir en chino lo que YouTube trae
     * romanizado (o al revés), y ahí se acepta. Sin datos del resultado, también se acepta.
     */
    fun isWantedSong(title: String, artist: String, foundTitle: String?, foundArtist: String?): Boolean {
        if (foundTitle.isNullOrBlank() || !isLatin(title) || !isLatin(foundTitle)) return true
        val found = foundArtist.orEmpty()
        val checkArtist = found.isNotBlank() && isLatin(artist) && isLatin(found)
        return isSameSong(title, if (checkArtist) artist else "", foundTitle, found)
    }

    /** ¿Se pudo comparar el título de verdad? (hay título y ambos usan letras latinas) */
    fun canCompareTitle(title: String, foundTitle: String?): Boolean =
        !foundTitle.isNullOrBlank() && isLatin(title) && isLatin(foundTitle)

    private fun isLatin(text: String): Boolean =
        text.all { !it.isLetter() || Character.UnicodeScript.of(it.code) == Character.UnicodeScript.LATIN }

    private suspend fun queryLyrics(
        artist: String,
        title: String,
        album: String? = null,
        accept: (Track) -> Boolean = { true },
    ): List<Track> {
        val cleanedTitle = cleanTitle(title)
        val cleanedArtist = cleanArtist(artist)
        
        // Strategy 1: Search with cleaned title and artist
        var results = queryLyricsWithParams(
            trackName = cleanedTitle,
            artistName = cleanedArtist,
            albumName = album
        ).filter { (it.syncedLyrics != null || it.plainLyrics != null) && accept(it) }
        
        if (results.isNotEmpty()) return results

        // El álbum de YouTube (single, deluxe...) puede no coincidir: mismo título y artista sin él,
        // antes de buscar solo por título y traer canciones de otros artistas.
        if (!album.isNullOrBlank()) {
            results = queryLyricsWithParams(
                trackName = cleanedTitle,
                artistName = cleanedArtist,
            ).filter { (it.syncedLyrics != null || it.plainLyrics != null) && accept(it) }

            if (results.isNotEmpty()) return results
        }
        
        // Strategy 2: Search with cleaned title only (artist might be different)
        results = queryLyricsWithParams(
            trackName = cleanedTitle
        ).filter { (it.syncedLyrics != null || it.plainLyrics != null) && accept(it) }
        
        if (results.isNotEmpty()) return results
        
        // Strategy 3: Use q parameter with combined search
        results = queryLyricsWithParams(
            query = "$cleanedArtist $cleanedTitle"
        ).filter { (it.syncedLyrics != null || it.plainLyrics != null) && accept(it) }
        
        if (results.isNotEmpty()) return results
        
        // Strategy 4: Use q parameter with just title
        results = queryLyricsWithParams(
            query = cleanedTitle
        ).filter { (it.syncedLyrics != null || it.plainLyrics != null) && accept(it) }
        
        if (results.isNotEmpty()) return results
        
        // Strategy 5: Try original title if different from cleaned
        if (cleanedTitle != title.trim()) {
            results = queryLyricsWithParams(
                trackName = title.trim(),
                artistName = artist.trim()
            ).filter { (it.syncedLyrics != null || it.plainLyrics != null) && accept(it) }
        }
        
        return results
    }

    suspend fun getLyrics(
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
    ) = runCatching {
        val tracks = queryLyrics(artist, title, album) { isSameSong(title, artist, it.trackName, it.artistName) }
        val cleanedTitle = cleanTitle(title)
        val cleanedArtist = cleanArtist(artist)

        val res = when {
            duration == -1 -> {
                tracks.bestMatchingFor(duration, cleanedTitle, cleanedArtist)?.let { track ->
                    resolveLyricsText(track)
                }?.let(LrcLib::Lyrics)
            }
            else -> {
                // Try with relaxed duration matching (±5 seconds instead of ±2)
                tracks.bestMatchingForRelaxed(duration)?.let { track ->
                    resolveLyricsText(track)
                }?.let(LrcLib::Lyrics)
            }
        }

        if (res != null) {
            return@runCatching res.text
        } else {
            throw IllegalStateException("Lyrics unavailable")
        }
    }

    suspend fun getAllLyrics(
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
        callback: (String) -> Unit,
    ) {
        val tracks = queryLyrics(artist, title, album)
        val cleanedTitle = cleanTitle(title)
        val cleanedArtist = cleanArtist(artist)
        var count = 0
        var plain = 0

        val sortedTracks = when {
            duration == -1 -> {
                tracks.sortedByDescending { track ->
                    var score = 0.0

                    if (track.hasWordSync == true && !track.lyricsfile.isNullOrBlank()) score += 2.0
                    else if (track.syncedLyrics != null) score += 1.0

                    val titleSimilarity = calculateStringSimilarity(cleanedTitle, track.trackName)
                    val artistSimilarity = calculateStringSimilarity(cleanedArtist, track.artistName)
                    score += (titleSimilarity + artistSimilarity) / 2.0
                    
                    score
                }
            }
            else -> {
                tracks.sortedWith(
                    compareBy<Track> { abs(it.duration.toInt() - duration) }
                        .thenByDescending { if (it.hasWordSync == true && !it.lyricsfile.isNullOrBlank()) 1 else 0 }
                )
            }
        }

        sortedTracks.forEach { track ->
            currentCoroutineContext().ensureActive()
            if (count <= 4) {
                val resolvedText = resolveLyricsText(track)
                val isSynced = (track.hasWordSync == true && !track.lyricsfile.isNullOrBlank()) || track.syncedLyrics != null
                if (resolvedText != null) {
                    if (duration == -1) {
                        // Solo letra sincronizada cuando no se conoce la duración
                        if (isSynced) {
                            count++
                            callback(resolvedText)
                        }
                    } else if (abs(track.duration.toInt() - duration) <= 5) {
                        if (isSynced) {
                            count++
                            callback(resolvedText)
                        } else if (plain == 0) {
                            count++
                            plain++
                            callback(resolvedText)
                        }
                    }
                }
            }
        }
    }

    /**
     * Devuelve la mejor letra de la pista: palabra por palabra (campo `lyricsfile`) si existe y
     * se puede leer; si no, la letra sincronizada por línea y, al final, el texto plano.
     */
    private fun resolveLyricsText(track: Track): String? {
        if (track.hasWordSync == true && !track.lyricsfile.isNullOrBlank()) {
            val wordSyncLrc = parseLyricsfileToWordSyncLrc(track.lyricsfile)
            if (!wordSyncLrc.isNullOrBlank()) return wordSyncLrc
        }
        return track.syncedLyrics ?: track.plainLyrics
    }

    private class ParsedWord(
        val text: String,
        val startTimeSec: Double,
        var endTimeSec: Double,
        val hasTrailingSpace: Boolean,
        /** false = el proveedor no mandó el fin de la palabra y hay que calcularlo. */
        val hasRealEnd: Boolean,
    )

    private class ParsedLine(
        var text: String,
        var startMs: Long,
        var endMs: Long?,
        val words: MutableList<ParsedWord> = mutableListOf(),
    )

    private fun extractYamlValue(line: String, key: String): String? {
        val trimmed = line.trimStart().removePrefix("-").trimStart()
        if (!trimmed.startsWith("$key:")) return null
        return trimmed.substringAfter("$key:").trim()
    }

    private fun unquoteYaml(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.length >= 2) {
            if (trimmed.startsWith("'") && trimmed.endsWith("'")) {
                return trimmed.substring(1, trimmed.length - 1).replace("''", "'")
            }
            if (trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
                return trimmed.substring(1, trimmed.length - 1).replace("\\\"", "\"").replace("\\\\", "\\")
            }
        }
        return trimmed
    }

    // Mismo escape que usa el resto de proveedores: ":" y "|" separan campos en la línea de palabras
    private fun escapeWord(text: String): String =
        text.replace("%", "%25").replace(":", "%3A").replace("|", "%7C")

    /**
     * Convierte el YAML `lyricsfile` de LRCLIB al formato de palabra por palabra de la app:
     *   [mm:ss.cc]texto
     *   <palabra:inicio:fin:espacio|palabra:inicio:fin:espacio>
     * Devuelve null si no hay ninguna línea con palabras.
     */
    internal fun parseLyricsfileToWordSyncLrc(lyricsfile: String): String? {
        if (lyricsfile.isBlank()) return null
        val parsedLines = mutableListOf<ParsedLine>()

        var inLinesBlock = false
        var currentLine: ParsedLine? = null
        var inWordsBlock = false
        var lineIndent = -1
        var currentWordText: String? = null
        var currentWordStartMs: Long? = null
        var currentWordEndMs: Long? = null

        fun commitCurrentWord() {
            val wordText = currentWordText
            val wordStart = currentWordStartMs
            if (wordText != null && wordStart != null) {
                val startSec = wordStart / 1000.0
                val endSec = (currentWordEndMs ?: wordStart) / 1000.0
                val clean = wordText.trim()
                if (clean.isNotEmpty()) {
                    // Un guion al final = la palabra sigue pegada a la siguiente sílaba (sin espacio)
                    val trailing = wordText.last().isWhitespace() || !clean.endsWith("-")
                    currentLine?.words?.add(ParsedWord(clean, startSec, maxOf(startSec, endSec), trailing, endSec > startSec))
                }
            }
            currentWordText = null
            currentWordStartMs = null
            currentWordEndMs = null
        }

        fun commitCurrentLine() {
            commitCurrentWord()
            currentLine?.let { line ->
                if (line.text.isNotBlank()) parsedLines.add(line)
            }
            currentLine = null
            inWordsBlock = false
            lineIndent = -1
        }

        for (rawLine in lyricsfile.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue

            val leadingSpaces = rawLine.indexOfFirst { !it.isWhitespace() }

            if (leadingSpaces == 0 && !trimmed.startsWith("-")) {
                if (trimmed.startsWith("lines:")) {
                    inLinesBlock = true
                } else if (inLinesBlock) {
                    commitCurrentLine()
                    inLinesBlock = false
                }
                continue
            }

            if (!inLinesBlock) continue

            val isListItem = trimmed.startsWith("- ") || trimmed == "-"

            if (isListItem) {
                val contentAfterDash = if (trimmed.startsWith("- ")) trimmed.substring(2).trim() else ""

                if (inWordsBlock && lineIndent != -1 && leadingSpaces > lineIndent) {
                    commitCurrentWord()
                    if (contentAfterDash.isNotEmpty()) {
                        extractYamlValue(contentAfterDash, "text")?.let { currentWordText = unquoteYaml(it) }
                        extractYamlValue(contentAfterDash, "start_ms")?.toLongOrNull()?.let { currentWordStartMs = it }
                        extractYamlValue(contentAfterDash, "end_ms")?.toLongOrNull()?.let { currentWordEndMs = it }
                    }
                } else {
                    commitCurrentLine()
                    lineIndent = leadingSpaces
                    currentLine = ParsedLine("", 0L, null)
                    inWordsBlock = false
                    if (contentAfterDash.isNotEmpty()) {
                        extractYamlValue(contentAfterDash, "text")?.let { currentLine?.text = unquoteYaml(it) }
                        extractYamlValue(contentAfterDash, "start_ms")?.toLongOrNull()?.let { currentLine?.startMs = it }
                        extractYamlValue(contentAfterDash, "end_ms")?.toLongOrNull()?.let { currentLine?.endMs = it }
                    }
                }
                continue
            }

            if (trimmed.startsWith("words:")) {
                inWordsBlock = true
                commitCurrentWord()
                continue
            }

            if (inWordsBlock) {
                extractYamlValue(trimmed, "text")?.let { currentWordText = unquoteYaml(it) }
                extractYamlValue(trimmed, "start_ms")?.toLongOrNull()?.let { currentWordStartMs = it }
                extractYamlValue(trimmed, "end_ms")?.toLongOrNull()?.let { currentWordEndMs = it }
            } else if (currentLine != null) {
                extractYamlValue(trimmed, "text")?.let { currentLine?.text = unquoteYaml(it) }
                extractYamlValue(trimmed, "start_ms")?.toLongOrNull()?.let { currentLine?.startMs = it }
                extractYamlValue(trimmed, "end_ms")?.toLongOrNull()?.let { currentLine?.endMs = it }
            }
        }
        commitCurrentLine()

        if (parsedLines.none { it.words.isNotEmpty() }) return null

        // Palabras sin fin: terminan donde empieza la siguiente (o al cierre de la línea)
        for ((l, line) in parsedLines.withIndex()) {
            for (w in line.words.indices) {
                val word = line.words[w]
                if (word.endTimeSec <= word.startTimeSec) {
                    val nextStart = if (w + 1 < line.words.size) {
                        line.words[w + 1].startTimeSec
                    } else {
                        line.endMs?.let { it / 1000.0 }
                            ?: lastWordEnd(word.startTimeSec, word.text, parsedLines.getOrNull(l + 1)?.startMs)
                    }
                    word.endTimeSec = maxOf(word.startTimeSec + 0.1, nextStart)
                }
            }
        }

        // Pausa a mitad de línea: si una palabra sin fin propio (o pegada a la siguiente) dura
        // demasiado, se recorta. No se tocan las sílabas de una palabra partida.
        for (line in parsedLines) {
            for (i in 0 until line.words.lastIndex) {
                val word = line.words[i]
                val touches = abs(word.endTimeSec - line.words[i + 1].startTimeSec) <= TOUCH_SECONDS
                if (word.hasTrailingSpace && (!word.hasRealEnd || touches) &&
                    word.endTimeSec - word.startTimeSec > PAUSE_MIN_SECONDS
                ) {
                    val hold = (word.text.count { it.isLetter() } * 0.25).coerceIn(0.9, 1.5)
                    word.endTimeSec = word.startTimeSec + hold
                }
            }
        }

        // Última palabra de cada línea: si no trae fin, o llega justo hasta la línea siguiente,
        // la pausa quedó dentro y seguiría iluminada. Dura solo lo que pide su largo.
        for ((l, line) in parsedLines.withIndex()) {
            val last = line.words.lastOrNull() ?: continue
            val nextStart = parsedLines.getOrNull(l + 1)?.startMs?.let { it / 1000.0 }
            val stretched = !last.hasRealEnd ||
                (nextStart != null && abs(last.endTimeSec - nextStart) <= TOUCH_SECONDS)
            if (stretched) {
                last.endTimeSec = minOf(last.endTimeSec, last.startTimeSec + lastWordHold(last.text))
            }
        }

        return buildString {
            parsedLines.forEach { line ->
                val timeMs = line.startMs
                appendLine(
                    String.format(
                        Locale.US, "[%02d:%02d.%02d]%s",
                        timeMs / 60000, (timeMs % 60000) / 1000, (timeMs % 1000) / 10, line.text,
                    ),
                )
                if (line.words.isNotEmpty()) {
                    val wordsData = line.words.joinToString("|") { word ->
                        String.format(
                            Locale.US, "%s:%.3f:%.3f:%d",
                            escapeWord(word.text), word.startTimeSec, word.endTimeSec,
                            if (word.hasTrailingSpace) 1 else 0,
                        )
                    }
                    appendLine("<$wordsData>")
                }
            }
        }
    }

    /**
     * Fin de la última palabra de una línea que no trae ningún fin: hasta la línea siguiente si
     * empieza pronto; si no, lo que pide su largo (misma regla que la app usa en otros formatos).
     */
    private fun lastWordEnd(start: Double, text: String, nextLineStartMs: Long?): Double {
        val next = nextLineStartMs?.let { it / 1000.0 }
        return if (next != null && next > start && next - start < 4.0) {
            next
        } else {
            start + lastWordHold(text)
        }
    }

    private const val TOUCH_SECONDS = 0.1

    /** Desde esta duración, una palabra a mitad de línea se considera que incluye una pausa. */
    private const val PAUSE_MIN_SECONDS = 1.8

    /** Cuánto se sostiene la última palabra de una línea (misma regla que usa la app). */
    private fun lastWordHold(text: String): Double =
        (text.count { it.isLetter() } * 0.3).coerceIn(1.2, 3.0)

    private fun calculateStringSimilarity(str1: String, str2: String): Double {
        val s1 = str1.trim().lowercase()
        val s2 = str2.trim().lowercase()
        
        if (s1 == s2) return 1.0
        if (s1.isEmpty() || s2.isEmpty()) return 0.0
        
        return when {
            s1.contains(s2) || s2.contains(s1) -> 0.8
            else -> {
                val maxLength = maxOf(s1.length, s2.length)
                val distance = levenshteinDistance(s1, s2)
                1.0 - (distance.toDouble() / maxLength)
            }
        }
    }

    private fun levenshteinDistance(str1: String, str2: String): Int {
        val len1 = str1.length
        val len2 = str2.length
        val matrix = Array(len1 + 1) { IntArray(len2 + 1) }
        
        for (i in 0..len1) matrix[i][0] = i
        for (j in 0..len2) matrix[0][j] = j
        
        for (i in 1..len1) {
            for (j in 1..len2) {
                val cost = if (str1[i - 1] == str2[j - 1]) 0 else 1
                matrix[i][j] = minOf(
                    matrix[i - 1][j] + 1,      // deletion
                    matrix[i][j - 1] + 1,      // insertion
                    matrix[i - 1][j - 1] + cost // substitution
                )
            }
        }
        
        return matrix[len1][len2]
    }

    suspend fun lyrics(
        artist: String,
        title: String,
    ) = runCatching {
        queryLyrics(artist = artist, title = title, album = null)
    }

    @JvmInline
    value class Lyrics(
        val text: String,
    ) {
        val sentences
            get() =
                runCatching {
                    buildMap {
                        put(0L, "")
                        text.trim().lines().filter { it.length >= 10 }.forEach {
                            put(
                                it[8].digitToInt() * 10L +
                                    it[7].digitToInt() * 100 +
                                    it[5].digitToInt() * 1000 +
                                    it[4].digitToInt() * 10000 +
                                    it[2].digitToInt() * 60 * 1000 +
                                    it[1].digitToInt() * 600 * 1000,
                                it.substring(10),
                            )
                        }
                    }
                }.getOrNull()
    }
}


