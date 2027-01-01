package com.gracie.music.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ajuste de cortes de sílaba con el volumen del audio: se mueven a las bajadas claras
 * y no se tocan cuando no hay bajada.
 */
class SyllableBoundaryRefinerTest {
    private val frame = 0.01

    /** Curva de [totalSeconds] en silencio (-70 dB) con tramos fuertes (-20 dB) en los intervalos dados. */
    private fun envelopeOf(totalSeconds: Double, loud: List<Pair<Double, Double>>, offset: Double = 0.0): AudioEnvelope {
        val levels = FloatArray((totalSeconds / frame).toInt()) { -70f }
        for ((a, b) in loud) {
            for (i in (a / frame).toInt() until (b / frame).toInt()) levels[i] = -20f
        }
        return AudioEnvelope(frame, levels, offset)
    }

    @Test
    fun cutsMoveToTheDipsBetweenSyllables() {
        // Tres sílabas con bajadas cerca de 1.245 y 1.745; las reglas habían puesto los cortes en 1.30 y 1.60
        val env = envelopeOf(4.0, listOf(1.00 to 1.22, 1.27 to 1.72, 1.77 to 1.90))
        val out = SyllableBoundaryRefiner.refine(env, doubleArrayOf(1.0, 1.3, 1.6, 1.9))
        assertTrue("primer corte ${out[1]}", out[1] in 1.20..1.30)
        assertTrue("segundo corte ${out[2]}", out[2] in 1.70..1.77)
        assertEquals(1.0, out[0], 0.0)
        assertEquals(1.9, out[3], 0.0)
    }

    @Test
    fun noDipMeansNothingMoves() {
        // Nota sostenida sin bajadas: se devuelven los mismos cortes
        val env = envelopeOf(4.0, listOf(1.0 to 1.9))
        val bounds = doubleArrayOf(1.0, 1.3, 1.6, 1.9)
        assertSame(bounds, SyllableBoundaryRefiner.refine(env, bounds))
    }

    @Test
    fun silenceMeansNothingMoves() {
        val env = envelopeOf(4.0, emptyList())
        val bounds = doubleArrayOf(1.0, 1.3, 1.6, 1.9)
        assertSame(bounds, SyllableBoundaryRefiner.refine(env, bounds))
    }

    @Test
    fun lyricOffsetIsApplied() {
        // La letra va 0.5 s antes que el audio: el audio de esas sílabas está 0.5 s más adelante
        val env = envelopeOf(4.0, listOf(1.50 to 1.72, 1.77 to 2.22, 2.27 to 2.40), offset = 0.5)
        val out = SyllableBoundaryRefiner.refine(env, doubleArrayOf(1.0, 1.3, 1.6, 1.9))
        assertTrue("primer corte ${out[1]}", out[1] in 1.20..1.30)
        assertTrue("segundo corte ${out[2]}", out[2] in 1.70..1.77)
        assertEquals(1.0, out[0], 0.0)
        assertEquals(1.9, out[3], 0.0)
    }

    @Test
    fun resultKeepsOrderAndMinimumLength() {
        val loud = (0 until 5).map { (1.0 + 0.1 * it) to (1.09 + 0.1 * it) }
        val env = envelopeOf(4.0, loud)
        val bounds = DoubleArray(6) { 1.0 + 0.1 * it }
        val out = SyllableBoundaryRefiner.refine(env, bounds)
        for (i in 0 until 5) assertTrue("sílaba $i dura poco", out[i + 1] - out[i] >= 0.06 - 1e-9)
        assertEquals(bounds[0], out[0], 0.0)
        assertEquals(bounds[5], out[5], 0.0)
    }

    @Test
    fun envelopeSurvivesSaveAndLoad() {
        val env = envelopeOf(2.0, listOf(0.5 to 1.0))
        val bytes = env.toBytes(12345L)
        val back = AudioEnvelope.fromBytes(bytes, 12345L)
        assertTrue(back != null)
        assertEquals(env.size, back!!.size)
        assertEquals(env.levels[60], back.levels[60], 0.5f)
        assertEquals(env.levels[10], back.levels[10], 0.5f)
        // Otro tamaño de audio: no sirve
        assertTrue(AudioEnvelope.fromBytes(bytes, 999L) == null)
    }
}
