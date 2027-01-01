package com.gracie.music.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

class LimusicTest {
    @Test
    fun syllablesStayInTheSameWord() {
        val body = """{"video_id":"abcdefghijk","lines":[{"text":"never go","time_ms":1000,"words":[
            {"text":"ne","start_ms":1000,"end_ms":1200},
            {"text":"ver ","start_ms":1200,"end_ms":1500},
            {"text":"go","start_ms":1500,"end_ms":2000}]}]}"""
        assertEquals(
            "[00:01.00]never go\n<ne:1.0:1.2:0|ver:1.2:1.5:1|go:1.5:2.0:1>",
            LimusicLyricsProvider.toLyrics(body, "abcdefghijk"),
        )
    }
}
