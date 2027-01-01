package com.gracie.music.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Palabras difíciles de letras y cómo deben cortarse en sílabas (inglés).
 * Si una regla cambia y rompe una palabra, falla el test con la palabra y el corte que salió.
 */
class LyricsSyllablesTest {

    /** Corta la palabra con las reglas del proyecto y la devuelve como "wi-shing". */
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
        "wi-shing", "lo-ving", "run-ning", "be-ing", "crum-bling", "no-thing",
    )

    @Test
    fun pluralIngs() = check("fee-lings", "mee-tings")

    @Test
    fun awayCompounds() = check("get-a-way")

    @Test
    fun sibilantEndings() = check("wa-shes", "tea-cher", "ri-cher", "pu-sher")

    @Test
    fun anyCompounds() = check("any-one", "any-thing", "any-more")

    @Test
    fun specialWords() = check("rhy-thm", "be-yon-ce", "ne-ver", "e-le-ven", "e-le-ment", "e-ver", "e-very")

    @Test
    fun commonLyricWords() = check("ba-by", "cra-zy", "for-get", "hel-lo", "to-night", "wa-ter")

    /** Palabras de dos sílabas que no deben verse como tres: la e de fore y shore es muda. */
    @Test
    fun silentEBeforeCompoundTail() = check("fore-ground", "shore-line", "fore-front", "mile-stone", "pipe-line")

    @Test
    fun yeaStaysOneSyllable() {
        assertEquals(emptyList<Int>(), LyricsSyllables.syllableCuts("yea", false))
    }

    /** Palabras del diccionario corregidas por sonido (mo-ther suena "mo-then") y las que ya estaban bien. */
    @Test
    fun dictionaryFixes() = check(
        "mo-ther", "mo-thers", "ga-ther", "to-ge-ther", "ra-ther", "lea-ther", "wi-ther",
        "le-mon", "le-mo-nade", "he-ro", "he-roes", "ze-ro", "rea-dy", "tea-cher", "tea-chers",
        "bro-ther", "e-ffect", "de-vil",
    )

    /** "-ed" que suena: se corta como se dice (wan-ted, nee-ded); doblada se parte (pad-ded). */
    @Test
    fun soundedEd() = check(
        "wan-ted", "nee-ded", "wai-ted", "hun-ted", "star-ted", "tes-ted", "pain-ted", "lif-ted", "loa-ded",
        "en-ded", "gree-ted", "a-ba-ted", "in-vi-ted", "u-ni-ted", "de-ci-ded", "ex-ci-ted", "fa-ded",
        "pad-ded", "plot-ted", "walked", "loved",
    )

    /** Vocal corta + una consonante sola: la consonante empieza la sílaba siguiente (le-mon). Con r o en palabras protegidas no cambia. */
    @Test
    fun openedDictionaryWords() = check(
        "co-lor", "ca-me-ra", "ci-ti-zen", "mo-del", "fa-mi-ly", "ba-lance", "pa-lace", "vi-si-ble",
        "ne-ver", "e-le-ven", "e-le-ment", "se-cond", "par-ent", "cha-rac-ter", "any-thin'", "lo-ver", "co-ver",
    )

    /** Vocales que se separan (ra-di-us, a-li-en, au-di-ence, gi-ant, i-de-al), "-ingly", "-iest" y str/spr. */
    @Test
    fun hiatusAndEndings() = check(
        "ra-dius", "me-dium", "mu-se-um", "a-lien", "au-dience", "gi-ant", "i-de-al", "the-a-ter",
        "ac-cor-ding-ly", "a-ma-zing-ly", "hap-pi-est", "con-struct", "in-spire", "ab-stract",
        "mis-tress", "mon-ster", "priest", "friend", "client", "sci-ence", "pa-tient",
    )

    /** "e" muda dentro de una compuesta: la "e" se queda con su palabra (nine-ty, home-sick, note-book). */
    @Test
    fun silentEInCompounds() = check(
        "nine-ty", "safe-ty", "nine-teen", "home-sick", "note-book", "there-fore", "ware-house", "side-walk",
        "be-fore", "twen-ty",
    )

    /** Tanda de canciones del diccionario (superlativos, "-ered") y "-zzling" por regla. */
    @Test
    fun songWordsBatch() = check(
        "co-vered", "dis-co-vered", "shi-vered", "nea-rest", "dea-rest", "dar-kest", "har-dest", "swee-test",
        "clo-sest", "nea-rer", "ne-ver-land", "fo-re-ver-more", "daz-zling", "puz-zling", "twin-kling",
    )

    /** Jerga cantada sin apóstrofe (lovin, cryin, runnin) y nombres propios de la tanda 2. */
    @Test
    fun slangInAndNames() = check(
        "lo-vin", "cry-in", "fee-lin", "drea-min", "run-nin", "some-thin", "no-thin", "dar-lin", "dar-lin'",
        "be-gin", "ro-bin", "ca-bin", "nash-ville", "brook-lyn", "se-at-tle", "shake-speare", "ein-stein",
        "gon-na", "wan-na", "got-ta",
    )

    /** Palabras como se cantan: fo-re-ver, dia-mond, lo-yal-ty, to-wer y su familia. */
    @Test
    fun sungOpenSyllables() = check(
        "fo-re-ver", "dia-mond", "dia-monds", "lo-yal", "lo-yal-ty", "ro-yal", "vo-yage", "to-wer", "to-wers",
        "po-wer", "flo-wer", "flo-wers", "sho-wer", "lo-wer", "co-ward",
    )

    /** Como se dicen al hablar (tanda hablada). */
    @Test
    fun spokenSyllables() = check(
        "mi-se-ry", "mys-te-ry", "pa-ra-dise", "fu-ne-ral", "ga-la-xy", "qui-ver", "pro-mi-sing",
    )

    /** Compuestas y "-owed" (ronda probada en bloque). */
    @Test
    fun testedRound() = check(
        "re-write", "re-start", "un-spo-ken", "un-writ-ten", "dis-ho-nest",
        "sand-storm", "birth-stone", "door-step", "look-out", "walk-out", "home-made", "off-line",
        "bor-rowed", "swal-lowed", "fol-lowed", "al-lowed", "val-u-a-ble", "con-science", "eve-ning",
    )

    /** Reportadas: miracle, dirty, reattached y parecidas. */
    @Test
    fun reportedWords() = check(
        "mi-ra-cle", "o-ra-cle", "dir-ty", "thirs-ty", "re-at-tached", "re-ad-just",
    )

    /** Jerga y nombres. */
    @Test
    fun slangAndNames() = check(
        "shoul-da", "coul-da", "woul-da", "migh-ta", "gran-de", "lou-is", "so-phia", "flo-ri-da", "no-ah", "ry-an",
    )

    /** Ninguna "y" sola al final: moo-dy, lu-cky, cat-chy. */
    @Test
    fun noLoneY() = check(
        "moo-dy", "gree-dy", "hea-vy", "lu-cky", "tri-cky", "stor-my", "rai-ny", "cat-chy", "eigh-ty", "gal-le-ry",
    )

    /** Reportadas: "ria", "vio", "pia" suenan en una sola sílaba. */
    @Test
    fun iPlusVowelStaysTogether() = check(
        "glo-ria", "ma-ria", "vio-let", "vio-lin", "pia-no", "vio", "lion", "ra-dio", "hap-pi-er", "di-et", "sci-ence", "tri-umph",
    )

    /** Si el proveedor ya las manda partidas (vi|o), se juntan con sus tiempos, en cualquier idioma. */
    @Test
    fun providerPiecesAreJoined() {
        val words = listOf(
            WordTimestamp("vi", 1.0, 1.3, hasTrailingSpace = false),
            WordTimestamp("o", 1.3, 1.8),
            WordTimestamp("rí", 2.0, 2.4, hasTrailingSpace = false),
            WordTimestamp("a", 2.4, 2.9),
        )
        val out = LyricsSyllables.apply(listOf(LyricsEntry(1000L, "vio ría", words))).first().words!!
        assertEquals(listOf("vio", "rí", "a"), out.map { it.text })
        assertEquals(1.0, out[0].startTime, 0.001)
        assertEquals(1.8, out[0].endTime, 0.001)
        assertEquals(true, out[0].hasTrailingSpace)
    }
}
