/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.lyrics

import java.text.Normalizer

/**
 * Parte en sílabas las palabras de las letras que traen tiempo por palabra pero no por sílaba,
 * para que la pantalla de letras las ilumine sílaba por sílaba (como "se-ver", "walk-ing").
 *
 * - Solo inglés: toda palabra se corta con reglas de inglés. Si la canción no es inglesa, no se toca.
 * - Solo palabras "enteras": si el proveedor ya partió la palabra en sílabas, no se toca.
 * - "i" + vocal tras consonante (ria, vio, pia) suena junta: no se corta, ni aunque venga así del proveedor.
 * - El tiempo de la palabra se reparte entre sus sílabas según el tamaño de cada una.
 */
object LyricsSyllables {
    /** Interruptor general (se conectará a ajustes en otra entrega). */
    @Volatile
    var enabled: Boolean = true

    /**
     * Volumen de la voz de la canción que se está leyendo (si ya se pudo sacar del audio en caché).
     * Si no es null, los cortes de sílaba calculados por reglas se afinan con él. Null = como antes.
     * Quien lo pone debe quitarlo (null) al terminar de leer la letra.
     */
    @Volatile
    var audioEnvelope: AudioEnvelope? = null

    private enum class Lang { EN, ES }

    fun apply(entries: List<LyricsEntry>): List<LyricsEntry> {
        if (!enabled) return entries
        // Con el audio a mano, primero se recortan los finales de palabra que se estiraron sobre una pausa
        val env = audioEnvelope
        val joined = joinGlides(entries)
        return splitAll(if (env != null) trimStretchedEnds(joined, env) else joined)
    }

    /**
     * Junta los trozos que el proveedor partió entre una "i" y su vocal (vi|o -> vio, glo|ri|a -> glo|ria),
     * en cualquier idioma. Conserva el inicio del primer trozo y el fin del segundo.
     */
    private fun joinGlides(entries: List<LyricsEntry>): List<LyricsEntry> {
        return entries.map { entry ->
            val words = entry.words ?: return@map entry
            val out = ArrayList<WordTimestamp>(words.size)
            var word = "" // lo que va de la palabra actual
            for (next in words) {
                val prev = out.lastOrNull()?.takeIf { !it.hasTrailingSpace }
                if (prev == null) word = ""
                val at = word.length
                word += next.text
                if (prev != null && !prev.isLineTimed && !next.isLineTimed &&
                    prev.isBackground == next.isBackground && isGlide(word, at - 1)
                ) {
                    out[out.lastIndex] = prev.copy(
                        text = prev.text + next.text,
                        endTime = next.endTime,
                        hasTrailingSpace = next.hasTrailingSpace,
                    )
                } else {
                    out.add(next)
                }
            }
            if (out.size == words.size) entry else entry.copy(words = out)
        }
    }

    /**
     * ¿La "i" de la posición [i] se canta junta con la vocal que sigue? Solo tras consonante y sin tilde
     * ("rí-a" sí son dos). Con "e" solo en "-ien" (a-lien, au-dience), no en di-et, sci-ence ni hap-pi-er.
     */
    private fun isGlide(word: String, i: Int): Boolean {
        if (i < 1 || i + 1 >= word.length) return false
        val w = word.lowercase()
        val before = w[i - 1]
        if (w[i] != 'i' || !before.isLetter() || before in "aeiouáéíóúü" || w.startsWith("giant") || w.startsWith("triumph")) return false
        if (w[i + 1] in "aouáóú") return true
        return before !in "cs" && IEN_END_REGEX.matches(w.substring(i).trimEnd { !it.isLetter() })
    }

    /**
     * Recorta el fin de las palabras que cierran donde empieza la siguiente (o última de la línea)
     * cuando el audio muestra que la voz se apagó antes. Cualquier idioma. Si algo falla, queda igual.
     */
    private fun trimStretchedEnds(entries: List<LyricsEntry>, env: AudioEnvelope): List<LyricsEntry> {
        return try {
            // Si el proveedor manda finales reales (LrcRed y otros TTML), no se recortan con el audio:
            // una voz que se apaga poco a poco hacía que la palabra se cerrara antes de tiempo.
            if (hasRealEnds(entries)) return entries
            entries.map { entry ->
                val words = entry.words
                if (words.isNullOrEmpty()) {
                    entry
                } else {
                    var changed = false
                    val out = words.mapIndexed { i, word ->
                        val next = words.getOrNull(i + 1)
                        val closesWord = word.hasTrailingSpace || i == words.lastIndex
                        val suspect = i == words.lastIndex || (next != null && next.startTime - word.endTime < TOUCH_SECONDS)
                        if (!closesWord || !suspect || word.isLineTimed || word.text.none { it.isLetter() }) {
                            word
                        } else {
                            val newEnd = WordEndTrimmer.trimEnd(env, word.startTime, word.endTime)
                            // No dejar la palabra casi a 0 ms: se cerraba de golpe y saltaba a la siguiente.
                            val nextCap = next?.startTime
                            val safeEnd = when {
                                nextCap != null && nextCap > word.startTime ->
                                    maxOf(newEnd, minOf(word.startTime + 0.22, nextCap))
                                else ->
                                    maxOf(newEnd, word.startTime + 0.22)
                            }.coerceAtMost(word.endTime)
                            if (safeEnd < word.endTime) {
                                changed = true
                                word.copy(endTime = safeEnd)
                            } else {
                                word
                            }
                        }
                    }
                    if (changed) entry.copy(words = out) else entry
                }
            }
        } catch (e: Exception) {
            entries
        }
    }

    /**
     * ¿Los finales vienen del proveedor? Si el fin de una palabra es solo "el inicio de la
     * siguiente", nunca queda un hueco pequeño entre dos palabras de una línea; si aparecen
     * varios, el proveedor marca el fin de verdad.
     */
    private fun hasRealEnds(entries: List<LyricsEntry>): Boolean {
        var pairs = 0
        var gaps = 0
        for (entry in entries) {
            val words = entry.words ?: continue
            for (i in 0 until words.lastIndex) {
                pairs++
                val gap = words[i + 1].startTime - words[i].endTime
                if (gap > REAL_GAP_MIN_SECONDS && gap < REAL_GAP_MAX_SECONDS) gaps++
            }
        }
        return gaps >= 3 && gaps * 20 >= pairs
    }

    private const val REAL_GAP_MIN_SECONDS = 0.02
    private const val REAL_GAP_MAX_SECONDS = 0.3

    private fun splitAll(entries: List<LyricsEntry>): List<LyricsEntry> {
        return try {
            if (entries.none { !it.words.isNullOrEmpty() }) return entries
            val songLang = detectLanguage(entries) ?: return entries
            // 1) Ritmo de toda la canción: muestras de cada línea (palabras enteras y sílabas reales del proveedor)
            val langs = entries.map { lineLanguage(it.text, songLang) }
            val samples = entries.mapIndexed { idx, e ->
                val w = e.words
                if (w.isNullOrEmpty()) emptyList<Double>() else paceSamples(w, langs[idx])
            }
            val allSamples = samples.flatten()
            val songPace = if (allSamples.size >= 5) median(allSamples).coerceIn(MIN_PACE, MAX_PACE) else DEFAULT_PACE
            // 2) Cada línea reparte con su propio ritmo mezclado con el de la canción
            entries.mapIndexed { idx, entry ->
                val words = entry.words
                if (words.isNullOrEmpty()) {
                    entry
                } else {
                    val split = splitWords(words, langs[idx], blendPace(samples[idx], songPace))
                    if (split === words) entry else entry.copy(words = split)
                }
            }
        } catch (e: Exception) {
            entries
        }
    }

    // ---------------------------------------------------------------------------------------
    // Idioma de la canción
    // ---------------------------------------------------------------------------------------

    private val EN_WORDS = setOf(
        "the", "you", "and", "to", "it", "in", "my", "that", "is", "of", "your", "be", "we", "but",
        "all", "for", "on", "this", "with", "just", "i", "i'm", "it's", "don't", "can't", "you're",
        "i'll", "know", "like", "what", "when", "oh", "yeah", "they", "she", "he", "was", "are",
    )
    private val ES_WORDS = setOf(
        "que", "el", "los", "las", "del", "una", "por", "para", "con", "pero", "como", "muy", "más",
        "qué", "está", "eres", "soy", "yo", "tú", "mi", "tu", "te", "lo", "se", "es", "en", "un",
        "y", "de", "cuando", "porque", "todo", "nada", "tengo", "quiero",
        // Español cantado (letras comidas)
        "pa'", "pa'l", "to'", "na'", "ta'", "e'",
    )
    // Palabras de otros idiomas parecidos (francés, portugués, italiano, alemán): si ganan, no se toca nada
    private val OTHER_WORDS = setOf(
        "je", "est", "pas", "vous", "nous", "une", "les", "des", "du", "qui", "ça", "être", "mais",
        "dans", "avec", "sur", "não", "você", "eu", "meu", "minha", "uma", "um", "é", "il", "che",
        "non", "sono", "per", "di", "ti", "mio", "mia", "ich", "und", "nicht", "das", "ist", "ein",
        "mir", "dir", "wir", "sie", "der", "die",
    )

