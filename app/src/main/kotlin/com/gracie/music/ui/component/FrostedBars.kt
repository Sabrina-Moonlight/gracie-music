/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/** Content behind the bottom bar and mini player; null when no frosted effect is enabled. */
val LocalNavHazeState = compositionLocalOf<HazeState?> { null }

/** Blurs what is behind this element and tints it with [color]. */
@Composable
fun Modifier.frosted(state: HazeState, color: Color): Modifier {
    val style = remember(color) {
        HazeBlurStyle {
            blurRadius(18.dp)
            backgroundColor(color)
            colorEffects(listOf(HazeColorEffect.tint(color.copy(alpha = 0.65f))))
        }
    }
    return hazeBlur(input = HazeInput.Sources(state), style = style)
}
