/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.di

import com.gracie.music.lyrics.LyricsHelper
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface LyricsHelperEntryPoint {
    fun lyricsHelper(): LyricsHelper
}
