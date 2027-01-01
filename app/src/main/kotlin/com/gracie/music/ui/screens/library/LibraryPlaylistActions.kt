/**
 * Gracie Music
 * Botón de la biblioteca para crear una lista o importarla desde un enlace (diseño de Gracie Music).
 * Licensed under GPL-3.0 | See git history for contributors
 */
package com.gracie.music.ui.screens.library

import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.gracie.music.LocalPlayerAwareWindowInsets
import com.gracie.music.R
import com.gracie.music.ui.component.CreatePlaylistDialog
import com.gracie.music.viewmodels.PlaylistImportViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BoxScope.LibraryPlaylistActions(navController: NavController) {
    val context = LocalContext.current
    val viewModel: PlaylistImportViewModel = hiltViewModel(context as ComponentActivity)
    var expanded by rememberSaveable { mutableStateOf(false) }
    var showCreate by rememberSaveable { mutableStateOf(false) }
    var showImport by rememberSaveable { mutableStateOf(false) }

    val result = viewModel.result
    LaunchedEffect(result) {
        if (result == null) return@LaunchedEffect
        Toast.makeText(
            context,
            context.getString(R.string.playlist_link_imported, result.added, result.total),
            Toast.LENGTH_LONG,
        ).show()
        val openIt = showImport
        showImport = false
        viewModel.consumeResult()
        if (openIt) navController.navigate("local_playlist/${result.playlistId}")
    }

    if (showCreate) {
        CreatePlaylistDialog(
            onDismiss = { showCreate = false },
            onPlaylistCreated = { playlistId ->
                showCreate = false
                navController.navigate("local_playlist/$playlistId")
            },
        )
    }

    if (showImport) {
        ModalBottomSheet(
            onDismissRequest = { showImport = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            ) {
                Text(
                    text = stringResource(R.string.import_playlist),
                    style = MaterialTheme.typography.titleLarge,
                )
                OutlinedTextField(
                    value = viewModel.url,
                    onValueChange = viewModel::onUrlChange,
                    enabled = !viewModel.isImporting,
                    isError = viewModel.hasError,
                    singleLine = true,
                    leadingIcon = { Icon(painterResource(R.drawable.link), contentDescription = null) },
                    placeholder = { Text(stringResource(R.string.playlist_link_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                when {
                    viewModel.isImporting -> {
                        Text("${viewModel.progress}%")
                        LinearProgressIndicator(
                            progress = { viewModel.progress / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    viewModel.isLoading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    viewModel.hasError -> Text(
                        text = stringResource(R.string.playlist_link_error),
                        color = MaterialTheme.colorScheme.error,
                    )
                    else -> viewModel.preview?.let { preview ->
                        Text(
                            text = "${preview.title} (${preview.songs.size})",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.playlist_link_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = viewModel::startImport,
                        enabled = viewModel.preview != null && !viewModel.isImporting,
                    ) {
                        Text(stringResource(R.string.import_action))
                    }
                }
            }
        }
    }

    FloatingActionButtonMenu(
        expanded = expanded,
        button = {
            ToggleFloatingActionButton(
                checked = expanded,
                onCheckedChange = { expanded = it },
            ) {
                Icon(
                    painter = painterResource(if (expanded) R.drawable.close else R.drawable.add),
                    contentDescription = stringResource(R.string.create_playlist),
                    tint = if (expanded) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    },
                )
            }
        },
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current
                    .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
            ),
    ) {
        FloatingActionButtonMenuItem(
            onClick = {
                expanded = false
                showCreate = true
            },
            icon = { Icon(painterResource(R.drawable.playlist_add), contentDescription = null) },
            text = { Text(stringResource(R.string.create_playlist)) },
        )
        FloatingActionButtonMenuItem(
            onClick = {
                expanded = false
                showImport = true
            },
            icon = { Icon(painterResource(R.drawable.link), contentDescription = null) },
            text = { Text(stringResource(R.string.import_playlist)) },
        )
    }
}
