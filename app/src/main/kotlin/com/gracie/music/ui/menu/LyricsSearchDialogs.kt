/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.ui.menu

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.gracie.music.R
import com.gracie.music.db.entities.LyricsEntity
import com.gracie.music.lyrics.LyricsKind
import com.gracie.music.lyrics.LyricsResult
import com.gracie.music.lyrics.lyricsKind
import com.gracie.music.lyrics.lyricsPreview
import com.gracie.music.models.MediaMetadata

@Composable
private fun SearchSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .imePadding(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            content = content,
        )
    }
}

/** Carátula y canción que se está buscando. */
@Composable
private fun SongHeader(song: MediaMetadata, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer),
        ) {
            // El icono se ve si la canción no tiene carátula o no carga
            Icon(painterResource(R.drawable.music_note), contentDescription = null)
            AsyncImage(
                model = song.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(64.dp),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp),
        ) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artists.joinToString { it.name },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onClose) {
            Icon(painterResource(R.drawable.close), contentDescription = stringResource(R.string.close))
        }
    }
}

@Composable
private fun SearchField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    label: String,
    icon: Int,
    onSearch: () -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        label = { Text(label) },
        leadingIcon = { Icon(painterResource(icon), contentDescription = null) },
        trailingIcon = {
            if (value.text.isNotEmpty()) {
                IconButton(onClick = { onValueChange(TextFieldValue()) }) {
                    Icon(painterResource(R.drawable.close), contentDescription = stringResource(R.string.clear))
                }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun LyricsSearchDialog(
    song: MediaMetadata,
    titleField: TextFieldValue,
    onTitleChange: (TextFieldValue) -> Unit,
    artistField: TextFieldValue,
    onArtistChange: (TextFieldValue) -> Unit,
    onDismiss: () -> Unit,
    onSearch: () -> Unit,
    onSearchOnline: () -> Unit,
) {
    SearchSheet(onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            SongHeader(song, onDismiss)
            SearchField(titleField, onTitleChange, stringResource(R.string.song_title), R.drawable.music_note, onSearch)
            SearchField(artistField, onArtistChange, stringResource(R.string.song_artists), R.drawable.person, onSearch)
            // Uno debajo del otro: así los textos no se cortan en pantallas estrechas
            Column {
                Button(onClick = onSearch, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.search))
                }
                TextButton(onClick = onSearchOnline, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.search_online))
                }
            }
        }
    }
}

private fun kindLabel(kind: LyricsKind) = when (kind) {
    LyricsKind.WORD -> R.string.lyrics_search_kind_word
    LyricsKind.LINE -> R.string.lyrics_search_kind_line
    LyricsKind.PLAIN -> R.string.lyrics_search_kind_plain
}

private class Found(val index: Int, val result: LyricsResult) {
    val kind = lyricsKind(result.lyrics)
    val preview = lyricsPreview(result.lyrics)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LyricsResultsDialog(
    song: MediaMetadata,
    results: List<LyricsResult>,
    isLoading: Boolean,
    current: LyricsEntity?,
    onDismiss: () -> Unit,
    onSearchAgain: () -> Unit,
    onEditSearch: () -> Unit,
    onUse: (LyricsResult) -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf<LyricsKind?>(null) }
    var expanded by rememberSaveable { mutableStateOf(-1) }
    val found = remember(results) { results.mapIndexed(::Found) }
    // Primero por palabra, luego por línea y al final solo texto (mismo orden que LyricsKind).
    // Dentro de cada tipo se respeta la prioridad de proveedores.
    val shown = found.filter { filter == null || it.kind == filter }.sortedBy { it.kind }

    SearchSheet(onDismiss) {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
        ) {
            item { SongHeader(song, onDismiss) }

            item {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (isLoading) {
                                stringResource(R.string.lyrics_search_still_searching)
                            } else {
                                pluralStringResource(R.plurals.lyrics_search_results, results.size, results.size)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        // Para cambiar el título o el artista, o buscar en línea
                        IconButton(onClick = onEditSearch) {
                            Icon(painterResource(R.drawable.edit), contentDescription = stringResource(R.string.lyrics_search_edit))
                        }
                        if (!isLoading) {
                            FilledTonalButton(
                                onClick = {
                                    expanded = -1
                                    onSearchAgain()
                                },
                            ) {
                                Icon(painterResource(R.drawable.refresh), contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.refetch))
                            }
                        }
                    }
                    if (isLoading) {
                        Spacer(Modifier.height(8.dp))
                        LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    (listOf<LyricsKind?>(null) + LyricsKind.entries).forEach { kind ->
                        val count = found.count { kind == null || it.kind == kind }
                        val name = stringResource(kind?.let(::kindLabel) ?: R.string.all)
                        FilterChip(
                            selected = filter == kind,
                            onClick = { filter = kind },
                            label = { Text("$name  $count") },
                        )
                    }
                }
            }

            items(shown, key = { it.index }) { entry ->
                ResultCard(
                    entry = entry,
                    inUse = current?.provider == entry.result.providerName && current?.lyrics == entry.result.lyrics,
                    expanded = expanded == entry.index,
                    onToggle = { expanded = if (expanded == entry.index) -1 else entry.index },
                    onUse = { onUse(entry.result) },
                )
            }

            if (!isLoading && shown.isEmpty()) {
                item {
                    Text(
                        text = stringResource(
                            if (results.isEmpty()) R.string.lyrics_not_found else R.string.lyrics_search_none_of_kind,
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultCard(
    entry: Found,
    inUse: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onUse: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val lines = remember(entry) { entry.preview.lines().size }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (inUse) colors.secondaryContainer else colors.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .clickable(onClick = onToggle)
                .animateContentSize()
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.result.providerName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(kindLabel(entry.kind)) + ", " +
                            pluralStringResource(R.plurals.lyrics_search_lines, lines, lines),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.primary,
                    )
                }
                Icon(
                    painter = painterResource(if (expanded) R.drawable.expand_less else R.drawable.expand_more),
                    contentDescription = stringResource(
                        if (expanded) R.string.lyrics_search_show_less else R.string.lyrics_search_show_more,
                    ),
                )
            }
            Text(
                text = entry.preview,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(vertical = 10.dp),
            )
            Button(
                onClick = onUse,
                enabled = !inUse,
                modifier = Modifier.align(Alignment.End),
            ) {
                Icon(painterResource(R.drawable.check), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(if (inUse) R.string.lyrics_search_in_use else R.string.lyrics_search_use))
            }
        }
    }
}
