/**
 * vivimusic Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.music.vivi.lyrics

import com.music.vivi.lyrics.voice.TimedWord
import com.music.vivi.lyrics.voice.VoiceProbe
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * v11: corrige el tiempo de las palabras de la letra con lo que oyó el modelo de voz (v10).
 *
 * 1) Casa en orden las palabras oidas con las de la letra (solo palabras iguales).
 * 2) Para cada pareja mide cuanto se aleja lo oido del tiempo de la letra y lo compara con el desfase
 *    TIPICO de esa zona (mediana de las parejas vecinas). Asi se cancela el desfase fijo (el de la letra
 *    del usuario y el sesgo propio del reconocedor) y solo queda el error de esa palabra.
 * 3) Descarta las parejas falsas: sin vecinas que coincidan con el desfase local, o a mas de 1 s de el.
 * 4) Mueve solo las palabras cuyo error pasa de 0,12 s (menos es ruido del reconocedor). Mueve inicio y
 *    fin juntos, sin pisar a la palabra anterior ni a la siguiente, y nunca antes del inicio de su linea.
 *
 * Los tiempos oidos deben llegar ya en tiempo de LETRA (tiempo de audio + desfase de letra del usuario).
 * Sin datos o sin confianza suficiente no toca nada. Quien pone [heard] debe quitarlo (null) al terminar.
 */
object VoiceAnchors {
    /** Palabras oidas en tiempo de letra. Null = no se usa. */
    @Volatile
    var heard: List<TimedWord>? = null

    private const val WINDOW = 8 // parejas vecinas a cada lado para el desfase local
    private const val NEAR = 1.0 // cuanto puede alejarse una pareja del desfase local (s)
    private const val MIN_NEAR = 5 // parejas del entorno que deben coincidir con el desfase local
    private const val DEAD_ZONE = 0.12 // errores menores no se tocan (s)
    private const val MIN_GAP = 0.05 // duracion minima de una palabra tras mover (s)
    private const val TOUCH = 0.05 // el fin "toca" al inicio de la siguiente si difieren menos que esto (s)
    private const val MIN_PAIRS = 8 // con menos parejas no hay confianza para tocar nada

    /** Una palabra de la letra: sus partes (sílabas del proveedor) en la misma línea. */
    private class Group(val entryIndex: Int, val from: Int, val to: Int, val norm: String)

    fun apply(entries: List<LyricsEntry>): List<LyricsEntry> {
        val h = heard
        return if (h.isNullOrEmpty()) entries else align(entries, h)
    }

    internal fun align(entries: List<LyricsEntry>, heard: List<TimedWord>): List<LyricsEntry> {
        return try {
            doAlign(entries, heard)
        } catch (e: Exception) {
            entries
        }
    }

    private fun doAlign(entries: List<LyricsEntry>, heard: List<TimedWord>): List<LyricsEntry> {
        // 1) Palabras de la letra (partes unidas por hasTrailingSpace, como VoiceProbe.providerWords)
        val groups = ArrayList<Group>()
        for ((ei, entry) in entries.withIndex()) {
            val words = entry.words ?: continue
            var from = -1
            var skip = false
            val text = StringBuilder()
            for ((wi, w) in words.withIndex()) {
                if (from < 0) from = wi
                text.append(w.text)
                if (w.isBackground || w.isLineTimed) skip = true
                if (w.hasTrailingSpace || wi == words.lastIndex) {
                    groups += Group(ei, from, wi, if (skip) "" else VoiceProbe.norm(text.toString()))
                    from = -1
                    skip = false
                    text.setLength(0)
                }
            }
        }
        // Las palabras de 1 letra se oyen mal y se confunden: no cuentan
        val lyricIdx = groups.indices.filter { groups[it].norm.length >= 2 }
        val heardNorm = heard.map { VoiceProbe.norm(it.text) }
        val heardIdx = heard.indices.filter { heardNorm[it].length >= 2 }
        if (lyricIdx.isEmpty() || heardIdx.isEmpty()) return entries

        // 2) Emparejar en orden
        val pairs = VoiceProbe.match(heardIdx.map { heardNorm[it] }, lyricIdx.map { groups[it].norm })
        if (pairs.size < MIN_PAIRS) return entries
        val groupOfPair = IntArray(pairs.size) { lyricIdx[pairs[it].second] }
        val d = DoubleArray(pairs.size) { k ->
            val g = groups[groupOfPair[k]]
            heard[heardIdx[pairs[k].first]].start - entries[g.entryIndex].words!![g.from].startTime
        }

        // 3) Error de cada pareja frente al desfase local; fuera las falsas y las que no pasan de ruido
        val work = HashMap<Int, MutableList<WordTimestamp>>()
        for (k in pairs.indices) {
            val lo = max(0, k - WINDOW)
            val hi = min(pairs.size - 1, k + WINDOW)
            val local = median(d, lo, hi)
            var near = 0
            for (j in lo..hi) if (abs(d[j] - local) <= NEAR) near++
            val corr = d[k] - local
            if (near < MIN_NEAR || abs(corr) > NEAR || abs(corr) < DEAD_ZONE) continue
            moveGroup(entries, groups[groupOfPair[k]], corr, work)
        }
        if (work.isEmpty()) return entries
        return entries.mapIndexed { i, e -> work[i]?.let { e.copy(words = it) } ?: e }
    }

    /** Mueve una palabra [corr] segundos (inicio y fin juntos) sin pisar a sus vecinas ni salir de su línea. */
    private fun moveGroup(
        entries: List<LyricsEntry>,
        g: Group,
        corr: Double,
        work: HashMap<Int, MutableList<WordTimestamp>>,
    ) {
        val words = work[g.entryIndex] ?: entries[g.entryIndex].words!!
        val oldStart = words[g.from].startTime
        // Nunca antes del inicio de su línea
        val c = max(corr, entries[g.entryIndex].time / 1000.0 - oldStart)
        if (abs(c) < DEAD_ZONE) return
        val newStart = oldStart + c
        val prev = if (g.from > 0) words[g.from - 1] else null
        val next = if (g.to + 1 < words.size) words[g.to + 1] else null
        if (prev != null && newStart < prev.startTime + MIN_GAP) return
        if (next != null && next.startTime < newStart + MIN_GAP) return

        val out = words.toMutableList()
        if (prev != null && (prev.endTime > newStart || abs(prev.endTime - oldStart) < TOUCH)) {
            out[g.from - 1] = prev.copy(endTime = newStart)
        }
        for (i in g.from..g.to) {
            val w = words[i]
            var end = w.endTime + c
            if (i == g.to && next != null) end = min(end, next.startTime)
            out[i] = w.copy(startTime = w.startTime + c, endTime = max(end, w.startTime + c + MIN_GAP))
        }
        work[g.entryIndex] = out
    }

    private fun median(values: DoubleArray, lo: Int, hi: Int): Double {
        val sorted = values.copyOfRange(lo, hi + 1).also { it.sort() }
        val n = sorted.size
        return if (n % 2 == 1) sorted[n / 2] else (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0
    }
}
