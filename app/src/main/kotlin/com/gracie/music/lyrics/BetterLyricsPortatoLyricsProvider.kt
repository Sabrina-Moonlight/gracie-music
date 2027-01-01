/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.lyrics

import android.content.Context
import com.gracie.music.betterlyrics.BetterLyrics
import com.gracie.music.constants.EnableBetterLyricsPortatoKey
import com.gracie.music.utils.dataStore
import com.gracie.music.utils.get

object BetterLyricsPortatoLyricsProvider : LyricsProvider {
    override val name = "BetterLyricsPortato"

    override fun isEnabled(context: Context): Boolean = context.dataStore[EnableBetterLyricsPortatoKey] ?: true

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> = BetterLyrics.getPortatoLyrics(title, artist, duration, album)

    override suspend fun getAllLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
        callback: (String) -> Unit,
    ) {
        BetterLyrics.getAllPortatoLyrics(title, artist, duration, album, callback)
    }
}

