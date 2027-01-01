/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.ui.menu

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.offline.Download
import android.widget.Toast
import android.net.Uri
import kotlinx.coroutines.launch
import com.gracie.music.utils.PlaylistExporter
import com.gracie.music.utils.getExportFileUri
import com.gracie.music.utils.saveToPublicDocuments
import com.gracie.music.R
import com.gracie.music.db.entities.Playlist
import com.gracie.music.db.entities.PlaylistSong
import com.gracie.music.db.entities.PlaylistSongMap
import com.gracie.music.db.entities.Song
import com.gracie.music.ui.component.DefaultDialog
import com.gracie.music.ui.component.Material3MenuGroup
import com.gracie.music.ui.component.Material3MenuItemData

/**
 * Menu for Local Playlist Screen
 */
@Composable
fun LocalPlaylistMenu(
    playlist: Playlist,
    songs: List<PlaylistSong>,
    context: Context,
    downloadState: Int,
    onEdit: () -> Unit,
    onSync: () -> Unit,
    onDelete: () -> Unit,
    onDownload: () -> Unit,
    onQueue: () -> Unit,
    onDismiss: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val localContext = LocalContext.current
    val (showExportDialog, setShowExportDialog) = remember { mutableStateOf(false) }

    val downloadMenuItem = when (downloadState) {
        Download.STATE_COMPLETED -> Material3MenuItemData(
            title = { Text(stringResource(R.string.remove_download)) },
            description = { Text(stringResource(R.string.remove_download_playlist_desc)) },
            icon = {
                Icon(
                    painter = painterResource(R.drawable.offline),
                    contentDescription = null
                )
            },
            onClick = {
                onDownload()
                onDismiss()
            }
        )
        Download.STATE_QUEUED, Download.STATE_DOWNLOADING -> Material3MenuItemData(
            title = { Text(stringResource(R.string.downloading)) },
            description = { Text(stringResource(R.string.download_in_progress_desc)) },
            icon = {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp
                )
            },
            onClick = {
                onDownload()
                onDismiss()
            }
        )
        else -> Material3MenuItemData(
            title = { Text(stringResource(R.string.action_download)) },
            description = { Text(stringResource(R.string.download_playlist_desc)) },
            icon = {
                Icon(
                    painter = painterResource(R.drawable.download),
                    contentDescription = null
                )
            },
            onClick = {
                onDownload()
                onDismiss()
            }
        )
    }

    val isYouTubePlaylist = playlist.playlist.browseId != null

    val menuItems = buildList {
        add(
            Material3MenuItemData(
                title = { Text(stringResource(R.string.edit)) },
                description = { Text(stringResource(R.string.edit_playlist)) },
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.edit),
                        contentDescription = null
                    )
                },
                onClick = {
                    onEdit()
                    onDismiss()
                }
            )
        )

        // Show sync button only for YouTube playlists
        if (isYouTubePlaylist) {
            add(
                Material3MenuItemData(
                    title = { Text(stringResource(R.string.action_sync)) },
                    description = { Text(stringResource(R.string.sync_playlist_desc)) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.sync),
                            contentDescription = null
                        )
                    },
                    onClick = {
                        onSync()
                        onDismiss()
                    }
                )
            )
        }

        add(
            Material3MenuItemData(
                title = { Text(stringResource(R.string.add_to_queue)) },
                description = { Text(stringResource(R.string.add_to_queue_desc)) },
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.queue_music),
                        contentDescription = null
                    )
                },
                onClick = {
                    onQueue()
                    onDismiss()
                }
            )
        )

        add(downloadMenuItem)

        add(
            Material3MenuItemData(
                title = { Text(stringResource(R.string.share)) },
                description = { Text(stringResource(R.string.share_playlist_desc)) },
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.share),
                        contentDescription = null
                    )
                },
                onClick = {
                    val shareText = if (isYouTubePlaylist) {
                        "https://music.youtube.com/playlist?list=${playlist.playlist.browseId}"
                    } else {
                        songs.joinToString("\n") { it.song.song.title }
                    }
                    val sendIntent: Intent = Intent().apply {
                        action = Intent.ACTION_SEND
                        putExtra(Intent.EXTRA_TEXT, shareText)
                        type = "text/plain"
                    }
                    val shareIntent = Intent.createChooser(sendIntent, null)
                    context.startActivity(shareIntent)
                    onDismiss()
                }
            )
        )

        // Export menu group
        add(
            Material3MenuItemData(
                title = { Text(stringResource(R.string.export_playlist)) },
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.share),
                        contentDescription = null
                    )
                },
                onClick = { setShowExportDialog(true) }
            )
        )

        add(
            Material3MenuItemData(
                title = { Text(stringResource(R.string.delete)) },
                description = { Text(stringResource(R.string.delete_playlist_desc)) },
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.delete),
                        contentDescription = null
                    )
                },
                onClick = {
                    onDelete()
                    onDismiss()
                }
            )
        )
    }

    Material3MenuGroup(expressive = true, items = menuItems)

    if (showExportDialog) {
        ExportDialog(
            onDismiss = { setShowExportDialog(false) },
            onShare = { format ->
                coroutineScope.launch {
                    val result = when (format) {
                        "csv" -> PlaylistExporter.exportPlaylistAsCSV(localContext, playlist.playlist.name, songs)
                        "m3u" -> PlaylistExporter.exportPlaylistAsM3U(localContext, playlist.playlist.name, songs)
                        else -> Result.failure(IllegalArgumentException("Unknown format"))
                    }
                    result.onSuccess { file ->
                        val uri = getExportFileUri(localContext, file)
                        val mimeType = when (format) {
                            "csv" -> "text/csv"
                            "m3u" -> "audio/x-mpegurl"
                            else -> "*/*"
                        }
                        shareExportFile(localContext, uri, mimeType)
                    }.onFailure {
                        Toast.makeText(localContext, R.string.export_failed, Toast.LENGTH_SHORT).show()
                    }
                }
                onDismiss()
            },
            onSave = { format ->
                coroutineScope.launch {
                    val exportResult = when (format) {
                        "csv" -> PlaylistExporter.exportPlaylistAsCSV(localContext, playlist.playlist.name, songs)
                        "m3u" -> PlaylistExporter.exportPlaylistAsM3U(localContext, playlist.playlist.name, songs)
                        else -> Result.failure(IllegalArgumentException("Unknown format"))
                    }
                    exportResult.onSuccess { file ->
                        val mimeType = when (format) {
                            "csv" -> "text/csv"
                            "m3u" -> "audio/x-mpegurl"
                            else -> "application/octet-stream"
                        }
                        val saveResult = saveToPublicDocuments(localContext, file, mimeType)
                        saveResult.onSuccess {
                            Toast.makeText(localContext, R.string.export_success, Toast.LENGTH_SHORT).show()
                        }.onFailure {
                            Toast.makeText(localContext, R.string.export_failed, Toast.LENGTH_SHORT).show()
                        }
                    }.onFailure {
                        Toast.makeText(localContext, R.string.export_failed, Toast.LENGTH_SHORT).show()
                    }
                }
                onDismiss()
            }
        )
    }
}

