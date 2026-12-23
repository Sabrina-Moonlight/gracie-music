package com.music.vivi.ui.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.music.vivi.LocalDatabase
import com.music.vivi.R
import com.music.vivi.utils.PlaylistLinkImporter
import com.music.vivi.utils.reportException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun ImportLinkDialog(
    onDismiss: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
) {
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<Int?>(null) }
    var resultPlaylistId by remember { mutableStateOf<String?>(null) }
    var resultAdded by remember { mutableStateOf(0) }
    var resultTotal by remember { mutableStateOf(0) }
    val running = job != null

    fun cancel() {
        job?.cancel()
        onDismiss()
    }

    fun start() {
        val trimmed = link.trim()
        if (trimmed.isEmpty()) {
            error = R.string.import_link_invalid
            return
        }
        error = null
        progress = null
        resultPlaylistId = null
        job = scope.launch {
            try {
                val preview = PlaylistLinkImporter.fetchFromUrl(trimmed).getOrElse { e ->
                    reportException(e)
                    error = R.string.import_link_invalid
                    return@launch
                }
                resultTotal = preview.songs.size
                val playlistId = PlaylistLinkImporter.importPreview(database, preview) { percent ->
                    progress = percent
                }
                resultPlaylistId = playlistId
                resultAdded = preview.songs.size
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reportException(e)
                error = R.string.import_link_failed
            } finally {
                job = null
            }
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (!running) onDismiss()
        },
        title = { Text(stringResource(R.string.import_link_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val doneId = resultPlaylistId
                if (doneId != null) {
                    Text(stringResource(R.string.import_link_done, resultAdded, resultTotal))
                } else {
                    OutlinedTextField(
                        value = link,
                        onValueChange = {
                            link = it
                            error = null
                        },
                        enabled = !running,
                        singleLine = true,
                        label = { Text(stringResource(R.string.import_link_hint)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (running) {
                        val p = progress
                        if (p == null) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(
                                progress = { p.coerceIn(0, 100) / 100f },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text("$p%")
                        }
                    }
                    error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            val doneId = resultPlaylistId
            if (doneId != null) {
                TextButton(onClick = {
                    onDismiss()
                    onOpenPlaylist(doneId)
                }) { Text(stringResource(R.string.import_link_open)) }
            } else {
                TextButton(onClick = { start() }, enabled = !running && link.isNotBlank()) {
                    Text(stringResource(R.string.import_link_start))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { cancel() }) {
                Text(stringResource(if (resultPlaylistId != null) R.string.import_link_close else R.string.cancel))
            }
        },
    )
}
