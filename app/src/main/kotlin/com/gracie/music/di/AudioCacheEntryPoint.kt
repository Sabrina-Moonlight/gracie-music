/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.di

import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.SimpleCache
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Da a la pantalla de letras acceso de solo lectura a las cachés de audio (canciones oídas y descargadas). */
@OptIn(UnstableApi::class)
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AudioCacheEntryPoint {
    @PlayerCache
    fun playerCache(): SimpleCache

    @DownloadCache
    fun downloadCache(): SimpleCache
}
