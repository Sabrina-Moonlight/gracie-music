package com.gracie.music.ui.component.lyrics.words

// Mínimo que dura la iluminación (el degradado) de una sílaba/palabra. Las muy cortas ya no se
// encienden "de golpe": empiezan a la misma hora de siempre, pero su transición se nota y se
// solapa con la de la siguiente. Las que ya duran más que esto no cambian.
internal const val MIN_WORD_ANIMATION_DURATION_MS = 250L

// Letra línea por línea con Expressive: cada palabra dura 180 ms, como en el proyecto original.
internal const val LINE_SYNC_WORD_DURATION_MS = 180L

internal fun lyricsWordAnimationDurationMs(
    durationMs: Long,
    minDurationMs: Long = MIN_WORD_ANIMATION_DURATION_MS,
): Long = durationMs.coerceAtLeast(minDurationMs)

internal fun lyricsWordAnimationProgress(
    positionMs: Long,
    startMs: Long,
    endMs: Long,
    minDurationMs: Long = MIN_WORD_ANIMATION_DURATION_MS,
): Float {
    val durationMs = lyricsWordAnimationDurationMs(endMs - startMs, minDurationMs)
    return ((positionMs - startMs).toFloat() / durationMs).coerceIn(0f, 1f)
}