    private fun detectLanguage(entries: List<LyricsEntry>): Lang? {
        var en = 0
        var es = 0
        var other = 0
        for (entry in entries) {
            // El apóstrofe curvo (’) cuenta igual que el recto: pa’, i’m
            for (token in entry.text.lowercase().replace('’', '\'').split(NON_WORD)) {
                if (token.isEmpty()) continue
                if (token in EN_WORDS) en++
                if (token in ES_WORDS) es++
                if (token in OTHER_WORDS) other++
            }
        }
        return if (en >= 2 && en >= es && en > other) Lang.EN else null
    }

    private val NON_WORD = Regex("[^\\p{L}'’]+")

    /** Solo inglés: toda línea se corta con reglas de inglés. */
    private fun lineLanguage(@Suppress("UNUSED_PARAMETER") text: String, @Suppress("UNUSED_PARAMETER") songLang: Lang): Lang = Lang.EN

    /** Solo inglés: toda palabra se corta con reglas de inglés (las tildes se quitan antes, en [foldMacrons]). */
    private fun wordLang(@Suppress("UNUSED_PARAMETER") core: String, @Suppress("UNUSED_PARAMETER") lineLang: Lang): Lang = Lang.EN

    // ---------------------------------------------------------------------------------------
    // Partir las palabras de una línea
    // ---------------------------------------------------------------------------------------

    private fun splitWords(words: List<WordTimestamp>, songLang: Lang, pace: Double): List<WordTimestamp> {
        var changed = false
        val out = ArrayList<WordTimestamp>(words.size + 4)
        var i = 0
        while (i < words.size) {
            val word = words[i]
            val startsWord = i == 0 || words[i - 1].hasTrailingSpace
            if (startsWord && !word.hasTrailingSpace && i < words.lastIndex) {
                // Palabra que el proveedor ya trae partida en trozos (nev|er, timel|ess)
                var j = i
                while (j < words.lastIndex && !words[j].hasTrailingSpace) j++
                val group = words.subList(i, j + 1)
                val fixed = recutProviderPieces(group, songLang)
                if (fixed != null) {
                    changed = true
                    out.addAll(fixed)
                } else {
                    out.addAll(group)
                }
                i = j + 1
                continue
            }
            val isLast = i == words.lastIndex
            val whole = startsWord && (isLast || word.hasTrailingSpace)
            // El fin de la palabra no es fiable si es la última de la línea o si termina justo donde
            // empieza la siguiente: en esos casos el fin puede incluir una pausa (LRC enriquecido).
            val next = words.getOrNull(i + 1)
            val tailSuspect = isLast || (next != null && next.startTime - word.endTime < TOUCH_SECONDS)
            val pieces = if (whole && !word.isLineTimed) splitOne(word, songLang, tailSuspect, pace) else null
            if (pieces == null) {
                out.add(word)
            } else {
                changed = true
                out.addAll(pieces)
            }
            i++
        }
        return if (changed) out else words
    }

    /**
     * Palabra que el proveedor ya partió: si trae las mismas sílabas que nuestras reglas pero con el
     * corte en otro sitio (nev-er -> ne-ver, timel-ess -> time-less), se mueve el corte y se
     * conservan los tiempos del proveedor. Si el número de sílabas no coincide, no se toca.
     */
    private fun recutProviderPieces(pieces: List<WordTimestamp>, songLang: Lang): List<WordTimestamp>? {
        val first = pieces[0]
        if (pieces.any { it.isLineTimed || it.isBackground != first.isBackground }) return null
        val text = pieces.joinToString("") { it.text }
        // Dicha rápido: se junta, con el inicio y el fin del proveedor. Sus tiempos son reales, así
        // que solo si es rapidísima, o si los cortes van entre vocales (be|ing) y se dicen seguidas.
        val spoken = pieces.last().endTime - first.startTime
        var offset = 0
        val allSmooth = pieces.dropLast(1).all { offset += it.text.length; isSmoothCut(text, offset) }
        if (pieces.size > 1 && text.none { it == '-' } &&
            (spoken < pieces.size * MIN_AUDIBLE_SECONDS || (allSmooth && spoken < pieces.size * SMOOTH_SYLLABLE_SECONDS))
        ) {
            return listOf(
                first.copy(text = text, endTime = pieces.last().endTime, hasTrailingSpace = pieces.last().hasTrailingSpace),
            )
        }
        var start = 0
        while (start < text.length && !text[start].isLetter()) start++
        var end = text.length
        while (end > start && !text[end - 1].isLetter()) end--
        if (end - start < 3) return null
        // Vocales con raya (Satānās, Ghost, latín): para calcular los cortes valen como la letra normal
        val core = foldMacrons(text.substring(start, end))
        if (!core.all { isAllowedChar(it) }) return null
        // Letra alargada (loooove): el proveedor sabe mejor dónde cae cada trozo
        if (MELISMA_REGEX.containsMatchIn(core)) return null

        val lang = wordLang(core, songLang)
        // Tres letras con dos sílabas solo se parten si están en la lista (una, eso, día / any, ago)
        if (core.length < 4 && !isShortSplittable(core, lang)) return null
        val cuts = syllableCuts(core, lang == Lang.ES)
        if (cuts.isEmpty()) {
            // Una sola sílaba para la app (ton|gue -> tongue): se juntan los trozos del proveedor
            if (pieces.size > 1 && lang != Lang.ES && isSilentGue(core.lowercase())) {
                return listOf(
                    first.copy(text = text, endTime = pieces.last().endTime, hasTrailingSpace = pieces.last().hasTrailingSpace),
                )
            }
            return null
        }

        val bounds = ArrayList<Int>()
        bounds.add(0)
        for (c in cuts) bounds.add(start + c)
        bounds.add(text.length)

        // Distinto número de sílabas (con-sider-ation -> con-si-de-ra-tion): el proveedor pone el
        // tiempo, la app pone los cortes.
        if (cuts.size + 1 != pieces.size) return retimeProviderPieces(pieces, text, bounds)

        var same = true
        var pos = 0
        for (k in 0 until pieces.size - 1) {
            pos += pieces[k].text.length
            if (pos != bounds[k + 1]) same = false
        }
        if (same) return null
        return pieces.mapIndexed { k, p -> p.copy(text = text.substring(bounds[k], bounds[k + 1])) }
    }

    private const val MIN_SYLLABLE_SECONDS = 0.06

    /** Desde esta media por sílaba, los cortes con consonante (walk-ing, ba-by) se muestran siempre. */
    private const val CLEAR_SYLLABLE_SECONDS = 0.15

    /** Por debajo de la anterior solo se parte si el audio muestra el corte; por debajo de esta, nunca. */
    private const val MIN_AUDIBLE_SECONDS = 0.11

    /** Los cortes entre vocales (be-ing, go-ing) casi no se oyen: solo si la palabra se canta despacio. */
    private const val SMOOTH_SYLLABLE_SECONDS = 0.28

    /** ¿El corte en [at] cae entre dos sonidos de vocal, sin consonante que lo marque? */
    private fun isSmoothCut(text: String, at: Int): Boolean {
        if (at <= 0 || at >= text.length) return false
        val before = text[at - 1].lowercaseChar()
        val after = text[at].lowercaseChar()
        return before in "aeiouywáéíóú" && after in "aeiouáéíóú"
    }

    /** Palabras españolas de 3 letras y 2 sílabas sin tilde (en inglés "one", "are", "ice" no entran). */
    private val ES_THREE_LETTER = setOf(
        "una", "uno", "eso", "ese", "esa", "era", "ojo", "ola", "oro", "ira", "ala", "ama", "amo", "ave",
        "uva", "ida", "ido", "eje", "eco", "oso", "uso", "ata", "oda", "sea", "vea", "tea", "leo", "veo", "feo",
    )

    /** Palabras inglesas de 3 letras y 2 sílabas (any = a-ny, ago = a-go). Solo estas se parten; las demás de 3 letras no. */
    private val EN_THREE_LETTER = setOf(
        "any", "ago", "ado", "ego", "emo", "emu", "ova", "aha", "oho",
    )

    /**
     * ¿Palabra de 3 letras que sí se parte? Con tilde o ñ (día, mía, así, uña) o de la lista del
     * idioma de la palabra: español (una, eso) o inglés (any, ago).
     */
    private fun isShortSplittable(core: String, lang: Lang): Boolean =
        core.any { it in "áéíóúüñÁÉÍÓÚÜÑ" } ||
            core.lowercase().let { if (lang == Lang.ES) it in ES_THREE_LETTER else it in EN_THREE_LETTER }

