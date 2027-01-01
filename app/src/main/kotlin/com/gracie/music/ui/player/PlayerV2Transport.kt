/**
 * Gracie Music
 * Anterior · Play/Pausa · Siguiente del player v2, con las animaciones de Gracie Music.
 * Licensed under GPL-3.0 | See git history for contributors
 */
package com.gracie.music.ui.player

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.gracie.music.R

@Composable
internal fun PlayerV2Transport(
    isPlaying: Boolean,
    ended: Boolean,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    color: Color,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    isGuest: Boolean = false,
    isMuted: Boolean = false,
    onToggleMute: () -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OldPlayerSkipButton(
            iconRes = R.drawable.ic_player_previous,
            color = color,
            enabled = canSkipPrevious && !isGuest,
            onClick = onPrevious,
            modifier = Modifier.size(width = 42.dp, height = 30.dp),
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(76.dp)
                .oldPlayerPressCircle(color)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = if (isGuest) onToggleMute else onPlayPause,
                ),
        ) {
            if (isGuest) {
                Image(
                    painter = painterResource(if (isMuted) R.drawable.volume_off else R.drawable.volume_up),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(color),
                    modifier = Modifier.size(44.dp),
                )
            } else if (ended) {
                Image(
                    painter = painterResource(R.drawable.replay),
                    contentDescription = stringResource(R.string.replay_cd),
                    colorFilter = ColorFilter.tint(color),
                    modifier = Modifier.size(44.dp),
                )
            } else {
                OldPlayerPlayPauseIcon(
                    isPlaying = isPlaying,
                    color = color,
                    modifier = Modifier.size(44.dp),
                )
            }
        }

        OldPlayerSkipButton(
            iconRes = R.drawable.ic_player_next,
            color = color,
            enabled = canSkipNext && !isGuest,
            onClick = onNext,
            modifier = Modifier.size(width = 42.dp, height = 30.dp),
        )
    }
}
