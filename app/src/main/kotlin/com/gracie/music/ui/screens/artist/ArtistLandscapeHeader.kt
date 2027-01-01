/**
 * Gracie Music
 * Cabecera de artista en horizontal: datos a la izquierda y canciones a la derecha.
 * Licensed under GPL-3.0 | See git history for contributors
 */
package com.gracie.music.ui.screens.artist

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.pages.ArtistPage
import com.music.innertube.pages.ArtistSection
import com.gracie.music.LocalDatabase
import com.gracie.music.LocalPlayerConnection
import com.gracie.music.R
import com.gracie.music.artistvideo.AppleMusicArtistBackgroundProvider
import com.gracie.music.artistvideo.ArtistVideo
import com.gracie.music.constants.CanvasLoadOnlyWifiKey
import com.gracie.music.constants.ShowArtistBackgroundVideoKey
import com.gracie.music.constants.ShowArtistDescriptionKey
import com.gracie.music.constants.ShowArtistSubscriberCountKey
import com.gracie.music.constants.ShowMonthlyListenersKey
import com.gracie.music.db.entities.Artist
import com.gracie.music.db.entities.ArtistEntity
import com.gracie.music.db.entities.Song
import com.gracie.music.extensions.toMediaItem
import com.gracie.music.models.toMediaMetadata
import com.gracie.music.playback.queues.ListQueue
import com.gracie.music.playback.queues.YouTubeQueue
import com.gracie.music.ui.component.ExpandableText
import com.gracie.music.ui.component.IconButton
import com.gracie.music.ui.component.LinkSegment
import com.gracie.music.ui.component.LocalMenuState
import com.gracie.music.ui.component.NavigationTitle
import com.gracie.music.ui.component.SongListItem
import com.gracie.music.ui.component.YouTubeListItem
import com.gracie.music.ui.menu.SongMenu
import com.gracie.music.ui.menu.YouTubeSongMenu
import com.gracie.music.ui.player.rememberIsListenTogetherGuest
import com.gracie.music.ui.utils.resize
import com.gracie.music.utils.isWifiConnected
import com.gracie.music.utils.listItemShape
import com.gracie.music.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ArtistLandscapeHeader(
    navController: NavController,
    artistId: String,
    artistPage: ArtistPage?,
    libraryArtist: Artist?,
    librarySongs: List<Song>,
    songSection: ArtistSection?,
    showLocal: Boolean,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val isGuest = rememberIsListenTogetherGuest()
    val showDescription by rememberPreference(ShowArtistDescriptionKey, true)
    val showSubscribers by rememberPreference(ShowArtistSubscriberCountKey, true)
    val showListeners by rememberPreference(ShowMonthlyListenersKey, true)
    val showVideo by rememberPreference(ShowArtistBackgroundVideoKey, true)
    val videoWifiOnly by rememberPreference(CanvasLoadOnlyWifiKey, false)
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()

    val thumbnail = artistPage?.artist?.thumbnail ?: libraryArtist?.artist?.thumbnailUrl
    val artistName = artistPage?.artist?.title ?: libraryArtist?.artist?.name

    var videoUrl by remember(artistName) { mutableStateOf<String?>(null) }
    LaunchedEffect(artistName, showVideo, videoWifiOnly) {
        if (artistName != null && showVideo && (!videoWifiOnly || isWifiConnected(context))) {
            videoUrl = withContext(Dispatchers.IO) {
                AppleMusicArtistBackgroundProvider.getByArtistName(artistName)
            }
        }
    }

    Row(modifier = Modifier.fillMaxWidth()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .weight(0.45f)
                .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 16.dp),
        ) {
            val video = videoUrl
            if (thumbnail != null || video != null) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 200.dp)
                        .fillMaxWidth(0.75f)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(8.dp)),
                ) {
                    if (thumbnail != null) {
                        AsyncImage(
                            model = thumbnail.resize(1200, 1200),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (video != null && showVideo) {
                        ArtistVideo(
                            videoUrl = video,
                            modifier = Modifier.fillMaxSize(),
                            isPlaying = lifecycleState.isAtLeast(Lifecycle.State.STARTED),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            Text(
                text = artistName ?: "Unknown",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth().basicMarquee(),
            )
            Spacer(Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                artistPage?.subscriberCountText?.takeIf { showSubscribers }?.let {
                    InfoChip(R.drawable.artist_screen, "${it.substringBefore(' ')} ${stringResource(R.string.subscribers)}")
                }
                artistPage?.monthlyListenerCount?.takeIf { showListeners }?.let {
                    InfoChip(R.drawable.graphic_eq, "${it.substringBefore(' ')} ${stringResource(R.string.monthly_listeners)}")
                }
            }
            Spacer(Modifier.height(14.dp))

            // Botones apilados: la columna es estrecha y en fila se cortarían los textos
            val subscribed = libraryArtist?.artist?.bookmarkedAt != null
            Column(
                verticalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ToggleButton(
                    checked = subscribed,
                    onCheckedChange = {
                        database.transaction {
                            val artist = libraryArtist?.artist
                            if (artist != null) {
                                update(artist.toggleLike())
                            } else {
                                artistPage?.artist?.let {
                                    insert(
                                        ArtistEntity(
                                            id = it.id,
                                            name = it.title,
                                            channelId = it.channelId,
                                            thumbnailUrl = it.thumbnail,
                                        ).toggleLike()
                                    )
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ButtonContent(
                        icon = if (subscribed) R.drawable.subscribed else R.drawable.subscribe,
                        text = stringResource(if (subscribed) R.string.subscribed else R.string.subscribe),
                    )
                }

                // El invitado de Escuchar juntos no puede cambiar lo que suena
                if (!isGuest) {
                    if (!showLocal) {
                        artistPage?.artist?.radioEndpoint?.let { endpoint ->
                            ToggleButton(
                                checked = false,
                                onCheckedChange = { playerConnection.playQueue(YouTubeQueue(endpoint)) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                ButtonContent(R.drawable.radio, stringResource(R.string.radio))
                            }
                        }
                        artistPage?.artist?.shuffleEndpoint?.let { endpoint ->
                            ToggleButton(
                                checked = false,
                                onCheckedChange = { playerConnection.playQueue(YouTubeQueue(endpoint)) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                ButtonContent(R.drawable.shuffle, stringResource(R.string.shuffle))
                            }
                        }
                    } else if (librarySongs.isNotEmpty()) {
                        ToggleButton(
                            checked = false,
                            onCheckedChange = {
                                playerConnection.playQueue(
                                    ListQueue(
                                        title = artistName,
                                        items = librarySongs.shuffled().map { it.toMediaItem() },
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            ButtonContent(R.drawable.shuffle, stringResource(R.string.shuffle))
                        }
                    }
                }
            }

            if (!showLocal && showDescription && artistPage != null) {
                val description = artistPage.description
                val runs = artistPage.descriptionRuns
                if (!description.isNullOrEmpty() || !runs.isNullOrEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.about_artist),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                        ExpandableText(
                            text = description.orEmpty(),
                            runs = runs?.map {
                                LinkSegment(text = it.text, url = it.navigationEndpoint?.urlEndpoint?.url)
                            },
                            collapsedMaxLines = 3,
                        )
                    }
                }
            }
        }

        Column(modifier = Modifier.weight(0.55f)) {
            if (showLocal) {
                if (librarySongs.isNotEmpty()) {
                    NavigationTitle(
                        title = stringResource(R.string.songs),
                        onClick = { navController.navigate("artist/$artistId/songs") },
                    )
                    librarySongs.forEachIndexed { index, song ->
                        val showMenu = {
                            menuState.show {
                                SongMenu(originalSong = song, navController = navController, onDismiss = menuState::dismiss)
                            }
                        }
                        SongListItem(
                            song = song,
                            showInLibraryIcon = true,
                            isActive = song.id == mediaMetadata?.id,
                            isPlaying = isPlaying,
                            shape = listItemShape(index, librarySongs.size),
                            trailingContent = {
                                IconButton(onClick = showMenu, onLongClick = {}) {
                                    Icon(painterResource(R.drawable.more_vert), contentDescription = null)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().combinedClickable(
                                onClick = {
                                    if (song.id == mediaMetadata?.id) {
                                        playerConnection.togglePlayPause()
                                    } else {
                                        playerConnection.playQueue(
                                            ListQueue(
                                                title = artistName,
                                                items = librarySongs.map { it.toMediaItem() },
                                                startIndex = index,
                                            )
                                        )
                                    }
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    showMenu()
                                },
                            ),
                        )
                    }
                }
            } else if (songSection != null) {
                NavigationTitle(
                    title = songSection.title,
                    onClick = songSection.moreEndpoint?.let {
                        { navController.navigate("artist/$artistId/items?browseId=${it.browseId}?params=${it.params}") }
                    },
                )
                val songs = songSection.items.filterIsInstance<SongItem>().distinctBy { it.id }
                songs.forEachIndexed { index, song ->
                    val showMenu = {
                        menuState.show {
                            YouTubeSongMenu(song = song, navController = navController, onDismiss = menuState::dismiss)
                        }
                    }
                    YouTubeListItem(
                        item = song,
                        isActive = mediaMetadata?.id == song.id,
                        isPlaying = isPlaying,
                        shape = listItemShape(index, songs.size),
                        trailingContent = {
                            IconButton(onClick = showMenu, onLongClick = {}) {
                                Icon(painterResource(R.drawable.more_vert), contentDescription = null)
                            }
                        },
                        modifier = Modifier.combinedClickable(
                            onClick = {
                                if (song.id == mediaMetadata?.id) {
                                    playerConnection.togglePlayPause()
                                } else {
                                    playerConnection.playQueue(
                                        YouTubeQueue(WatchEndpoint(videoId = song.id), song.toMediaMetadata())
                                    )
                                }
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showMenu()
                            },
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoChip(icon: Int, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ButtonContent(icon: Int, text: String) {
    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.size(8.dp))
    Text(text = text, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
