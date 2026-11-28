package com.music.vivi.ui.component.lyrics.words

// Mínimo que dura la iluminación (el degradado) de una sílaba/palabra. Las muy cortas ya no se
// encienden "de golpe": empiezan a la misma hora de siempre, pero su transición se nota y se
// solapa con la de la siguiente. Las que ya duran más que esto no cambian.
internal const val MIN_WORD_ANIMATION_DURATION_MS = 250L

internal fun lyricsWordAnimationDurationMs(durationMs: Long): Long = durationMs.coerceAtLeast(MIN_WORD_ANIMATION_DURATION_MS)

internal fun lyricsWordAnimationProgress(
    positionMs: Long,
    startMs: Long,
    endMs: Long,
): Float {
    val durationMs = lyricsWordAnimationDurationMs(endMs - startMs)
    return ((positionMs - startMs).toFloat() / durationMs).coerceIn(0f, 1f)
}
