package com.music.vivi.lyrics.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceAnalysisStoreTest {
    @Test
    fun guardaYLeeIgual() {
        val original = VoiceAnalysis(1234567L, listOf(TimedWord("hello", 11.2), TimedWord("world", 1.0E-4), TimedWord("it's", 200.5)))
        val back = VoiceAnalysisStore.decode(VoiceAnalysisStore.encode(original))
        assertNotNull(back)
        assertEquals(1234567L, back!!.contentLength)
        assertEquals(listOf("hello", "world", "it's"), back.words.map { it.text })
        assertEquals(listOf(11.2, 1.0E-4, 200.5), back.words.map { it.start })
    }

    @Test
    fun sinPalabrasEsValido() {
        val back = VoiceAnalysisStore.decode(VoiceAnalysisStore.encode(VoiceAnalysis(10L, emptyList())))
        assertNotNull(back)
        assertEquals(0, back!!.words.size)
    }

    @Test
    fun espaciosYSaltosSeLimpian() {
        val back = VoiceAnalysisStore.decode(VoiceAnalysisStore.encode(VoiceAnalysis(5L, listOf(TimedWord("a\tb\nc", 1.0), TimedWord("   ", 2.0)))))
        assertEquals(listOf("a b c"), back!!.words.map { it.text })
    }

    @Test
    fun archivosRotosSeRechazan() {
        assertNull(VoiceAnalysisStore.decode(""))
        assertNull(VoiceAnalysisStore.decode("V2\t10\t0\n"))
        assertNull(VoiceAnalysisStore.decode("V1\t10\n"))
        assertNull(VoiceAnalysisStore.decode("V1\tabc\t1\n1.0\thola\n"))
        assertNull(VoiceAnalysisStore.decode("V1\t10\t2\n1.0\ta\nxx\n"))
        assertNull(VoiceAnalysisStore.decode("V1\t10\t3\n"))
        assertNull(VoiceAnalysisStore.decode("V1\t10\t1\n1.0\ta\n2.0\tb\n"))
    }
}