    /**
     * Los trozos del proveedor son puntos de tiempo: cada uno cubre un rango de letras entre su
     * inicio y el inicio del siguiente (el último, hasta su fin). Cada sílaba de la app toma su
     * inicio y su fin con una línea recta por letras sobre esos rangos. El inicio de la primera y
     * el fin de la última no cambian. Ninguna sílaba dura menos de [MIN_SYLLABLE_SECONDS]; si la
     * palabra es tan corta que no cabe, se deja el corte del proveedor (null).
     */
    private fun retimeProviderPieces(
        pieces: List<WordTimestamp>,
        text: String,
        bounds: List<Int>,
    ): List<WordTimestamp>? {
        val n = bounds.size - 1
        val last = pieces.last()
        val total = last.endTime - pieces[0].startTime
        if (n < 2 || total <= 0.0 || total < n * MIN_SYLLABLE_SECONDS) return null

        val pb = IntArray(pieces.size + 1)
        for (k in pieces.indices) pb[k + 1] = pb[k] + pieces[k].text.length
        if (pb[pieces.size] != text.length) return null
        val pt = DoubleArray(pieces.size + 1) { if (it < pieces.size) pieces[it].startTime else last.endTime }
        for (k in 0 until pieces.size) if (pt[k + 1] < pt[k]) return null

        fun timeAt(pos: Int): Double {
            var k = 0
            while (k < pieces.size - 1 && pos >= pb[k + 1]) k++
            val len = pb[k + 1] - pb[k]
            val f = if (len > 0) ((pos - pb[k]).toDouble() / len).coerceIn(0.0, 1.0) else 0.0
            return pt[k] + f * (pt[k + 1] - pt[k])
        }

        val b = DoubleArray(n + 1)
        b[0] = pieces[0].startTime
        b[n] = last.endTime
        for (j in 1 until n) b[j] = timeAt(bounds[j])
        // Piso de duración: primero hacia delante, luego hacia atrás (los extremos no se mueven).
        for (j in 1 until n) b[j] = maxOf(b[j], b[j - 1] + MIN_SYLLABLE_SECONDS)
        for (j in n - 1 downTo 1) b[j] = minOf(b[j], b[j + 1] - MIN_SYLLABLE_SECONDS)

        return List(n) { j ->
            pieces[0].copy(
                text = text.substring(bounds[j], bounds[j + 1]),
                startTime = b[j],
                endTime = b[j + 1],
                hasTrailingSpace = if (j == n - 1) last.hasTrailingSpace else false,
            )
        }
    }

    private val MELISMA_REGEX = Regex("(.)\\1\\1", RegexOption.IGNORE_CASE)

    /** Devuelve las sílabas de la palabra con su tiempo, o null si no hay que partirla. */
    private fun splitOne(word: WordTimestamp, songLang: Lang, tailSuspect: Boolean, pace: Double): List<WordTimestamp>? {
        val text = word.text
        val duration = word.endTime - word.startTime
        if (text.length < 3 || duration <= 0.0) return null

        // Quitar signos de puntuación del principio y del final ("(love," -> "love")
        var start = 0
        while (start < text.length && !text[start].isLetter()) start++
        var end = text.length
        while (end > start && !text[end - 1].isLetter()) end--
        // "goin'" lleva el apóstrofe dentro de la palabra
        if (end - start >= 3 && end < text.length && (text[end] == '\'' || text[end] == '’') &&
            text.substring(end - 2, end).equals("in", ignoreCase = true)
        ) {
            end++
        }
        if (end - start < 3) return null
        // Vocales con raya (Satānās, Ghost, latín): para calcular los cortes valen como la letra normal
        val core = foldMacrons(text.substring(start, end))
        val cuts: List<Int>
        if (core.contains('-')) {
            // Palabra con guion (heart-break, so-called): cada parte se corta sola y el guion se queda con la de antes
            cuts = hyphenCuts(core, songLang) ?: return null
        } else {
            if (!core.all { isAllowedChar(it) }) return null
            val lang = wordLang(core, songLang)
            // Tres letras con dos sílabas solo se parten si están en la lista (una, eso, día / any, ago)
            if (core.length < 4 && !isShortSplittable(core, lang)) return null
            cuts = syllableCuts(core, lang == Lang.ES)
        }
        // Dicha seguida: los cortes entre vocales no se marcan (be-ing -> being)
        val heard = if (duration < (cuts.size + 1) * SMOOTH_SYLLABLE_SECONDS) {
            cuts.filterNot { isSmoothCut(core, it) }
        } else {
            cuts
        }
        if (heard.isEmpty()) return null

        // Trozos: el primero lleva la puntuación de delante, el último la de detrás
        val bounds = ArrayList<Int>()
        bounds.add(0)
        for (c in heard) bounds.add(start + c)
        bounds.add(text.length)

        val n = bounds.size - 1
        // Dicha rapidísimo: se ve entera
        if (duration < n * MIN_AUDIBLE_SECONDS) return null
        val sylTexts = List(n) { k -> text.substring(maxOf(bounds[k], start), minOf(bounds[k + 1], end)) }
        // Letra alargada (loooove) o palabra con guion: la sílaba que se sostiene es la última
        val plain = !MELISMA_REGEX.containsMatchIn(core) && !core.contains('-')
        val stressed = if (plain) stressedSyllable(core, heard, wordLang(core, songLang) == Lang.ES) else n - 1
        val byRules = spreadSyllableTime(sylTexts, word.startTime, word.endTime, stressed, plain && !tailSuspect, pace)
        // Con el audio a mano, los cortes se mueven a las bajadas de volumen de la voz (si las hay)
        val envelope = audioEnvelope
        val b = if (envelope != null) SyllableBoundaryRefiner.refine(envelope, byRules) else byRules
        // Palabra rápida: solo se parte si en el audio se nota algún corte (refine devolvió otro arreglo)
        if (duration < n * CLEAR_SYLLABLE_SECONDS && b === byRules) return null

        return List(n) { k ->
            word.copy(
                text = text.substring(bounds[k], bounds[k + 1]),
                startTime = b[k],
                endTime = b[k + 1],
                hasTrailingSpace = if (k == n - 1) word.hasTrailingSpace else false,
            )
        }
    }

    /**
     * Cortes de una palabra con guion: uno después de cada guion y, dentro de cada parte, los suyos.
     * Null si alguna parte trae caracteres raros (no se toca la palabra).
     */
    private fun hyphenCuts(core: String, songLang: Lang): List<Int>? {
        val parts = core.split('-')
        val cuts = ArrayList<Int>()
        var pos = 0
        for ((idx, part) in parts.withIndex()) {
            if (part.isNotEmpty()) {
                if (!part.all { isAllowedChar(it) }) return null
                val lang = wordLang(part, songLang)
                if (part.length >= 4 || isShortSplittable(part, lang)) {
                    for (c in syllableCuts(part, lang == Lang.ES)) cuts.add(pos + c)
                }
            }
            pos += part.length
            if (idx < parts.size - 1) {
                pos += 1
                if (part.isNotEmpty()) cuts.add(pos)
            }
        }
        return cuts.filter { it in 1 until core.length }.distinct().sorted()
    }

    /** Final de palabra que en inglés se canta corto y flojo (wa-ter, ba-by, mo-ther, o-pen, lit-tle, walk-ing). */
    private val WEAK_TAIL_REGEX = Regex("^[^aeiouy]{0,3}(er|ers|or|ors|ar|le|les|el|en|ed|es|y|ey|ing|in|ness|less|ful|ment|ly)$")

    /**
     * Peso de tiempo de una sílaba: 1 por la vocal + un poco por consonantes y vocales extra.
     * La última sílaba pesa x1.2 (se alarga al final de la palabra), salvo que sea un final flojo
     * ([WEAK_TAIL_REGEX]) de una palabra de varias sílabas, que se canta corto: [weakTailCheck] = true.
     */
    private fun timingWeight(piece: String, isLast: Boolean, weakTailCheck: Boolean = false): Double {
        val letters = piece.filter { it.isLetter() }
        if (letters.isEmpty()) return 1.0
        val vowels = letters.count { it.lowercaseChar() in "aeiouyáéíóúüāēīōū" }
        val consonants = letters.length - vowels
        var w = 1.0 + 0.2 * minOf(consonants, 3) + 0.3 * minOf(maxOf(vowels - 1, 0), 2)
        if (isLast && !(weakTailCheck && WEAK_TAIL_REGEX.matches(letters.lowercase()))) w *= 1.2
        return w
    }

    /** La sílaba acentuada pesa un poco más (se canta más larga). */
    private const val STRESS_BOOST = 1.35

    /** Una sílaba puede cantarse hasta esta cantidad de veces más lenta que el ritmo de la línea. */
    private const val LONG_WORD_FACTOR = 1.5

