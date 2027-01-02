/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.ui.menu

import com.gracie.music.lyrics.LyricsTranslationHelper
import com.gracie.music.constants.TranslateLyricsKey
import android.app.SearchManager
import android.content.Intent
import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.gracie.music.LocalDatabase
import com.gracie.music.R
import com.gracie.music.db.entities.LyricsEntity
import com.gracie.music.db.entities.SongEntity
import com.gracie.music.models.MediaMetadata
import com.gracie.music.ui.component.DefaultDialog
import com.gracie.music.ui.component.Material3MenuGroup
import com.gracie.music.ui.component.Material3MenuItemData
import com.gracie.music.ui.component.NewAction
import com.gracie.music.ui.component.NewActionGrid
import com.gracie.music.ui.component.TextFieldDialog
import com.gracie.music.viewmodels.LyricsMenuViewModel
import com.gracie.music.constants.DefaultLyricsOffsetMs
import com.gracie.music.constants.LyricsNoSyllableSongsKey
import com.gracie.music.constants.LyricsKeepControlsKey
import com.gracie.music.utils.rememberPreference
import androidx.compose.runtime.collectAsState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsMenu(
    lyricsProvider: () -> LyricsEntity?,
    songProvider: () -> SongEntity?,
    mediaMetadataProvider: () -> MediaMetadata,
    onDismiss: () -> Unit,
    onShowOffsetDialog: () -> Unit = {},
    viewModel: LyricsMenuViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    var keepControls by rememberPreference(LyricsKeepControlsKey, defaultValue = false)
    
    var showEditDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showEditDialog) {
        TextFieldDialog(
            onDismiss = { showEditDialog = false },
            icon = { Icon(painter = painterResource(R.drawable.edit), contentDescription = null) },
            title = { Text(text = mediaMetadataProvider().title) },
            initialTextFieldValue = TextFieldValue(lyricsProvider()?.lyrics.orEmpty()),
            singleLine = false,
            onDone = {
                database.query {
                    upsert(
                        LyricsEntity(
                            id = mediaMetadataProvider().id,
                            lyrics = it,
                            provider = "Manual", // escrita a mano: no se reemplaza sola
                        ),
                    )
                }
            },
        )
    }

    var showSearchDialog by rememberSaveable {
        mutableStateOf(false)
    }
    var showSearchResultDialog by rememberSaveable {
        mutableStateOf(false)
    }

    // Sube al ir directo a los resultados, para tomar la canción y el texto de ese momento
    var searchSession by rememberSaveable { mutableIntStateOf(0) }

    val searchMediaMetadata =
        remember(showSearchDialog, searchSession) {
            mediaMetadataProvider()
        }
    val (titleField, onTitleFieldChange) =
        rememberSaveable(showSearchDialog, searchSession, stateSaver = TextFieldValue.Saver) {
            mutableStateOf(
                TextFieldValue(
                    text = viewModel.rememberedQuery(mediaMetadataProvider().id)?.first
                        ?: mediaMetadataProvider().title,
                ),
            )
        }
    val (artistField, onArtistFieldChange) =
        rememberSaveable(showSearchDialog, searchSession, stateSaver = TextFieldValue.Saver) {
            mutableStateOf(
                TextFieldValue(
                    text = viewModel.rememberedQuery(mediaMetadataProvider().id)?.second
                        ?: mediaMetadataProvider().artists.joinToString { it.name },
                ),
            )
        }


    val startSearch = { song: MediaMetadata, title: String, artist: String ->
        // Se intenta aunque el indicador de red diga que no: puede equivocarse
        viewModel.search(
            song.id,
            title,
            artist,
            song.duration,
            song.album?.title
        )
        showSearchResultDialog = true
        // Aviso solo si ahora mismo no hay conexión (misma comprobación que usa la búsqueda)
        if (!viewModel.isOnlineNow()) {
            Toast.makeText(context, context.getString(R.string.error_no_internet), Toast.LENGTH_SHORT).show()
        }
    }

    if (showSearchDialog) {
        LyricsSearchDialog(
            song = searchMediaMetadata,
            titleField = titleField,
            onTitleChange = onTitleFieldChange,
            artistField = artistField,
            onArtistChange = onArtistFieldChange,
            onDismiss = { showSearchDialog = false },
            onSearch = {
                showSearchDialog = false
                startSearch(searchMediaMetadata, titleField.text, artistField.text)
            },
            onSearchOnline = {
                showSearchDialog = false
                onDismiss()
                try {
                    context.startActivity(
                        Intent(Intent.ACTION_WEB_SEARCH).apply {
                            putExtra(SearchManager.QUERY, "${artistField.text} ${titleField.text} lyrics")
                        },
                    )
                } catch (_: Exception) {
                }
            },
        )
    }

    if (showSearchResultDialog) {
        val results by viewModel.results.collectAsState()
        val isLoading by viewModel.isLoading.collectAsState()

        LyricsResultsDialog(
            song = searchMediaMetadata,
            results = results,
            isLoading = isLoading,
            current = lyricsProvider(),
            onDismiss = { showSearchResultDialog = false },
            onSearchAgain = {
                viewModel.searchAgain(
                    searchMediaMetadata.id,
                    titleField.text,
                    artistField.text,
                    searchMediaMetadata.duration,
                    searchMediaMetadata.album?.title
                )
                if (!viewModel.isOnlineNow()) {
                    Toast.makeText(context, context.getString(R.string.error_no_internet), Toast.LENGTH_SHORT).show()
                }
            },
            onEditSearch = {
                showSearchResultDialog = false
                showSearchDialog = true
            },
            onUse = { result ->
                onDismiss()
                viewModel.cancelSearch()
                database.query {
                    upsert(
                        LyricsEntity(
                            id = searchMediaMetadata.id,
                            lyrics = result.lyrics,
                            provider = result.providerName,
                        ),
                    )
                }
            },
        )
    }

    val translateLyricsEnabled by rememberPreference(TranslateLyricsKey, false)
    val hasTranslations by LyricsTranslationHelper.hasActiveTranslations.collectAsState()

    var showRomanizationDialog by rememberSaveable {
        mutableStateOf(false)
    }

    var showRomanization by rememberSaveable { mutableStateOf(false) }
    var isChecked by remember { mutableStateOf(songProvider()?.romanizeLyrics ?: true) }

    var lyricsOffset by rememberSaveable { mutableIntStateOf((songProvider()?.lyricsOffset ?: 0) + DefaultLyricsOffsetMs) }
    // El ajuste general de Ajustes se suma al de la canción: aquí se muestra el valor real
    val globalLyricsOffset by rememberPreference(com.gracie.music.constants.LyricsGlobalOffsetKey, 0, readInitialSync = true)

    // Sílaba por sílaba en esta canción: se apaga guardando su id en una lista de ajustes.
    var noSyllableSongs by rememberPreference(LyricsNoSyllableSongsKey, emptySet<String>())
    val syllablesOn = songProvider()?.id?.let { it !in noSyllableSongs } ?: true
    val setSyllablesOn = { on: Boolean ->
        songProvider()?.id?.let { id ->
            noSyllableSongs = if (on) noSyllableSongs - id else noSyllableSongs + id
        }
        Unit
    }

    // Sync isChecked with song changes
    LaunchedEffect(songProvider()) {
        isChecked = songProvider()?.romanizeLyrics ?: true
    }

    LaunchedEffect(songProvider()) {
        lyricsOffset = (songProvider()?.lyricsOffset ?: 0) + DefaultLyricsOffsetMs
    }

    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    LazyColumn(
        contentPadding = PaddingValues(
            start = 0.dp,
            top = 0.dp,
            end = 0.dp,
            bottom = 8.dp + WindowInsets.systemBars.asPaddingValues().calculateBottomPadding(),
        ),
    ) {
        item {
            NewActionGrid(
                actions = listOf(
                    NewAction(
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.edit),
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        text = stringResource(R.string.edit),
                        onClick = {
                            showEditDialog = true
                        }
                    ),
                    NewAction(
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.cached),
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        text = stringResource(R.string.refetch),
                        onClick = {
                            onDismiss()
                            viewModel.refetchLyrics(mediaMetadataProvider(), lyricsProvider())
                        }
                    ),
                    NewAction(
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.search),
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        text = stringResource(R.string.search),
                        onClick = {
                            val song = mediaMetadataProvider()
                            val query = viewModel.rememberedQuery(song.id)
                            if (query == null) {
                                showSearchDialog = true
                            } else {
                                // Ya se buscó en esta canción: directo a los resultados
                                searchSession++
                                startSearch(song, query.first, query.second)
                            }
                        }
                    )
                ),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 16.dp)
            )
        }

        item {
            Material3MenuGroup(
                expressive = true,
                items = buildList {
                    if (translateLyricsEnabled) {
                        add(
                            Material3MenuItemData(
                                title = {
                                    Text(
                                        stringResource(
                                            if (hasTranslations) R.string.ai_remove_translation
                                            else R.string.ai_translate_lyrics
                                        )
                                    )
                                },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.translate),
                                        contentDescription = null,
                                    )
                                },
                                onClick = {
                                    if (hasTranslations) {
                                        lyricsProvider()?.let { lyrics ->
                                            database.query {
                                                upsert(LyricsTranslationHelper.clearTranslations(lyrics))
                                            }
                                        }
                                        LyricsTranslationHelper.triggerClearTranslations()
                                    } else {
                                        LyricsTranslationHelper.triggerManualTranslation()
                                    }
                                    onDismiss()
                                }
                            )
                        )
                    }

                    add(
                        Material3MenuItemData(
                            title = { Text(stringResource(R.string.lyrics_offset)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.fast_forward),
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                onDismiss()
                                onShowOffsetDialog()
                            },
                            trailingContent = {
                                Text(
                                    text = (lyricsOffset + globalLyricsOffset).let { "${if (it >= 0) "+" else ""}${it}ms" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                    )
                    
                    add(
                        Material3MenuItemData(
                            title = { Text(text = stringResource(R.string.lyrics_keep_controls)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.lock),
                                    contentDescription = null,
                                )
                            },
                            onClick = { keepControls = !keepControls },
                            trailingContent = {
                                Switch(
                                    checked = keepControls,
                                    onCheckedChange = { keepControls = it },
                                    thumbContent = {
                                        Icon(
                                            painter = painterResource(
                                                id = if (keepControls) R.drawable.check else R.drawable.close
                                            ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize)
                                        )
                                    }
                                )
                            }
                        )
                    )

                    add(
                        Material3MenuItemData(
                            title = { Text(text = stringResource(R.string.romanize_current_track)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.language_korean_latin),
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                isChecked = !isChecked
                                songProvider()?.let { song ->
                                    database.query {
                                        upsert(song.copy(romanizeLyrics = isChecked))
                                    }
                                }
                            },
                            trailingContent = {
                                Switch(
                                    checked = isChecked,
                                    onCheckedChange = { newCheckedState ->
                                        isChecked = newCheckedState
                                        songProvider()?.let { song ->
                                            database.query {
                                                upsert(song.copy(romanizeLyrics = newCheckedState))
                                            }
                                        }
                                    },
                                    thumbContent = {
                                        Icon(
                                            painter = painterResource(
                                                id = if (isChecked) R.drawable.check else R.drawable.close
                                            ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize)
                                        )
                                    }
                                )
                            }
                        )
                    )

                    add(
                        Material3MenuItemData(
                            title = { Text(text = stringResource(R.string.lyrics_syllables_this_song)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.sync),
                                    contentDescription = null,
                                )
                            },
                            onClick = { setSyllablesOn(!syllablesOn) },
                            trailingContent = {
                                Switch(
                                    checked = syllablesOn,
                                    onCheckedChange = { setSyllablesOn(it) },
                                    thumbContent = {
                                        Icon(
                                            painter = painterResource(
                                                id = if (syllablesOn) R.drawable.check else R.drawable.close
                                            ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize)
                                        )
                                    }
                                )
                            }
                        )
                    )
                }
            )
        }
    }
    
    /* if (showRomanizationDialog) {
        var isChecked by remember { mutableStateOf(songProvider()?.romanizeLyrics ?: true) }

        // Sync with song changes
        LaunchedEffect(songProvider()) {
            isChecked = songProvider()?.romanizeLyrics ?: true
        }

        DefaultDialog(
            onDismiss = { showRomanizationDialog = false },
            title = { Text(stringResource(R.string.romanization)) }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        // Toggle isChecked when the row is clicked
                        isChecked = !isChecked
                        songProvider()?.let { song ->
                            database.query {
                                upsert(song.copy(romanizeLyrics = isChecked))
                            }
                        }
                    }
                    .padding(vertical = 8.dp, horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.romanize_current_track),
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = isChecked,
                    onCheckedChange = { newCheckedState ->
                        isChecked = newCheckedState
                        songProvider()?.let { song ->
                            database.query {
                                upsert(song.copy(romanizeLyrics = newCheckedState))
                            }
                        }
                    }
                )
            }
        }
    } */
}