/** Exporta canciones sueltas (listas automáticas) a CSV o M3U: compartir o guardar. */
@Composable
fun SongsExportDialog(
    name: String,
    songs: List<Song>,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current

    // Sin corrutina: el diálogo se cierra enseguida y podría cancelarla antes de escribir
    fun export(format: String, share: Boolean) {
        val playlistSongs = songs.mapIndexed { index, song ->
            PlaylistSong(
                map = PlaylistSongMap(songId = song.id, playlistId = "auto_playlist", position = index),
                song = song,
            )
        }
        val fileName = name.replace('/', '-')
        val mimeType = if (format == "csv") "text/csv" else "audio/x-mpegurl"
        val result = if (format == "csv") {
            PlaylistExporter.exportPlaylistAsCSV(context, fileName, playlistSongs)
        } else {
            PlaylistExporter.exportPlaylistAsM3U(context, fileName, playlistSongs)
        }
        result.onSuccess { file ->
            if (share) {
                shareExportFile(context, getExportFileUri(context, file), mimeType)
            } else {
                val saved = saveToPublicDocuments(context, file, mimeType).isSuccess
                val message = if (saved) R.string.export_success else R.string.export_failed
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }.onFailure {
            Toast.makeText(context, R.string.export_failed, Toast.LENGTH_SHORT).show()
        }
        onDismiss()
    }

    ExportDialog(
        onDismiss = onDismiss,
        onShare = { export(it, share = true) },
        onSave = { export(it, share = false) },
    )
}

private fun shareExportFile(
    context: Context,
    uri: Uri,
    mimeType: String
) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.export_playlist)))
}

@Composable
fun ExportDialog(
    onDismiss: () -> Unit,
    initialFormat: String = "csv",
    onShare: (format: String) -> Unit,
    onSave: (format: String) -> Unit
) {
    val (selected, setSelected) = remember { mutableStateOf(initialFormat) }

    DefaultDialog(
        onDismiss = onDismiss,
        title = { Text(stringResource(R.string.export_playlist)) },
        buttons = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(android.R.string.cancel))
            }
            TextButton(onClick = { onSave(selected) }) {
                Text(text = stringResource(R.string.export_option_save))
            }
            TextButton(onClick = { onShare(selected) }) {
                Text(text = stringResource(R.string.export_option_share))
            }
        },
        horizontalAlignment = Alignment.Start
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { setSelected("csv") }
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                RadioButton(selected = selected == "csv", onClick = null)
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(text = stringResource(R.string.export_as_csv))
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { setSelected("m3u") }
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                RadioButton(selected = selected == "m3u", onClick = null)
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(text = stringResource(R.string.export_as_m3u))
                }
            }
        }
    }
}
