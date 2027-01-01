/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */
package com.gracie.music.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import com.gracie.music.constants.EnableLandscapeScalingKey
import com.gracie.music.utils.rememberPreference

/**
 * Enlarges the interface on tablets and foldables. The user's display density is already
 * applied by com.dpi.DensityScaler, so it is not multiplied again here.
 */
@Composable
fun LargeScreenScale(content: @Composable () -> Unit) {
    val enabled by rememberPreference(EnableLandscapeScalingKey, true)
    val density = LocalDensity.current
    val windowSize = LocalWindowInfo.current.containerDpSize
    val smallestDp = minOf(windowSize.width, windowSize.height).value
    val scale = when {
        !enabled -> 1f
        smallestDp >= 840f -> 1.15f
        smallestDp >= 720f -> 1.1f
        smallestDp >= 600f -> 1.05f
        else -> 1f
    }
    CompositionLocalProvider(
        LocalDensity provides Density(density.density * scale, density.fontScale),
        content = content,
    )
}
