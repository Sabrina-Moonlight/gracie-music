package com.gracie.music.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tiempos de fin de palabra en letras con tiempo por palabra: la pausa no debe pintarse como
 * cantada, y la última palabra de la línea no debe apagarse antes de terminar.
 */
class LyricsUtilsTimingTest {

    @Test
    fun shortWordKeepsItsEnd() {
        assertEquals(11.5, LyricsUtils.trimPausedWordEnd(10.0, 11.5, "love"), 1e-9)
        assertEquals(11.8, LyricsUtils.trimPausedWordEnd(10.0, 11.8, "love"), 1e-9) // justo en el límite
    }

    @Test
    fun longPauseIsTrimmed() {
        // "always" suena ~0,7 s, la siguiente empieza 2,1 s después: se queda en 1,5 s
        assertEquals(12.2, LyricsUtils.trimPausedWordEnd(10.7, 12.8, "always"), 1e-9)
        // palabra corta con pausa larga: mínimo 0,9 s
        assertEquals(10.9, LyricsUtils.trimPausedWordEnd(10.0, 15.0, "I"), 1e-9)
        // sin letras: también el mínimo
        assertEquals(10.9, LyricsUtils.trimPausedWordEnd(10.0, 15.0, "♪"), 1e-9)
    }

    @Test
    fun trimNeverExtendsTheEnd() {
        assertEquals(10.9, LyricsUtils.trimPausedWordEnd(10.0, 11.9, "a"), 1e-9)
        val end = LyricsUtils.trimPausedWordEnd(10.0, 11.85, "extraordinary")
        assertEquals(true, end <= 11.85)
    }

    @Test
    fun lastWordHoldIsGenerousButLimited() {
        assertEquals(1.2, LyricsUtils.lastWordHoldSeconds("you"), 1e-9)
        assertEquals(2.1, LyricsUtils.lastWordHoldSeconds("forever"), 1e-9)
        assertEquals(3.0, LyricsUtils.lastWordHoldSeconds("extraordinarily"), 1e-9)
    }
}
