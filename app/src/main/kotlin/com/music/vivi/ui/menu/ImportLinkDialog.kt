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
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var error by remember { mutableStateOf<Int?>(null) }
    var result by remember { mutableStateOf<PlaylistLinkImporter.Imported?>(null) }
    val running = job != null

    fun cancel() {
        job?.cancel()
        onDismiss()
    }

    fun start() {
        val url = PlaylistLinkImporter.extractLink(link)
        if (url == null) {
            error = R.string.import_link_invalid
            return
        }
        error = null
        progress = null
        job = scope.launch {
            try {
                result = PlaylistLinkImporter.importPlaylist(database, url) { done, total -> progress = done to total }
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
        // Tocar fuera no cancela una importación en curso.
        onDismissRequest = { if (!running) onDismiss() },
        title = { Text(stringResource(R.string.import_link_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val done = result
                if (done != null) {
                    Text(stringResource(R.string.import_link_done, done.added, done.total))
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
                        val current = progress
                        if (current == null) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(
                                progress = { current.first.toFloat() / current.second },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text("${current.first} / ${current.second}")
                        }
                    }
                    error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            val done = result
            if (done != null) {
                TextButton(onClick = {
                    onDismiss()
                    onOpenPlaylist(done.playlistId)
                }) { Text(stringResource(R.string.import_link_open)) }
            } else {
                TextButton(onClick = { start() }, enabled = !running && link.isNotBlank()) {
                    Text(stringResource(R.string.import_link_start))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { cancel() }) {
                Text(stringResource(if (result != null) R.string.import_link_close else R.string.cancel))
            }
        },
    )
}
