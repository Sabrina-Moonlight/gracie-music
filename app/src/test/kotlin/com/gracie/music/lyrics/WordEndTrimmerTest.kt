package com.gracie.music.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Recorte del final de una palabra estirada sobre una pausa: solo con una caída clara de la voz.
 */
class WordEndTrimmerTest {
    private val frame = 0.01

    /** Curva de [totalSeconds] en silencio (-70 dB) con tramos fuertes (-20 dB) en los intervalos dados. */
    private fun envelopeOf(totalSeconds: Double, loud: List<Pair<Double, Double>>, offset: Double = 0.0, base: Float = -70f): AudioEnvelope {
        val levels = FloatArray((totalSeconds / frame).toInt()) { base }
        for ((a, b) in loud) {
            for (i in (a / frame).toInt() until (b / frame).toInt()) levels[i] = -20f
        }
        return AudioEnvelope(frame, levels, offset)
    }

    @Test
    fun trimsTheSilentTail() {
        // La palabra dura de 1.0 a 2.0 pero la voz solo suena hasta 1.4
        val env = envelopeOf(4.0, listOf(1.0 to 1.4))
        val end = WordEndTrimmer.trimEnd(env, 1.0, 2.0)
        assertTrue("fin $end", end in 1.40..1.55)
    }

    @Test
    fun voiceUntilTheEndMeansNoChange() {
        val env = envelopeOf(4.0, listOf(1.0 to 2.0))
        assertEquals(2.0, WordEndTrimmer.trimEnd(env, 1.0, 2.0), 0.0)
    }

    @Test
    fun noClearDropMeansNoChange() {
        // Ruido o música pareja todo el tiempo: no hay caída
        val env = envelopeOf(4.0, listOf(1.0 to 1.4), base = -25f)
        assertEquals(2.0, WordEndTrimmer.trimEnd(env, 1.0, 2.0), 0.0)
    }

    @Test
    fun shortTailOrShortWordIsLeftAlone() {
        val env = envelopeOf(4.0, listOf(1.0 to 1.8, 3.0 to 3.2))
        assertEquals(2.0, WordEndTrimmer.trimEnd(env, 1.0, 2.0), 0.0) // cola de 0.2 s
        assertEquals(3.3, WordEndTrimmer.trimEnd(env, 3.0, 3.3), 0.0) // palabra de 0.3 s
    }

    @Test
    fun silentWordIsLeftAlone() {
        val env = envelopeOf(4.0, emptyList())
        assertEquals(2.0, WordEndTrimmer.trimEnd(env, 1.0, 2.0), 0.0)
    }

    @Test
    fun lyricOffsetIsApplied() {
        // La letra va 0.5 s antes que el audio: la voz de esta palabra suena de 1.5 a 1.9 en el audio
        val env = envelopeOf(4.0, listOf(1.5 to 1.9), offset = 0.5)
        val end = WordEndTrimmer.trimEnd(env, 1.0, 2.0)
        assertTrue("fin $end", end in 1.40..1.55)
    }

    @Test
    fun startNeverMovesAndEndNeverGrows() {
        // La voz empieza tarde: no hay cola, y el inicio no es asunto de este recorte
        val env = envelopeOf(4.0, listOf(1.4 to 2.0))
        assertEquals(2.0, WordEndTrimmer.trimEnd(env, 1.0, 2.0), 0.0)
    }

    @Test
    fun applyTrimsOnlyWordsThatTouchTheNextOne() {
        val env = envelopeOf(6.0, listOf(1.0 to 1.4, 3.0 to 3.5))
        val words = listOf(
            WordTimestamp("hola", 1.0, 3.0), // toca la siguiente: se recorta
            WordTimestamp("amigo", 3.0, 3.5, hasTrailingSpace = true), // última, sin cola: igual
        )
        val entries = listOf(LyricsEntry(1000L, "hola amigo", words))
        val oldEnv = LyricsSyllables.audioEnvelope
        try {
            LyricsSyllables.audioEnvelope = env
            val out = LyricsSyllables.apply(entries)
            val w = out[0].words!!
            assertTrue("fin ${w[0].endTime}", w[0].endTime in 1.40..1.55)
            assertEquals(1.0, w[0].startTime, 0.0)
            assertEquals(3.0, w[1].startTime, 0.0)
        } finally {
            LyricsSyllables.audioEnvelope = oldEnv
        }
    }
}