    /** Ritmo por defecto (segundos por unidad de peso) y sus límites cuando se mide en la línea. */
    private const val DEFAULT_PACE = 0.20
    private const val MIN_PACE = 0.10
    private const val MAX_PACE = 0.45

    /** Si una palabra termina a menos de esto de donde empieza la siguiente, su fin puede incluir una pausa. */
    private const val TOUCH_SECONDS = 0.03

    /**
     * Reparte el tiempo de una palabra entre sus sílabas y devuelve los n+1 límites (el inicio de la
     * primera y el fin de la última no cambian).
     * - Cada sílaba pesa según lo que se canta: vocal, consonantes, acento y final de palabra.
     * - Palabra normal o rápida: TODO el tiempo se reparte en proporción a esos pesos, así cada
     *   sílaba cae dentro del tiempo de la palabra.
     * - Palabra larga (más de LONG_WORD_FACTOR veces el ritmo de la línea): las sílabas que no se
     *   sostienen duran lo normal para esa línea, y la sostenida se lleva el resto. Si el fin de la
     *   palabra no es fiable (puede incluir una pausa), la sostenida es la última: así las primeras
     *   sílabas se encienden a tiempo y no al final.
     */
    private fun spreadSyllableTime(
        sylls: List<String>,
        start: Double,
        end: Double,
        stressed: Int,
        endIsReliable: Boolean,
        pace: Double,
    ): DoubleArray {
        val n = sylls.size
        val duration = end - start
        val w = DoubleArray(n) { k ->
            timingWeight(sylls[k], k == n - 1, n >= 2 && k != stressed) * (if (n >= 2 && k == stressed) STRESS_BOOST else 1.0)
        }
        val totalW = w.sum()
        val len = DoubleArray(n)
        if (duration <= totalW * pace * LONG_WORD_FACTOR) {
            for (k in 0 until n) len[k] = duration * w[k] / totalW
        } else {
            val held = if (endIsReliable) stressed else n - 1
            var used = 0.0
            for (k in 0 until n) {
                if (k == held) continue
                len[k] = w[k] * pace * LONG_WORD_FACTOR
                used += len[k]
            }
            len[held] = duration - used
        }
        val b = DoubleArray(n + 1)
        b[0] = start
        for (k in 0 until n) b[k + 1] = b[k] + len[k]
        b[n] = end
        // Piso de duración: ninguna sílaba tan corta que la pasada se vea como un parpadeo.
        // Primero hacia delante, luego hacia atrás (los extremos no se mueven).
        for (j in 1 until n) b[j] = maxOf(b[j], b[j - 1] + MIN_SYLLABLE_SECONDS)
        for (j in n - 1 downTo 1) b[j] = minOf(b[j], b[j + 1] - MIN_SYLLABLE_SECONDS)
        return b
    }

    /**
     * Muestras del ritmo de quien canta en una línea: segundos que tarda cada unidad de peso de
     * sílaba. Salen de las palabras enteras (tiempo de la palabra / peso de sus sílabas) y de las
     * palabras que el proveedor ya trae partidas en sílabas (sus tiempos son reales). La última
     * palabra de la línea no cuenta (su fin suele estirarse hasta la línea siguiente), ni las
     * demasiado cortas o largas.
     */
    private fun paceSamples(words: List<WordTimestamp>, songLang: Lang): List<Double> {
        val out = ArrayList<Double>()
        var i = 0
        while (i < words.lastIndex) {
            var j = i
            while (j < words.lastIndex && !words[j].hasTrailingSpace) j++
            if (j >= words.lastIndex) break
            val group = words.subList(i, j + 1)
            if (group.none { it.isLineTimed }) {
                val d = group.last().endTime - group.first().startTime
                if (d >= 0.08 && d <= 1.6) {
                    val weight = if (group.size == 1) {
                        wordWeight(group[0].text, songLang)
                    } else {
                        group.indices.sumOf { timingWeight(group[it].text, it == group.lastIndex, true) }
                    }
                    if (weight != null && weight > 0.0) out.add(d / weight)
                }
            }
            i = j + 1
        }
        return out
    }

    /** Ritmo de la línea: su propio ritmo pesa más cuanto más muestras tiene; si no, manda el de la canción. */
    private fun blendPace(line: List<Double>, songPace: Double): Double {
        if (line.isEmpty()) return songPace
        val lineWeight = if (line.size >= 4) 0.6 else if (line.size >= 2) 0.4 else 0.15
        return (lineWeight * median(line) + (1.0 - lineWeight) * songPace).coerceIn(MIN_PACE, MAX_PACE)
    }

