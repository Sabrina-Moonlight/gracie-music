/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.lyrics

import android.content.Context
import com.music.innertube.YouTube
import com.music.paxsenix.Paxsenix
import com.gracie.music.constants.EnablePaxsenixKey
import com.gracie.music.utils.dataStore
import com.gracie.music.utils.get
import timber.log.Timber
import java.util.Locale

object PaxSenixLyricsProvider : LyricsProvider {
    private const val TAG = "PaxSenixProvider"

    override val name = "Paxsenix"

    override fun isEnabled(context: Context): Boolean {
        // Also initializes the client lazily on first enable check
        val enabled = context.dataStore[EnablePaxsenixKey] ?: true
        if (enabled) {
            Paxsenix.init(context)
        }
        return enabled
    }

    private fun applyUserRegion() {
        val locale = YouTube.locale
        val country = locale.gl.lowercase(Locale.ROOT)
        if (country.length != 2) return
        Paxsenix.storefront = country
        Paxsenix.languageTag = if ('-' in locale.hl) locale.hl else "${locale.hl}-${locale.gl}"
    }

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> {
        Timber.tag(TAG).d("getLyrics: title='$title', artist='$artist', duration=$duration")
        return try {
            applyUserRegion()
            Paxsenix.getLyrics(title, artist, duration, album)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Exception in getLyrics")
            Result.failure(e)
        }
    }

    override suspend fun getAllLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
        callback: (String) -> Unit,
    ) {
        Timber.tag(TAG).d("getAllLyrics called")
        try {
            applyUserRegion()
            Paxsenix.getAllLyrics(title, artist, duration, album, callback)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error fetching lyrics from Paxsenix")
        }
    }
}
