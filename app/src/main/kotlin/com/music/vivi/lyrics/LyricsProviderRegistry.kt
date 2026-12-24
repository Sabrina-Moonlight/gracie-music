/**
 * vivimusic Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.music.vivi.lyrics

import com.music.vivi.constants.PreferredLyricsProvider

/**
 * Central registry for all lyrics providers.
 * Maps provider names (used for persistence) to provider objects,
 * and handles serialization/deserialization of the custom priority order.
 */
object LyricsProviderRegistry {
    private val providerMap = mapOf(
        "YouLyPlus"       to YouLyPlusLyricsProvider,
        "Paxsenix"        to PaxSenixLyricsProvider,
        "BetterLyrics"    to BetterLyricsProvider,
        "BetterLyricsPortato" to BetterLyricsPortatoLyricsProvider,
        "LrcLib"          to LrcLibLyricsProvider,
        "Kugou"           to KuGouLyricsProvider,
        "Unison"          to UnisonLyricsProvider,
        "Limusic"         to LimusicLyricsProvider,
        "SimpMusic"       to SimpMusicLyricsProvider,
        "BiniLyrics"      to BiniLyricsProvider,
        "LrcRed"          to LrcRedLyricsProvider,
        "LrcCx"           to LrcCxLyricsProvider,
        "YouTubeSubtitle" to YouTubeSubtitleLyricsProvider,
        "YouTubeMusic"    to YouTubeLyricsProvider,
        "Genius"          to GeniusLyricsProvider,
        "Spotify"         to SpotifyLyricsProvider,
        "Lyricsify"       to LyricsifyLyricsProvider,
    )

    val providerNames = providerMap.keys.toList()

    fun getProviderByName(name: String): LyricsProvider? = providerMap[name]

    fun deserializeProviderOrder(orderString: String): List<String> {
        if (orderString.isBlank()) return getDefaultProviderOrder()
        return orderString.split(",").map { it.trim() }.filter { it in providerNames }
    }

    fun serializeProviderOrder(providers: List<String>): String =
        providers.filter { it in providerNames }.joinToString(",")

    fun getDefaultProviderOrder(): List<String> = listOf(
        "YouLyPlus",
        "Paxsenix",
        "BetterLyrics",
        "BetterLyricsPortato",
        "LrcLib",
        "Kugou",
        "Unison",
        "Limusic",
        "SimpMusic",
        "BiniLyrics",
        "LrcRed",
        "LrcCx",
        "YouTubeSubtitle",
        "YouTubeMusic",
        "Genius",
        "Spotify",
        "Lyricsify",
    )

    fun getOrderedProviders(orderString: String): List<LyricsProvider> =
        deserializeProviderOrder(orderString).mapNotNull { getProviderByName(it) }

    /** Maps a [PreferredLyricsProvider] enum value to its registry name, used for migration. */
    fun getProviderNameForEnum(enum: PreferredLyricsProvider): String = when (enum) {
        PreferredLyricsProvider.LRCLIB           -> "LrcLib"
        PreferredLyricsProvider.KUGOU            -> "Kugou"
        PreferredLyricsProvider.BETTER_LYRICS    -> "BetterLyrics"
        PreferredLyricsProvider.PAXSENIX         -> "Paxsenix"
        PreferredLyricsProvider.UNISON           -> "Unison"
        PreferredLyricsProvider.SPOTIFY          -> "Spotify"
        PreferredLyricsProvider.BINI_LYRICS      -> "BiniLyrics"
        PreferredLyricsProvider.LRC_RED          -> "LrcRed"
        PreferredLyricsProvider.YOULYPLUS        -> "YouLyPlus"
        PreferredLyricsProvider.YOUTUBE_SUBTITLE -> "YouTubeSubtitle"
        PreferredLyricsProvider.YOUTUBE_MUSIC    -> "YouTubeMusic"
    }

    /** Returns the human-readable display name for a registry provider key. */
    fun getDisplayName(name: String): String = when (name) {
        "YouLyPlus"       -> "YouLyPlus"
        "Paxsenix"        -> "PaxSenix"
        "BetterLyrics"    -> "Better Lyrics"
        "LrcLib"          -> "LrcLib"
        "Kugou"           -> "KuGou"
        "Unison"          -> "Unison"
        "Limusic"         -> "Limusic"
        "SimpMusic"       -> "SimpMusic"
        "BiniLyrics"      -> "Bini Lyrics"
        "LrcRed"          -> "lrc.red"
        "LrcCx"           -> "LrcAPI"
        "BetterLyricsPortato" -> "Better Lyrics (Portato)"
        "Genius"          -> "Genius"
        "Lyricsify"       -> "Lyricsify"
        "YouTubeSubtitle" -> "YouTube Subtitle"
        "YouTubeMusic"    -> "YouTube Music"
        else              -> name
    }
}
