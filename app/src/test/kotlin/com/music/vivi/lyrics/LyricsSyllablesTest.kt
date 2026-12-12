package com.music.vivi.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Palabras difíciles de letras y cómo deben cortarse en sílabas (inglés).
 * Si una regla cambia y rompe una palabra, falla el test con la palabra y el corte que salió.
 */
class LyricsSyllablesTest {

    /** Corta la palabra con las reglas del proyecto y la devuelve como "wish-ing". */
    private fun cut(word: String): String {
        val cuts = LyricsSyllables.syllableCuts(word, false)
        val sb = StringBuilder()
        for (i in word.indices) {
            if (i in cuts) sb.append('-')
            sb.append(word[i])
        }
        return sb.toString()
    }

    private fun check(vararg expected: String) {
        for (spec in expected) {
            val word = spec.replace("-", "")
            assertEquals("Corte de \"$word\"", spec, cut(word))
        }
    }

    @Test
    fun endingIngCutsBeforeIng() = check(
        "wish-ing", "lov-ing", "run-ning", "be-ing", "crum-bling", "no-thing",
    )

    @Test
    fun pluralIngs() = check("feel-ings", "meet-ings")

    @Test
    fun awayCompounds() = check("get-a-way")

    @Test
    fun sibilantEndings() = check("wash-es", "teach-er", "rich-er", "push-er")

    @Test
    fun anyCompounds() = check("an-y-one", "an-y-thing")

    @Test
    fun specialWords() = check("rhy-thm", "be-yon-ce", "nev-er", "e-lev-en", "el-e-ment")

    @Test
    fun commonLyricWords() = check("ba-by", "cra-zy", "for-get", "hel-lo", "to-night", "wa-ter")

    @Test
    fun yeaStaysOneSyllable() {
        assertEquals(emptyList<Int>(), LyricsSyllables.syllableCuts("yea", false))
    }
}