    private fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        return sorted[sorted.size / 2]
    }

    /** Suma de los pesos de tiempo de las sílabas de una palabra entera; null si no se puede calcular. */
    private fun wordWeight(text: String, songLang: Lang): Double? {
        var start = 0
        while (start < text.length && !text[start].isLetter()) start++
        var end = text.length
        while (end > start && !text[end - 1].isLetter()) end--
        if (end - start < 1) return null
        val core = foldMacrons(text.substring(start, end))
        if (core.contains('-') || !core.all { isAllowedChar(it) }) return null
        val lang = wordLang(core, songLang)
        val cuts: List<Int> = if (core.length < 4 && !isShortSplittable(core, lang)) {
            emptyList()
        } else {
            syllableCuts(core, lang == Lang.ES)
        }
        val bounds = ArrayList<Int>()
        bounds.add(0)
        bounds.addAll(cuts)
        bounds.add(core.length)
        var sum = 0.0
        for (k in 0 until bounds.size - 1) {
            sum += timingWeight(core.substring(bounds[k], bounds[k + 1]), k == bounds.size - 2, bounds.size > 2)
        }
        return sum
    }

    /** Inicios que casi nunca llevan el acento en inglés (a-way, be-cause, de-cide, re-turn). */
    private val EN_UNSTRESSED_FIRST = setOf("a", "be", "de", "re")

    /**
     * Palabras inglesas donde el acento NO cae en la primera sílaba (for-GET, to-NIGHT, un-der-STAND).
     * Palabra en minúscula -> posición (0, 1, 2...) de la sílaba que se sostiene al cantar.
     */
    private val EN_STRESS_AT: Map<String, Int> = HashMap<String, Int>().apply {
        val second = """
            effect forever forevermore forget forgot forgive forgave forbid forsake forlorn forgotten forbidden
            tonight today tomorrow together toward tomato tobacco
            inside outside enough until unless undone unknown unreal unlike upon uphold
            without within withdraw withhold instead include invite insane inspire intend intense inform indeed
            explain expect excite exact exist express expose explore
            complete compare control confess confused contain consume connect collide collapse command commit compete
            conceal concern pretend prepare prevent protect provide proclaim perhaps perform persuade permit
            surprise surrender survive surround disguise disgrace dismiss display disturb disease distract
            appear apply approach appeal admit adore advance adopt allow alright already although arrive
            accept account accuse assume assure assist attack attempt attend attract occur oppose offend announce
            mistake mislead obey observe obtain enjoy engage ensure embrace suppose support impress important
            imagine impossible whatever whenever wherever whoever however
            beyonce eleven hello goodbye okay police guitar balloon canoe career cigar machine
        """
        for (w in second.trim().split(Regex("\\s+"))) put(w, 1)
        val third = """
            understand overcome underneath afternoon introduce entertain recommend guarantee volunteer engineer
            disagree disappear disappoint cigarette
        """
        for (w in third.trim().split(Regex("\\s+"))) put(w, 2)
    }

    /** Finales que casi nunca llevan el acento en inglés (walk-ing, mo-ther, a-ny). */
    private val EN_WEAK_ENDINGS = setOf("ing", "in'", "er", "ers", "est", "ed", "es", "ly", "y", "le", "les", "en", "ness", "less", "ful", "ment", "s", "ny")

    /**
     * Posición (0, 1, ...) de la sílaba que más se sostiene al cantar. Español: la que lleva tilde; si no,
     * la penúltima en palabras que acaban en vocal, n o s, y la última en las demás. Inglés: estimación
     * (la primera, salvo a-, be-, de-, re- que pasan a la segunda; nunca una terminación débil).
     */
    private fun stressedSyllable(core: String, cuts: List<Int>, es: Boolean): Int {
        val cb = ArrayList<Int>()
        cb.add(0)
        cb.addAll(cuts)
        cb.add(core.length)
        val n = cb.size - 1
        if (n < 2) return 0
        val syl = List(n) { core.substring(cb[it], cb[it + 1]).lowercase().replace('’', '\'') }
        if (es) {
            val accented = syl.indexOfFirst { sy -> sy.any { it in "áéíóú" } }
            if (accented >= 0) return accented
            val last = core.lowercase().last { it.isLetter() }
            return if (last in "aeiouns") n - 2 else n - 1
        }
        // Tabla de palabras con el acento fuera de la primera sílaba (también su plural: forgets, hellos)
        val lw = core.lowercase().replace('’', '\'')
        val base = lw.removeSuffix("'s").let { if (it.length > 3 && it.endsWith("s")) it.dropLast(1) else it }
        EN_STRESS_AT[lw]?.let { if (it < n) return it }
        EN_STRESS_AT[base]?.let { if (it < n) return it }
        // -tion / -sion: el acento va en la sílaba de antes (ac-TION, de-ci-SION)
        if (base.endsWith("tion") || base.endsWith("sion")) return n - 2
        val candidate = if (syl[0] in EN_UNSTRESSED_FIRST) 1 else 0
        return if (syl[candidate] in EN_WEAK_ENDINGS) 0 else candidate
    }

    /**
     * Quita tildes, diéresis, rayas y ñ (é -> e, ü -> u, ā -> a, ñ -> n) sin cambiar la longitud,
     * así los cortes valen para el texto original (café, Beyoncé, Satānās, naïve).
     */
    private fun foldMacrons(s: String): String {
        if (s.all { it.code < 0xC0 || it.code > 0x17F }) return s
        return buildString(s.length) {
            for (c in s) {
                if (c.code < 0xC0 || c.code > 0x17F) {
                    append(c)
                } else {
                    val d = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0]
                    append(if (d.code < 0x80) d else c)
                }
            }
        }
    }

    private fun isAllowedChar(c: Char): Boolean =
        c in 'a'..'z' || c in 'A'..'Z' || c in "áéíóúüñÁÉÍÓÚÜÑ" || c == '\'' || c == '’'

    // ---------------------------------------------------------------------------------------
    // Reglas de corte
    // ---------------------------------------------------------------------------------------

    private const val EN_VOWELS = "aeiouy"
    private const val ES_STRONG = "aeoáéíóú"
    private const val ES_WEAK = "iuü"

    /** Vocalizaciones en español: una vocal repetida, con "h" opcional (ooh, aaah, eeh, uuuh). */
    private val ES_VOCALISE = Regex("^h?([aeiou])\\1*h*$")

    private val EN_DIGRAPHS = listOf("tch", "sh", "ch", "th", "ph", "wh", "ck", "ng", "gh", "qu")
    private val ES_DIGRAPHS = listOf("ch", "ll", "rr", "qu", "gu")
    private val CODA_UNITS = setOf("ck", "ng", "tch", "x")
    /** Palabras con "-nger" donde la "g" se queda con la sílaba de antes (long-er, sing-er). */
    private val KEEP_NG = setOf(
        "longest", "strongest", "youngest", "longer", "stronger", "younger", "singer", "singers", "ringer",
        "bringer", "hanger", "hangers", "banger", "slinger", "stinger", "swinger",
    )
    private val ONSET_PAIRS = setOf(
        "cl", "cr", "pl", "pr", "bl", "br", "tr", "dr", "gl", "gr", "fl", "fr", "kl", "kr", "tw", "sw",
        "thr", "shr",
    )

    /** Posiciones (dentro de la palabra) donde se corta. Vacío si es de una sola sílaba. */
    internal fun syllableCuts(core: String, es: Boolean): List<Int> {
        val base = baseCuts(core, es)
        val cuts = if (es) base else spokenEndings(core.lowercase().replace('’', '\''), base)
        return cuts.filterNot { isGlide(core, it - 1) }
    }

    /**
     * En inglés la consonante de antes de la terminación se canta con ella, no como en el diccionario:
     * tea-cher (no teach-er), wal-king, swee-test, po-cket. No se mueve en -ng (sing-er) ni tras w, y, x (show-ing).
     * [w] va en minúsculas y sin tildes.
     */
    private fun spokenEndings(w: String, cuts: List<Int>): List<Int> {
        val suffix = SPOKEN_SUFFIXES.firstOrNull { w.endsWith(it) } ?: return cuts
        if (suffix == "in" && w !in SLANG_IN) return cuts
        val p = w.length - suffix.length
        if (p < 2 || p !in cuts) return cuts
        val head = w.substring(0, p)
        val take = when {
            SPOKEN_PAIRS.any { head.endsWith(it) } -> 2
            suffix == "es" && !head.endsWith("ss") && !head.endsWith("zz") -> 0
            head.endsWith("ng") || head.endsWith("gh") -> 0
            head.last() in "aeiouywxh'" || !head.last().isLetter() -> 0
            else -> 1
        }
        val q = p - take
        val previous = cuts.filter { it < p }.maxOrNull() ?: 0
        // La sílaba que queda detrás tiene que conservar una vocal
        if (take == 0 || q <= previous || w.substring(previous, q).none { it in "aeiouy" }) return cuts
        return cuts.map { if (it == p) q else it }
    }

    private fun baseCuts(core: String, es: Boolean): List<Int> {
        val n = core.length
        val w = String(CharArray(n) { core[it].lowercaseChar() }).replace('’', '\'')

        // Excepciones escritas a mano (palabras compuestas y casos raros)
        EXCEPTIONS[w]?.let { spec ->
            val cutsEx = ArrayList<Int>()
            var pos = 0
            for (ch in spec) {
                if (ch == '-') cutsEx.add(pos) else pos++
            }
            if (pos == n) return cutsEx.filter { it in 1 until n }
        }

        // Diccionario de inglés (palabras ya partidas como se cantan)
        if (!es) LyricsEnglishDict.cuts(w)?.let { return it }

        // "'s" tras una palabra (life's, love's, there's, mother's): se corta como la palabra sola y
        // el "'s" se queda en su última sílaba. No si la palabra acaba en sibilante (church's, boss's).
        if (!es && n >= 5 && w.endsWith("'s")) {
            val base = w.substring(0, n - 2)
            if (base.length >= 3 && base.any { it in EN_VOWELS } && base.last() != '\'' &&
                SIBILANT_ENDINGS.none { base.endsWith(it) }
            ) {
                return syllableCuts(core.substring(0, n - 2), false)
            }
        }

        if (es) {
            // Vocalizaciones (ooh, aah, eeh): una sola sílaba larga, no se parten
            if (ES_VOCALISE.matches(w)) return emptyList()
            // sub + r (sub-ra-yar, sub-ru-ti-na): la "r" es fuerte y empieza sílaba, no forma "br"
            if (n > 4 && w.startsWith("subr")) {
                val rest = syllableCuts(core.substring(3), true).map { it + 3 }
                return (listOf(3) + rest).filter { it in 1 until n }.distinct().sorted()
            }
        }

        // Palabras compuestas: any-one, when-ev-er, fire-fly, some-what
        if (!es) {
            for (h in COMPOUND_HEADS) {
                if (w.startsWith(h) && w.substring(h.length) in COMPOUND_TAILS) {
                    // "any" va entera (any-one, any-thing, any-more): se ve como dos palabras, no tres sílabas
                    val head = if (h == "any") emptyList() else if (h.length >= 4) syllableCuts(core.substring(0, h.length), false) else emptyList()
                    val tail = syllableCuts(core.substring(h.length), false).map { it + h.length }
                    return (head + h.length + tail).filter { it in 1 until n }.distinct().sorted()
                }
            }
        }

        // "-ingly": ac-cord-ing-ly, a-maz-ing-ly, seem-ing-ly (la raíz + ing + ly)
        if (!es && n >= 8 && w.endsWith("ingly") && w.substring(0, n - 5).any { it in EN_VOWELS }) {
            val inner = syllableCuts(core.substring(0, n - 2), false)
            return (inner + (n - 2)).filter { it in 1 until n }.distinct().sorted()
        }

        // "-iest" tras consonante: hap-pi-est, ear-li-est, ti-ni-est (no priest)
        if (!es && n >= 7 && w.endsWith("iest") && w[n - 5] !in EN_VOWELS && !w.endsWith("priest")) {
            val inner = syllableCuts(core.substring(0, n - 3), false)
            return (inner + (n - 3)).filter { it in 1 until n }.distinct().sorted()
        }

        // Compuestas con "e" muda en medio: nine-ty, home-sick, note-book, there-fore, ware-house.
        // La "e" muda tiene que ir tras consonante y esta tras vocal (nine, safe, note; no velvet-y).
        if (!es) {
            for (tail in SILENT_E_TAILS) {
                val st = n - tail.length
                if (st >= 4 && w.endsWith(tail) && w[st - 1] == 'e' && w[st - 2] !in EN_VOWELS &&
                    w[st - 3] in EN_VOWELS && w.substring(0, st - 1).any { it in EN_VOWELS }
                ) {
                    val head = syllableCuts(core.substring(0, st), false)
                    val rest = syllableCuts(core.substring(st), false).map { it + st }
                    return (head + st + rest).filter { it in 1 until n }.distinct().sorted()
                }
            }
        }

        // "-ly" tras "e" muda: love-ly, lone-ly, like-ly, en-tire-ly
        if (!es && w.endsWith("ly") && n >= 6) {
            val st = n - 2
            if (w[st - 1] == 'e' && w[st - 2] !in EN_VOWELS && w.substring(0, st - 1).any { it in EN_VOWELS }) {
                val inner = syllableCuts(core.substring(0, st), false)
                return (inner + st).filter { it in 1 until n }.distinct().sorted()
            }
        }

        // "-yer" tras a/o/u: play-er, buy-er, lay-er (no pray-er: se canta de las dos formas)
        if (!es && n >= 5 && w.endsWith("yer") && w[n - 4] in "aou" && w != "prayer") {
            val inner = syllableCuts(core.substring(0, n - 2), false)
            return (inner + (n - 2)).filter { it in 1 until n }.distinct().sorted()
        }

        // "-away": get-a-way, hide-a-way, run-a-way, far-a-way (la "w" no forma vocal con la "a")
        if (!es && n >= 7 && w.endsWith("away")) {
            val inner = syllableCuts(core.substring(0, n - 4), false)
            return (inner + (n - 4) + (n - 3)).filter { it in 1 until n }.distinct().sorted()
        }

        // "-shes", "-ches", "-sher", "-cher": la sh/ch se queda con la sílaba de antes (wash-es, teach-er, push-er)
        if (!es && n >= 5 &&
            (w.endsWith("shes") || w.endsWith("ches") || w.endsWith("sher") || w.endsWith("cher")) &&
            w.substring(0, n - 2).any { it in EN_VOWELS }
        ) {
            val inner = syllableCuts(core.substring(0, n - 2), false)
            return (inner + (n - 2)).filter { it in 1 until n }.distinct().sorted()
        }

        // Jerga cantada sin apóstrofe (lovin, feelin, cryin): se corta como la forma con "g" (lov-in, feel-in, cry-in)
        if (!es && w in SLANG_IN) {
            return syllableCuts(core + "g", false).filter { it in 1 until n }
        }

        // Terminación "ing" / "in'" como sílaba aparte (walk-ing, run-ning, wish-ing, lov-ing, be-com-ing)
        if (!es) {
            val m = ING_REGEX.matchEntire(w)
            if (m != null) {
                val stem = m.groupValues[1]
                var cut = stem.length
                if (stem.length >= 3 && stem.endsWith("l") && stem[stem.length - 2] in "bcdfgkptz" &&
                    stem.substring(0, stem.length - 2).any { it in EN_VOWELS }
                ) {
                    // crum-bling, strug-gling, whis-tling, daz-zling: consonante + "l" se van con "ing"
                    cut = stem.length - 2
                } else if (stem.length >= 2 && stem[stem.length - 1] == stem[stem.length - 2] &&
                    stem[stem.length - 1].isLetter() && stem[stem.length - 1] !in "aeiouylsz"
                ) {
                    cut = stem.length - 1
                } else if (stem.length >= 2 && stem.endsWith("w") && stem[stem.length - 2] in "aeiou") {
                    // draw-ing, show-ing, know-ing: la "w" se queda con la sílaba de antes
                    cut = stem.length
                }
                // Lo demás (wish-ing, lov-ing, com-ing, walk-ing, dream-ing): el corte va justo antes de "ing"
                val inner = syllableCuts(core.substring(0, cut), false)
                return (inner + cut).filter { it in 1 until n }.distinct().sorted()
            }
        }

        // Terminaciones que se leen aparte (time-less, dark-ness, care-ful, heart-ache, pay-ment)
        if (!es) {
            for (suf in SUFFIXES) {
                if (w.length - suf.length >= 2 && w.endsWith(suf)) {
                    val stemLen = w.length - suf.length
                    if (w.substring(0, stemLen).any { it in EN_VOWELS }) {
                        val inner = syllableCuts(core.substring(0, stemLen), false)
                        return (inner + stemLen).filter { it in 1 until n }.distinct().sorted()
                    }
                }
            }
        }

        // Prefijos que se leen aparte: with-out, with-in, de-stroy, de-scribe
        if (!es) {
            val pre = when {
                WITH_PREFIX_REGEX.containsMatchIn(w) -> 4
                DE_PREFIX_REGEX.containsMatchIn(w) -> 2
                CRE_PREFIX_REGEX.containsMatchIn(w) -> 3
                REACT_REGEX.containsMatchIn(w) -> 2
                RE_A_PREFIX_REGEX.containsMatchIn(w) -> 2
                DIS_MIS_PREFIX_REGEX.containsMatchIn(w) -> 3
                UN_RE_PREFIX_REGEX.containsMatchIn(w) -> 2
                else -> 0
            }
            if (pre > 0 && n > pre + 1) {
                val rest = syllableCuts(core.substring(pre), false).map { it + pre }
                return (listOf(pre) + rest).filter { it in 1 until n }.distinct().sorted()
            }
        }

        // Qué letras son vocal
        val isVowel = BooleanArray(n)
        for (i in 0 until n) {
            val c = w[i]
            if (es) {
                isVowel[i] = c in ES_STRONG || c in ES_WEAK
                if (c == 'u' && i > 0 && w[i - 1] == 'q') isVowel[i] = false
                if (c == 'u' && i > 0 && w[i - 1] == 'g' && i + 1 < n && (w[i + 1] == 'e' || w[i + 1] == 'i')) {
                    isVowel[i] = false
                }
                if (c == 'y') {
                    isVowel[i] = i == n - 1 && i > 0 && w[i - 1] in "aeiouáéíóú"
                }
            } else {
                isVowel[i] = c in EN_VOWELS
                // "ow"/"aw"/"ew" tras consonante suena como una sola vocal: pow-er, flow-er
                if (c == 'w' && i >= 2 && w[i - 1] in "aeo" && w[i - 2] !in EN_VOWELS) isVowel[i] = true
                if (c == 'y' && i == 0 && n > 1 && (w[1] in "aeiou" || w[1] == '\'')) isVowel[i] = false
                if (c == 'u' && i > 0 && w[i - 1] == 'q') isVowel[i] = false
            }
        }

        // Grupos de vocales (uno por sílaba): [inicio, fin)
        val groups = ArrayList<IntArray>()
        var i = 0
        while (i < n) {
            if (isVowel[i]) {
                var j = i + 1
                while (j < n && isVowel[j]) {
                    // Vocal alargada al cantar (amooor, holaaa, siiii): tres o más iguales seguidas son
                    // una sola vocal, no se parten (dos iguales sí: le-er, chi-i-ta)
                    val stretched = es && w[j - 1] == w[j] &&
                        ((j >= 2 && w[j - 2] == w[j]) || (j + 1 < n && w[j + 1] == w[j]))
                    if (!stretched) {
                        // En español, dos vocales fuertes seguidas van en sílabas distintas
                        // (salvo el "-ao" cantado de cansao, pasao: una sola sílaba)
                        if (es && w[j - 1] in ES_STRONG && w[j] in ES_STRONG && !isSungAo(w, j, n)) break
                        // Dos "i" o dos "u" seguidas también son sílabas distintas: chi-i-ta, du-un-vi-ro
                        if (es && w[j - 1] == w[j] && w[j] in "iu") break
                    }
                    // Tras esa "w" empieza otra sílaba: pow-er
                    if (!es && w[j - 1] == 'w' && w[j] != 'w') break
                    j++
                }
                if (es || j - i < 2) {
                    groups.add(intArrayOf(i, j))
                } else {
                    // Vocales juntas que suenan separadas: cre-ate, i-de-a, po-et, cru-el, ra-di-o
                    var st = i
                    for (k in i until j - 1) {
                        if (isHiatus(w, k, n)) {
                            groups.add(intArrayOf(st, k + 1))
                            st = k + 1
                        }
                    }
                    groups.add(intArrayOf(st, j))
                }
                i = j
            } else {
                i++
            }
        }

        // Palabras prestadas donde la "e" final sí suena: na-mas-te, re-ci-pe, ka-ra-te (y su plural)
        val soundedE = !es && (w in SOUNDED_FINAL_E || (w.endsWith("s") && w.dropLast(1) in SOUNDED_FINAL_E))
        if (!es && !soundedE && groups.size > 1) {
            val last = groups[groups.size - 1]
            // "e" muda al final: love, make, alone (pero no "-le": table, little)
            if (last[1] == n && last[1] - last[0] == 1 && w[n - 1] == 'e') {
                val prevIsL = last[0] >= 2 && w[last[0] - 1] == 'l' && !isVowel[last[0] - 2]
                if (!prevIsL) groups.removeAt(groups.size - 1)
            }
        }
        if (!es && !soundedE && groups.size > 1 && w.endsWith("es")) {
            // "-es" mudo: makes, loves, clothes, breathes (pero kis-ses, wan-ces, wish-es, watch-es)
            val last = groups[groups.size - 1]
            if (last[1] == n - 1 && last[0] == n - 2 && n >= 3 && !isVowel[n - 3] &&
                w[n - 3] !in "sxzcg" && (!w.endsWith("hes") || w.endsWith("thes")) &&
                !(w[n - 3] == 'l' && n >= 4 && w[n - 4] !in EN_VOWELS && w[n - 4] != 'l')
            ) {
                groups.removeAt(groups.size - 1)
            }
        }
        if (!es && groups.size > 1 && w.endsWith("ed") && w !in ED_SOUNDED) {
            // "-ed" mudo: walked, fol-lowed, bor-rowed (pero wan-ted)
            val last = groups[groups.size - 1]
            // La "w" de -owed/-awed/-ewed cuenta como vocal, pero la "e" también es muda
            val wTail = n >= 4 && w[n - 3] == 'w' && w[n - 4] in "aeo"
            if (last[1] == n - 1 && last[0] == n - 2 && n >= 3 && (!isVowel[n - 3] || wTail) && w[n - 3] !in "td" &&
                !(w[n - 3] == 'l' && n >= 4 && w[n - 4] !in EN_VOWELS && w[n - 4] != 'l')
            ) {
                groups.removeAt(groups.size - 1)
            }
        }
        // "-gue" / "-gues" con "ue" muda: tongue, league, plague, vogue, fatigue, tongues
        if (!es && groups.size > 1 && isSilentGue(w)) {
            val last = groups[groups.size - 1]
            if (last[0] >= 1 && w[last[0] - 1] == 'g' && last[1] - last[0] == 2 &&
                (last[1] == n || (last[1] == n - 1 && w[n - 1] == 's'))
            ) {
                groups.removeAt(groups.size - 1)
            }
        }
        if (groups.size < 2) return emptyList()

        val digraphs = (if (es) ES_DIGRAPHS else EN_DIGRAPHS).sortedByDescending { it.length }
        val cuts = ArrayList<Int>()
        for (gi in 0 until groups.size - 1) {
            val a = groups[gi][1]
            val b = groups[gi + 1][0]
            val cluster = w.substring(a, b)
            // Letra comida con apóstrofe (to'a, pa'lante, p'allá, pa'trás): en español el apóstrofe se
            // queda con la sílaba de antes y solo lo que va detrás reparte consonantes (to'-a, pa'-lan-te)
            val body = if (es) cluster.substring(cluster.lastIndexOf('\'') + 1) else cluster

            // Consonantes del medio, juntando las que suenan como una sola (sh, ch, th...)
            val units = ArrayList<String>()
            var k = 0
            while (k < body.length) {
                var took = false
                for (d in digraphs) {
                    if (body.startsWith(d, k)) {
                        units.add(d)
                        k += d.length
                        took = true
                        break
                    }
                }
                if (!took) {
                    units.add(body.substring(k, k + 1))
                    k++
                }
            }

            if (units.isEmpty()) {
                cuts.add(b)
                continue
            }
            // "pock-et", "sing-er": ck / ng pegadas a la sílaba de antes
            // "an-gry", "fin-ger", "dan-ger", "lan-guage": la "g" va con la sílaba que sigue
            if (!es && units.size == 1 && units[0] == "ng" && w !in KEEP_NG) {
                cuts.add(b - 1)
                continue
            }
            if (!es && units.size == 1 && units[0] in CODA_UNITS) {
                cuts.add(b)
                continue
            }
            // "sin-gle", "an-gry", "con-gre-ga-tion"
            if (!es && units.size == 2 && units[0] == "ng" && (units[1] == "l" || units[1] == "r")) {
                cuts.add(b - 2)
                continue
            }
            val isLastGroup = gi + 1 == groups.size - 1
            val lastG = groups[groups.size - 1]
            val finalLe = !es && isLastGroup &&
                ((w.endsWith("le") && lastG[0] == n - 1) || (w.endsWith("les") && lastG[0] == n - 2 && lastG[1] == n - 1))
            if (finalLe) {
                // "ta-ble", "lit-tle", "sim-ple": la consonante de antes de "le" va con "le"
                val beforeL = if (units.size >= 2) units[units.size - 2] else ""
                cuts.add(
                    when {
                        units.size == 1 -> b - units[0].length
                        beforeL in CODA_UNITS -> b - 1
                        else -> b - 1 - beforeL.length
                    },
                )
                continue
            }
            // "high-er", "bright-er": tras "igh" (y "ight") se corta
            if (!es && cluster.startsWith("gh") && w[a - 1] == 'i') {
                cuts.add(if (cluster.startsWith("ght")) a + 3 else a + 2)
                continue
            }
            // "con-struct", "in-spire", "ab-stract", "air-strip": str/spr/spl/scr empiezan sílaba juntas
            // (con otra consonante delante; sin ella el corte de siempre: mis-tress)
            if (!es && units.size >= 4 && units[units.size - 4] != "s" &&
                (units[units.size - 3] + units[units.size - 2] + units[units.size - 1]) in S_ONSETS
            ) {
                cuts.add(b - 3)
                continue
            }
            if (units.size >= 2 && isOnset(units[units.size - 2], units[units.size - 1])) {
                cuts.add(b - units[units.size - 1].length - units[units.size - 2].length)
            } else {
                cuts.add(b - units[units.size - 1].length)
            }
        }
        return cuts.filter { it in 1 until n }.distinct().sorted()
    }

    /**
     * "-ao" / "-aos" al final de palabra, donde "a" y "o" (posiciones j-1 y j) se cantan juntas en una
     * sola sílaba: cansao, pasao, enamorao, bacalao, chao. En "-aos" hace falta una sílaba antes
     * (cansaos sí; caos y chaos no: ca-os). Solo español.
     */
    private fun isSungAo(w: String, j: Int, n: Int): Boolean {
        if (w[j - 1] != 'a' || w[j] != 'o') return false
        if (j + 1 == n) return true
        return j + 2 == n && w[j + 1] == 's' && w.substring(0, j - 1).any { it in ES_STRONG || it in ES_WEAK }
    }

    /** ¿Las dos vocales de la posición k suenan en sílabas distintas? (solo inglés) */
    private fun isHiatus(w: String, k: Int, n: Int): Boolean {
        val pair = w.substring(k, k + 2)
        val prev = if (k > 0) w[k - 1] else ' '
        val next = if (k + 2 < n) w[k + 2] else ' '
        return when (pair) {
            // gi-ant (no brilliant: bril-liant)
            "ia" -> (prev == 'g' && w.startsWith("giant")) || (k > 0 && prev !in "ctgsxh" && !w.startsWith("brillian"))
            // ra-di-us, me-di-um, he-li-um (no genius, radius escritos como ciu/tiu/giu)
            "iu" -> k > 0 && prev !in "ctsxgqh" && (next == 'm' || next == 's') &&
                w.substring(0, k).any { it in EN_VOWELS }
            "io" -> k > 0 && prev !in "ctsxghn" && !(prev == 'l' && k >= 3)
            "eo" -> k > 0 && prev !in "gc" && !(k == 1 && w[0] in "pj")
            "ao" -> true
            // i-de-al, re-a-lize, the-a-ter, nu-cle-ar; y "-ea" al final (id-e-a)
            "ea" -> w.startsWith("ideal") || w.startsWith("reali") || w.startsWith("theat") || w == "nuclear" ||
                (k + 2 == n && w.substring(0, k).any { it in EN_VOWELS })
            "oe" -> next == 't' || next == 'm'
            // cru-el, du-et, flu-ent, in-flu-ence, tru-er (no gue-: guerrilla)
            "ue" -> next == 'l' || next == 't' || next == 'n' || (next == 'r' && prev != 'g')
            // ac-tu-al, vis-u-al, sit-u-a-tion
            "ua" -> next == 'l' || w.startsWith("uation", k)
            "ie" -> (next == 't' && k > 0) || isIerEnding(w, k, n) || isIenEnding(w, k)
            // ru-in, flu-id, gen-u-ine, tu-i-tion (no fruit, juice, build, guilt)
            "ui" -> (prev == 'r' && (next == 'n' || next == 'd')) || (prev == 'l' && next == 'd') ||
                (prev == 'n' && next == 'n') || (prev == 't' && next == 't')
            // roy-al, loy-al, voy-age (la "y" cierra la sílaba de antes)
            "ya" -> prev == 'o'
            // cray-on, may-or, be-yond
            "yo" -> prev == 'a' || prev == 'e'
            else -> false
        }
    }

    /** "-ient", "-ience", "-ien" tras consonante en palabra con vocal antes: a-li-en, au-di-ence, in-gre-di-ent (no friend, science). */
    private fun isIenEnding(w: String, k: Int): Boolean {
        if (k < 1 || w[k - 1] in "cstxgh" || w[k - 1] in EN_VOWELS) return false
        if (!IEN_END_REGEX.matches(w.substring(k))) return false
        return w.substring(0, k).any { it in EN_VOWELS }
    }

    private val IEN_END_REGEX = Regex("ien(t|ts|ce|ces)?")

    /** "-ier" / "-iers" tras consonante en palabras largas: hap-pi-er, eas-i-er, car-ri-er (no sol-dier). */
    private fun isIerEnding(w: String, k: Int, n: Int): Boolean {
        if (n < 6 || k < 2 || k + 2 >= n || w[k + 2] != 'r') return false
        if (!(k + 3 == n || (k + 4 == n && w[n - 1] == 's'))) return false
        if (w[k - 1] in EN_VOWELS || w in NOT_IER) return false
        return true
    }

    /** Palabras en "-ier" donde "ie" suena como una sola vocal o "ier" como "yer". */
    private val NOT_IER = setOf(
        "soldier", "soldiers", "glacier", "glaciers", "frontier", "frontiers", "premier", "premiers",
        "cashier", "cashiers", "courtier", "courtiers", "brigadier", "cavalier", "financier", "gondolier",
        "bombardier", "collier", "pierrot",
    )

    /** Palabra que acaba en "-gue(s)" con "ue" muda (no argue, segue). */
    private fun isSilentGue(w: String): Boolean =
        (w.endsWith("gue") || w.endsWith("gues")) && w !in NOISY_GUE && !w.endsWith("argue") && !w.endsWith("argues")

    /** Palabras donde el "-ed" final sí suena como sílaba (croo-ked, sa-cred): no tienen regla. */
    private val ED_SOUNDED = setOf(
        "crooked", "naked", "wicked", "rugged", "ragged", "jagged", "wretched", "beloved",
        "sacred", "hundred", "kindred", "hatred",
    )

    private val NOISY_GUE = setOf("ague", "segue", "segues")

    /** Palabras (casi todas prestadas) donde la "e" final sí se canta: no se aplica la regla de la "e" muda. */
    private val SOUNDED_FINAL_E = setOf(
        "namaste", "recipe", "karate", "karaoke", "sesame", "simile", "forte", "finale", "adobe", "guacamole",
        "anemone", "epitome", "hyperbole", "ukulele", "apostrophe", "catastrophe", "acne", "cafe", "nike",
    )

    private fun isOnset(first: String, second: String): Boolean = (first + second) in ONSET_PAIRS

    /** Cortes a mano: solo lo que no tiene regla. Palabra en minúscula -> sílabas separadas por guiones. */
    private val EXCEPTIONS = mapOf(
        "ever" to "e-ver", "every" to "e-very", "crooked" to "croo-ked", "beware" to "be-ware",
        "lightning" to "light-ning", "body" to "bo-dy", "body's" to "bo-dy's", "coyote" to "coy-o-te",
        // n't que se canta aparte (did-n't) y los que se cantan en una sola sílaba
        "isn't" to "is-n't", "wasn't" to "was-n't", "didn't" to "did-n't", "doesn't" to "does-n't",
        "hasn't" to "has-n't", "hadn't" to "had-n't", "couldn't" to "could-n't", "wouldn't" to "would-n't",
        "shouldn't" to "should-n't", "mustn't" to "must-n't", "needn't" to "need-n't", "mightn't" to "might-n't",
        "aren't" to "aren't", "weren't" to "weren't", "y'all" to "y'all",
        // 've y 'll que se cantan aparte
        "would've" to "would-'ve", "could've" to "could-'ve", "should've" to "should-'ve",
        "must've" to "must-'ve", "might've" to "might-'ve",
        "it'll" to "it-'ll", "that'll" to "that-'ll", "this'll" to "this-'ll", "what'll" to "what-'ll",
        "there'll" to "there-'ll",
        // Jerga cantada
        "c'mon" to "c'-mon", "y'know" to "y'-know", "rock'n'roll" to "rock-'n'-roll",
        "yea" to "yea", "rhythm" to "rhy-thm", "rhythms" to "rhy-thms", "beyonce" to "be-yon-ce",
        "lemme" to "lem-me", "gimme" to "gim-me", "gotcha" to "got-cha", "whatcha" to "what-cha",
        "betcha" to "bet-cha", "getcha" to "get-cha", "watcha" to "wat-cha",
        "coulda" to "coul-da", "woulda" to "woul-da", "shoulda" to "shoul-da",
    )

    private val COMPOUND_HEADS = listOf(
        "week", "life", "no", "wher", "any", "every", "some", "when", "where", "what", "who", "how", "fire", "drive",
    )
    private val COMPOUND_TAILS = setOf(
        "one", "body", "body's", "thing", "where", "more", "time", "times", "day", "ever", "how", "way",
        "fly", "what", "work", "works", "long", "line", "lines", "end", "ends", "days", "night", "nights", "ly",
    )

    private val SIBILANT_ENDINGS = listOf("s", "x", "z", "ch", "sh", "ce", "ge", "se", "ze")

    /** Jerga cantada que acaba en "-in" sin apóstrofe: se corta como la palabra con "-ing" (lov-in, run-nin). Lista cerrada: begin, robin, cabin no entran. */
    /** Terminaciones que se llevan la consonante de antes (las largas primero). */
    private val SPOKEN_SUFFIXES = listOf("ings", "ing", "in'", "in", "ers", "er", "est", "ets", "et", "en", "es")
    private val SPOKEN_PAIRS = listOf("ch", "sh", "th", "ph", "ck")

    private val SLANG_IN = setOf(
        "lovin", "livin", "cryin", "dyin", "tryin", "lyin", "flyin", "playin", "sayin", "prayin", "stayin",
        "feelin", "dreamin", "runnin", "burnin", "fallin", "callin", "talkin", "walkin", "shinin", "thinkin",
        "somethin", "nothin", "everythin", "anythin", "mornin", "evenin", "darlin", "wishin", "waitin",
        "holdin", "keepin", "movin", "makin", "takin", "givin", "comin", "goin", "doin", "gettin", "sittin",
        "hittin", "kissin", "missin", "touchin", "breathin", "bleedin", "fightin", "singin", "dancin",
        "turnin", "learnin", "hopin", "hurtin", "searchin", "lookin", "rockin", "rollin", "ridin", "drivin",
        "leavin", "hidin", "smilin", "laughin", "cheatin",
    )

    private val SUFFIXES = listOf("less", "ness", "ment", "ful", "ache", "some", "room")

    /** Cola de palabra compuesta que va detrás de una "e" muda (nine-ty, note-book, home-sick). */
    private val SILENT_E_TAILS = listOf(
        "ty", "book", "walk", "place", "head", "town", "sick", "berg", "box", "house", "hold", "length", "fore",
        "kick", "land", "coach", "teen", "work", "time",
        // fore-ground, shore-line, mile-stone: la "e" de antes es muda, no una sílaba aparte
        "ground", "line", "lines", "side", "light", "lights", "stone", "wall", "fall", "fire", "shine", "star",
        "wood", "field", "front", "bound", "ship", "play", "word", "words", "way",
    )

    /** Grupos de tres consonantes que empiezan sílaba juntos (con-struct, in-spire, trans-plant, in-scribe). */
    private val S_ONSETS = setOf("str", "spr", "spl", "scr")

    private val ING_REGEX = Regex("^(.*[aeiouy].*?)(ings?|in')$")
    private val WITH_PREFIX_REGEX = Regex("^with(out|in|draw|hold|stand)")
    private val DE_PREFIX_REGEX = Regex("^de(str|scr|spr)")
    private val CRE_PREFIX_REGEX = Regex("^(cre(ate|ation|ative|ating|ated|ator)|scien)")
    private val REACT_REGEX = Regex("^reac(t|tion|tions|ted)$")

    /** dis-ap-point, dis-o-bey (menos disaster, disastrous) y mis-un-der-stand, mis-use: el prefijo se lee aparte. */
    private val DIS_MIS_PREFIX_REGEX = Regex("^(dis(?!ast)[aeiou]|mis(un|us|in|ad|ap|ab|al|an|ar))")

    /** un-a-ble, un-u-su-al, re-o-pen, re-u-nite (no unique, unit, union, universe, uniform, unicorn, unanimous). */
    private val UN_RE_PREFIX_REGEX = Regex("^(un(?!anim|idir)(a|e|o|us|im|in|id|ig|ir)|re[ou])")

    /** "re-" + palabra que empieza por "a" (re-ap-ply, re-as-sure): "ea" aquí NO es una sola vocal. */
    private val RE_A_PREFIX_REGEX = Regex(
        "^rea(ppl(y|ies|ied|ying)|ppear(s|ed|ing)?|ppraise(s|d)?|ssur(e|es|ed|ing)|ssess(es|ed|ing|ment)?|" +
            "ssign(s|ed|ing|ment)?|ssembl(e|es|ed|ing)|ffirm(s|ed|ing)?|waken(s|ed|ing)?|nimat(e|es|ed|ing)|" +
            "bsorb(s|ed|ing)?|cquir(e|es|ed|ing)|ctivat(e|es|ed|ing)|rrang(e|es|ed|ing)|lign(s|ed|ing|ment)?)$",
    )
}
