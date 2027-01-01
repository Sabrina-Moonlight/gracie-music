package com.gracie.music.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsQualityTest {
    private fun lines(vararg seconds: Int) = seconds.mapIndexed { i, s ->
        "[%02d:%02d.00]line number %d".format(s / 60, s % 60, i)
    }.joinToString("\n")

    @Test
    fun lineSyncedIsValid() {
        assertEquals(LyricsQuality.LINE, LyricsQuality.analyze(lines(10, 20, 30, 40), 200).tier)
    }

    @Test
    fun allZeroTimesBecomePlainText() {
        val result = LyricsQuality.analyze(lines(0, 0, 0, 0), 200)
        assertEquals(LyricsQuality.PLAIN, result.tier)
        assertEquals("line number 0\nline number 1\nline number 2\nline number 3", result.lyrics)
    }

    @Test
    fun mostlyZeroTimesAreBroken() {
        assertEquals(LyricsQuality.PLAIN, LyricsQuality.analyze(lines(0, 0, 0, 0, 0, 90), 200).tier)
    }

    @Test
    fun plainTextAndEmpty() {
        assertEquals(LyricsQuality.PLAIN, LyricsQuality.analyze("hola\nadios\notra", 200).tier)
        assertEquals(LyricsQuality.NONE, LyricsQuality.analyze("  \n", 200).tier)
        assertEquals(LyricsQuality.NONE, LyricsQuality.analyze("[00:00.00]\n[00:00.00]", 200).tier)
    }

    @Test
    fun timesPastTheEndAreAnotherVersion() {
        assertEquals(LyricsQuality.PLAIN, LyricsQuality.analyze(lines(100, 300, 320, 340), 120).tier)
    }

    @Test
    fun packedWordsAreWordSynced() {
        val lrc = "[00:10.00]{agent:v1}hi there\n<hi:10.0:10.5:1|there:10.5:11.0:0>\n" +
            "[00:20.00]and you\n<and:20.0:20.5:1|you:20.5:21.0:0>\n" +
            "[00:30.00]bye\n<bye:30.0:31.0:0>"
        assertEquals(LyricsQuality.WORD, LyricsQuality.analyze(lrc, 200).tier)
    }

    @Test
    fun inlineWordsAreWordSynced() {
        val lrc = "[00:10.000]<00:10.000>Hel<00:10.500>lo<00:11.000>\n" +
            "[00:20.000]<00:20.000>my <00:20.500>friend<00:21.000>\n" +
            "[00:30.000]<00:30.000>bye<00:31.000>"
        assertEquals(LyricsQuality.WORD, LyricsQuality.analyze(lrc, 200).tier)
    }

    @Test
    fun brokenWordTimesStillCountAsLine() {
        val lrc = "[00:10.00]a b\n<a:0.0:0.0:1|b:0.0:0.0:0>\n" +
            "[00:20.00]c d\n<c:0.0:0.0:1|d:0.0:0.0:0>\n[00:30.00]e"
        assertEquals(LyricsQuality.LINE, LyricsQuality.analyze(lrc, 200).tier)
    }
}
