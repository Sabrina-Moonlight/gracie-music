/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.lyrics

import kotlin.math.ceil
import kotlin.math.floor

/**
 * Recorta con el audio el final de una palabra cuyo fin "se estiró" hasta la palabra siguiente.
 *
 * En varios formatos de letra el fin de una palabra es el inicio de la siguiente, así que una pausa
 * corta entre dos palabras queda dentro de la primera y se ve como si siguiera cantándose.
 * Aquí se mira el volumen de la voz al final de la palabra: si al terminar la voz hay un tramo
 * claramente más bajo que el resto de la palabra, el fin se mueve al último punto con voz.
 * Si no hay una caída clara (música fuerte, nota sostenida, ruido), el fin NO se mueve.
 * Solo acorta: nunca alarga una palabra ni mueve su inicio.
 */
object WordEndTrimmer {
    /** Una palabra más corta que esto no tiene un final que valga la pena recortar. */
    private const val MIN_WORD_SECONDS = 0.35

    /** El tramo sin voz al final debe durar al menos esto para recortarlo. */
    private const val MIN_TAIL_SECONDS = 0.18

    /** Lo mínimo que se conserva de la palabra. */
    private const val MIN_KEEP_SECONDS = 0.20

    /** Se deja un poco después del último punto con voz (la voz se apaga poco a poco). */
    private const val HOLD_SECONDS = 0.10

    /** "Sin voz" = más de esto (dB) por debajo del punto más fuerte de la palabra. */
    private const val DROP_DB = 14f

    /** Y además cerca del silencio de la canción: a lo sumo esto por encima de él. */
    private const val MIN_ABOVE_FLOOR_DB = 6f

    /** La palabra debe tener voz real: su punto más fuerte, al menos esto por encima del silencio. */
    private const val MIN_PEAK_ABOVE_FLOOR_DB = 12f

    /** Devuelve el nuevo fin (en tiempo de letra). Si no hay que recortar, devuelve [end] tal cual. */
    fun trimEnd(env: AudioEnvelope, start: Double, end: Double): Double {
        if (end - start < MIN_WORD_SECONDS || env.size < 8) return end
        val off = env.offsetSeconds
        val a = start + off
        val b = end + off
        val s = env.smooth
        val fs = env.frameSeconds
        val i0 = ceil(a / fs - 0.5).toInt().coerceAtLeast(0)
        val i1 = floor(b / fs - 0.5).toInt().coerceAtMost(s.size - 1)
        if (i1 - i0 < 10) return end

        var peak = -Float.MAX_VALUE
        for (i in i0..i1) if (s[i] > peak) peak = s[i]
        if (peak < env.floorDb + MIN_PEAK_ABOVE_FLOOR_DB) return end
        val threshold = maxOf(peak - DROP_DB, env.floorDb + MIN_ABOVE_FLOOR_DB)

        // Desde el final hacia atrás, mientras no haya voz
        var j = i1
        while (j >= i0 && s[j] < threshold) j--
        if (j < i0) return end // toda la palabra suena bajo: no se toca
        val newEndAudio = maxOf((j + 0.5) * fs + HOLD_SECONDS, a + MIN_KEEP_SECONDS)
        if (b - newEndAudio < MIN_TAIL_SECONDS) return end
        return newEndAudio - off
    }
}
