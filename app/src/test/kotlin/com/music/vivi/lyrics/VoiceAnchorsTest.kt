package com.music.vivi.lyrics

import com.music.vivi.lyrics.voice.TimedWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * Corrección de palabras con lo oído por el modelo: solo errores claros, sin falsos ni sin confianza.
 */
class VoiceAnchorsTest {
    /** [words] palabras de 1 s, de 4 en 4 por línea, cada una termina donde empieza la siguiente. */
    private fun song(words: Int = 40, perLine: Int = 4): List<LyricsEntry> =
        (0 until words / perLine).map { line ->
            val ws = (0 until perLine).map { k ->
                val i = line * perLine + k
                WordTimestamp("wd%02dx".format(i), 1.0 + i, 2.0 + i)
            }
            LyricsEntry((ws.first().startTime * 1000).toLong(), ws.joinToString(" ") { it.text }, ws)
        }

    private fun flat(entries: List<LyricsEntry>) = entries.flatMap { it.words.orEmpty() }

    /** Lo oído: cada palabra con un desfase fijo [bias] y errores propios en [mods] (índice -> segundos). */
    private fun heardOf(entries: List<LyricsEntry>, bias: Double, mods: Map<Int, Double> = emptyMap()) =
        flat(entries).mapIndexed { i, w -> TimedWord(w.text, w.startTime + bias + (mods[i] ?: 0.0)) }

    @Test
    fun movesAWordThatIsClearlyOffAndKeepsItsNeighboursTidy() {
        val entries = song()
        // Todas oídas 0,3 s tarde (desfase fijo), pero la palabra 13 se oyó 0,4 s antes que las demás
        val out = flat(VoiceAnchors.align(entries, heardOf(entries, 0.3, mapOf(13 to -0.4))))
        val before = flat(entries)
        assertEquals(before[13].startTime - 0.4, out[13].startTime, 1e-9)
        assertEquals(before[13].endTime - 0.4, out[13].endTime, 1e-9)
        // La anterior (misma línea) cierra donde empieza ahora la 13
        assertEquals(out[13].startTime, out[12].endTime, 1e-9)
        // El resto, igual
        for (i in before.indices) {
            if (i == 12 || i == 13) continue
            assertEquals("palabra $i", before[i], out[i])
        }
    }

    @Test
    fun aLaterWordKeepsItsEndInsideTheNextWord() {
        val entries = song()
        val out = flat(VoiceAnchors.align(entries, heardOf(entries, 0.0, mapOf(14 to 0.4))))
        val before = flat(entries)
        assertEquals(before[14].startTime + 0.4, out[14].startTime, 1e-9)
        // Su fin no pasa del inicio de la siguiente
        assertEquals(before[15].startTime, out[14].endTime, 1e-9)
        // La anterior tocaba su inicio: la sigue
        assertEquals(out[14].startTime, out[13].endTime, 1e-9)
    }

    @Test
    fun aFarAwayFalseMatchIsIgnored() {
        val entries = song()
        val out = VoiceAnchors.align(entries, heardOf(entries, 0.3, mapOf(14 to 5.0)))
        assertEquals(entries, out)
    }

    @Test
    fun smallErrorsAreLeftAlone() {
        val entries = song()
        val out = VoiceAnchors.align(entries, heardOf(entries, 0.3, mapOf(14 to 0.05)))
        assertEquals(entries, out)
    }

    @Test
    fun tooFewMatchesMeansNoChange() {
        val entries = song(words = 4, perLine = 4)
        val out = VoiceAnchors.align(entries, heardOf(entries, 0.3, mapOf(2 to 0.4)))
        assertEquals(entries, out)
    }

    @Test
    fun neverMovesAWordBeforeTheStartOfItsLine() {
        val entries = song()
        // La palabra 12 abre su línea: oída 0,4 s antes, pero no puede salir de su línea
        val out = VoiceAnchors.align(entries, heardOf(entries, 0.3, mapOf(12 to -0.4)))
        assertEquals(entries, out)
    }

    @Test
    fun wrongAndExtraHeardWordsDoNotBreakIt() {
        val entries = song()
        val heard = heardOf(entries, 0.3, mapOf(21 to 0.4)).toMutableList()
        heard[10] = TimedWord("zzzz", heard[10].start)
        heard.add(15, TimedWord("extra", 9.9))
        val out = flat(VoiceAnchors.align(entries, heard))
        assertEquals(flat(entries)[21].startTime + 0.4, out[21].startTime, 1e-9)
    }

    @Test
    fun withoutHeardWordsApplyReturnsTheSameList() {
        val entries = song()
        VoiceAnchors.heard = null
        assertSame(entries, VoiceAnchors.apply(entries))
    }
}
