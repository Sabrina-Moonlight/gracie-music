/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.lyrics

/**
 * Decide si una letra sirve de verdad, sin fiarse de que traiga marcas de tiempo: hay proveedores
 * que mandan todas las líneas en 00:00 o texto plano. No depende de Android, para poder probarlo.
 */
object LyricsQuality {
    const val NONE = 0
    const val PLAIN = 1
    const val LINE = 2
    const val WORD = 3
    const val SYLLABLE = 4

    /** [lyrics] es la misma letra, salvo si sus tiempos estaban rotos: entonces va sin ellos. */
    data class Result(val tier: Int, val lyrics: String)

    private val TIMED_LINE = Regex("""^((?:\[\d{1,2}:\d{2}\.\d{2,3}] ?)+)(.*)$""")
    private val LINE_STAMP = Regex("""\[(\d{1,2}):(\d{2})\.(\d{2,3})]""")
    private val WORD_STAMP = Regex("""<(\d{1,2}):(\d{2})\.(\d{2,3})>""")
    private val ANY_TAG = Regex("""<[^>]*>|\{[^}]*\}""")
    private val METADATA = Regex("""^\[[A-Za-z#]+:.*]$""")

    /** [durationSec] es la duración de la canción; 0 o menos si no se sabe. */
    fun analyze(lyrics: String, durationSec: Int = 0): Result {
        val rows = unescape(lyrics).lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !METADATA.matches(it) }

        var textLines = 0
        var timedTextLines = 0
        val starts = ArrayList<Long>() // tiempos de las líneas principales (sin voz de fondo)
        val wordStarts = ArrayList<Long>()
        var hasStamps = false

        for (row in rows) {
            // Formato de palabras en línea aparte: <palabra:inicio:fin|...>
            if (isPackedWords(row)) {
                row.removeSurrounding("<", ">").split('|').forEach { part ->
                    part.split(':')[1].toDoubleOrNull()?.let { wordStarts.add((it * 1000).toLong()) }
                }
                continue
            }
            val timed = TIMED_LINE.matchEntire(row)
            val body = timed?.groupValues?.get(2) ?: row
            WORD_STAMP.findAll(body).forEach { wordStarts.add(millis(it)) }
            if (timed != null) hasStamps = true
            if (body.replace(ANY_TAG, "").isBlank()) continue
            textLines++
            if (timed != null) {
                timedTextLines++
                if ("{bg}" !in body) {
                    LINE_STAMP.findAll(timed.groupValues[1]).forEach { starts.add(millis(it)) }
                }
            }
        }

        if (textLines == 0) return Result(NONE, "")
        if (!hasStamps) return Result(PLAIN, lyrics)

        if (isBroken(starts, textLines, timedTextLines, durationSec)) {
            return Result(PLAIN, stripTiming(rows))
        }
        // Muy pocas líneas: no se toca, pero cualquier letra completa le gana.
        if (starts.size < 3) return Result(PLAIN, lyrics)

        val wordsOk = wordStarts.size > 1 && wordStarts.toSet().size * 2 >= wordStarts.size
        return Result(if (wordsOk) WORD else LINE, lyrics)
    }

    private fun isBroken(starts: List<Long>, textLines: Int, timedTextLines: Int, durationSec: Int): Boolean {
        // La mayoría de las líneas sin tiempo.
        if (timedTextLines * 2 < textLines) return true
        val size = starts.size
        if (size < 2) return false
        // Casi todas a la misma hora, o muchas en 00:00.
        if (starts.toSet().size * 2 < size) return true
        val zeros = starts.count { it == 0L }
        if (zeros > 1 && zeros * 4 > size) return true
        if (durationSec > 0) {
            // Tiempos más allá del final: es la letra de otra versión.
            if (starts.count { it > (durationSec + 15) * 1000L } * 5 > size) return true
            // Toda la letra apretada al principio de la canción.
            if (size >= 10 && durationSec > 60 && starts.max() < durationSec * 150L) return true
        }
        return false
    }

    /** Línea <palabra:inicio:fin[:espacio]|...>, el mismo formato que lee LyricsUtils. */
    private fun isPackedWords(row: String): Boolean {
        if (!row.startsWith("<") || !row.endsWith(">")) return false
        return row.removeSurrounding("<", ">").split('|').all { part ->
            val fields = part.split(':')
            fields.size in 3..4 && fields[1].toDoubleOrNull() != null && fields[2].toDoubleOrNull() != null
        }
    }

    private fun stripTiming(rows: List<String>): String = rows
        .filterNot { isPackedWords(it) }
        .map { (TIMED_LINE.matchEntire(it)?.groupValues?.get(2) ?: it).replace(ANY_TAG, "").trim() }
        .filter { it.isNotEmpty() }
        .joinToString("\n")

    private fun millis(match: MatchResult): Long {
        val (min, sec, frac) = match.destructured
        return min.toLong() * 60_000L + sec.toLong() * 1000L + frac.padEnd(3, '0').toLong()
    }

    private fun unescape(lyrics: String): String = lyrics
        .trim()
        .removePrefix("\"")
        .removeSuffix("\"")
        .replace("\\n", "\n")
        .replace("\\r", "")
}
