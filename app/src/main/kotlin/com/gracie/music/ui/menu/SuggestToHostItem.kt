package com.gracie.music.ui.menu

import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.gracie.music.LocalListenTogetherManager
import com.gracie.music.R
import com.gracie.music.listentogether.TrackInfo
import com.gracie.music.models.MediaMetadata
import com.gracie.music.ui.component.Material3MenuItemData

/** Opción para invitados de "Escuchar juntos"; devuelve null si no toca mostrarla. */
@Composable
fun suggestToHostItem(metadata: MediaMetadata, onDismiss: () -> Unit): Material3MenuItemData? {
    val manager = LocalListenTogetherManager.current ?: return null
    val role by manager.role.collectAsState()
    // Leer el rol hace que el menú se actualice si cambia mientras está abierto.
    if (!manager.isInRoom || manager.isHost) return null

    return Material3MenuItemData(
        title = { Text(text = stringResource(R.string.suggest_to_host)) },
        icon = {
            Icon(
                painter = painterResource(R.drawable.queue_music),
                contentDescription = null,
            )
        },
        onClick = {
            manager.suggestTrack(
                TrackInfo(
                    id = metadata.id,
                    title = metadata.title,
                    artist = metadata.artists.joinToString(", ") { it.name },
                    album = metadata.album?.title,
                    duration = if (metadata.duration > 0) metadata.duration * 1000L else 180000L,
                    thumbnail = metadata.thumbnailUrl,
                )
            )
            onDismiss()
        },
    )
}
