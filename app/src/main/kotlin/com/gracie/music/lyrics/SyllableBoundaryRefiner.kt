/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.lyrics

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Afina con el audio los cortes de sílaba que `LyricsSyllables` calculó por reglas.
 *
 * Entre una sílaba y la siguiente la voz suele bajar un poco de volumen. Cerca de cada corte
 * calculado se busca la bajada más clara dentro de la misma palabra y el corte se mueve ahí.
 * Si no hay una bajada clara (música fuerte, nota sostenida, silencio), el corte NO se mueve.
 * Solo se mueven los cortes de dentro de la palabra: su inicio y su fin se quedan como estaban.
 */
object SyllableBoundaryRefiner {
    private const val MIN_SYLLABLE_SECONDS = 0.06

    /** Cuánto se mira a cada lado de un corte: la mitad de la sílaba más corta que lo rodea, con tope. */
    private const val MIN_HALF_WINDOW = 0.04
    private const val MAX_HALF_WINDOW = 0.25

    /** Cuadros a cada lado para medir lo profunda que es una bajada (unos 60 ms). */
    private const val PROMINENCE_RADIUS = 6

    /** La bajada debe ser de al menos esto (dB) respecto al lado más bajo de los dos. */
    private const val MIN_PROMINENCE_DB = 2.5f

    /** Y los lados de la bajada deben estar por encima del silencio de la canción en al menos esto (dB). */
    private const val MIN_ABOVE_FLOOR_DB = 12f

    /** Entre dos bajadas parecidas gana la más cercana al corte original. */
    private const val DISTANCE_PENALTY_DB = 3f

    /**
     * [bounds] son los n+1 límites de una palabra de n sílabas (inicio, cortes..., fin), en segundos.
     * Devuelve los límites afinados; si no cambia nada devuelve el mismo arreglo recibido.
     */
    fun refine(env: AudioEnvelope, bounds: DoubleArray): DoubleArray {
        val n = bounds.size - 1
        if (n < 2 || env.size < 8) return bounds
        // Se trabaja en tiempo de audio (tiempo de la letra + desfase)
        val off = env.offsetSeconds
        val a = if (off == 0.0) bounds else DoubleArray(bounds.size) { bounds[it] + off }
        val out = a.copyOf()
        var moved = false
        for (k in 1 until n) {
            val t = refineOne(env, a, k)
            if (t != null) {
                out[k] = t
                moved = true
            }
        }
        if (!moved) return bounds
        // Orden y duración mínima: primero hacia delante, luego hacia atrás (los extremos no se mueven)
        for (j in 1 until n) out[j] = maxOf(out[j], out[j - 1] + MIN_SYLLABLE_SECONDS)
        for (j in n - 1 downTo 1) out[j] = minOf(out[j], out[j + 1] - MIN_SYLLABLE_SECONDS)
        // De vuelta al tiempo de la letra; el inicio y el fin de la palabra quedan exactamente como estaban
        for (j in 1 until n) out[j] -= off
        out[0] = bounds[0]
        out[n] = bounds[n]
        return out
    }

    private fun refineOne(env: AudioEnvelope, b: DoubleArray, k: Int): Double? {
        val leftLen = b[k] - b[k - 1]
        val rightLen = b[k + 1] - b[k]
        val half = (0.5 * minOf(leftLen, rightLen)).coerceIn(MIN_HALF_WINDOW, MAX_HALF_WINDOW)
        val lo = maxOf(b[k] - half, b[k - 1] + MIN_SYLLABLE_SECONDS)
        val hi = minOf(b[k] + half, b[k + 1] - MIN_SYLLABLE_SECONDS)
        if (hi <= lo) return null

        val s = env.smooth
        val fs = env.frameSeconds
        val i0 = ceil(lo / fs - 0.5).toInt().coerceAtLeast(1)
        val i1 = floor(hi / fs - 0.5).toInt().coerceAtMost(s.size - 2)
        if (i1 < i0) return null

        var bestIdx = -1
        var bestScore = -Float.MAX_VALUE
        for (i in i0..i1) {
            // Mínimo local: no más alto que sus vecinos
            if (s[i] > s[i - 1] || s[i] > s[i + 1]) continue
            val a = maxOf(0, i - PROMINENCE_RADIUS)
            val c = minOf(s.size - 1, i + PROMINENCE_RADIUS)
            var peakL = s[i]
            for (j in a until i) if (s[j] > peakL) peakL = s[j]
            var peakR = s[i]
            for (j in i + 1..c) if (s[j] > peakR) peakR = s[j]
            val shoulder = minOf(peakL, peakR)
            val prominence = shoulder - s[i]
            if (prominence < MIN_PROMINENCE_DB) continue
            if (shoulder < env.floorDb + MIN_ABOVE_FLOOR_DB) continue
            val dist = abs((i + 0.5) * fs - b[k]) / half
            val score = prominence - DISTANCE_PENALTY_DB * dist.toFloat()
            if (score > bestScore) {
                bestScore = score
                bestIdx = i
            }
        }
        if (bestIdx < 0) return null
        return (bestIdx + 0.5) * fs
    }
}
