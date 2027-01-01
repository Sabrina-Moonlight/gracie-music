package com.gracie.music.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

class FastWordsTest {

    private fun words(vararg w: WordTimestamp): List<String> {
        val line = LyricsEntry(0L, "the way you and the", words = w.toList())
        return LyricsSyllables.apply(listOf(line)).first().words!!.map { it.text }
    }

    @Test
    fun fastWordStaysWhole() =
        assertEquals(listOf("being", "the"), words(WordTimestamp("being", 1.0, 1.3), WordTimestamp("the", 1.5, 1.7)))

    @Test
    fun slowWordIsStillSplit() =
        assertEquals(listOf("be", "ing", "the"), words(WordTimestamp("being", 1.0, 2.0), WordTimestamp("the", 2.2, 2.4)))

    @Test
    fun fastProviderPiecesAreJoined() = assertEquals(
        listOf("being", "the"),
        words(
            WordTimestamp("be", 1.0, 1.15, hasTrailingSpace = false),
            WordTimestamp("ing", 1.15, 1.3),
            WordTimestamp("the", 1.5, 1.7),
        ),
    )
}
