/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.lyrics

private val TIME_TAG = Regex("""\[\d+:\d{1,2}(?:[.:]\d+)?]""")
private val WORD_TAG = Regex("""<\d+:\d{1,2}(?:[.:]\d+)?>""")
private val SINGER_TAG = Regex("""\{(?:agent:[^}]*|bg)\}""")
private val INFO_LINE = Regex("""\[(?:ar|ti|al|au|by|offset|length|re|ve):[^\]]*]""", RegexOption.IGNORE_CASE)
// Línea con los tiempos de cada palabra: <palabra:inicio:fin:espacio|...>
private val WORD_DATA_LINE = Regex("""<[^<>]*:\d+(?:\.\d+)?:\d+(?:\.\d+)?(?::[01])?(?:\|[^<>]*)?>""")

/** Solo el texto de una letra, sin tiempos ni marcas, para leerla en la lista de resultados. */
fun lyricsPreview(lyrics: String): String =
    lyrics.lineSequence()
        .map { it.trim() }
        .filterNot { WORD_DATA_LINE.matches(it) || INFO_LINE.matches(it) }
        .map { it.replace(TIME_TAG, "").replace(WORD_TAG, "").replace(SINGER_TAG, "").trim() }
        .filter { it.isNotEmpty() }
        .joinToString("\n")
