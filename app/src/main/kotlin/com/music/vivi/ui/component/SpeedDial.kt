package com.music.vivi.ui.component

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.music.innertube.models.WatchEndpoint
import com.music.vivi.LocalDatabase
import com.music.vivi.LocalPlayerConnection
import com.music.vivi.R
import com.music.vivi.db.entities.Album
import com.music.vivi.db.entities.Artist
import com.music.vivi.db.entities.LocalItem
import com.music.vivi.db.entities.Song
import com.music.vivi.db.entities.SpeedDialItem
import com.music.vivi.extensions.toMediaItem
import com.music.vivi.playback.queues.ListQueue
import com.music.vivi.playback.queues.YouTubeQueue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class SpeedDialEntry(
    val type: String, // "SONG", "ALBUM", "ARTIST", "PLAYLIST" o "LOCAL_PLAYLIST", como en los menús
    val id: String,
    val title: String,
    val thumbnail: String?,
    val pinned: Boolean = false,
)

private fun SpeedDialItem.toSpeedDialEntry() =
    SpeedDialEntry(type, id, title, thumbnailUrl, pinned = true)

private fun LocalItem.toSpeedDialEntry(): SpeedDialEntry? = when (this) {
    is Song -> if (song.isLocal) null else SpeedDialEntry("SONG", id, title, thumbnailUrl)
    is Album -> SpeedDialEntry("ALBUM", id, title, thumbnailUrl)
    is Artist -> SpeedDialEntry("ARTIST", id, title, thumbnailUrl)
    else -> null
}

class SpeedDialState(
    val entries: List<SpeedDialEntry>,
    val togglePin: (SpeedDialEntry) -> Unit,
)

/** Primero lo anclado (desde aquí o desde los menús) y después se rellena con lo que más se escucha. */
@Composable
fun rememberSpeedDial(keepListening: List<LocalItem>?, quickPicks: List<Song>?): SpeedDialState {
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()
    val saved by remember(database) { database.speedDialDao.getAll() }.collectAsState(initial = emptyList())
    val entries = remember(saved, keepListening, quickPicks) {
        val pins = saved.map { it.toSpeedDialEntry() }
        val automatic = (keepListening.orEmpty() + quickPicks.orEmpty()).mapNotNull { it.toSpeedDialEntry() }
        (pins + automatic).distinctBy { it.id }.take(maxOf(pins.size, 27))
    }
    return SpeedDialState(entries) { entry ->
        scope.launch(Dispatchers.IO) {
            if (entry.pinned) {
                database.speedDialDao.delete(entry.id)
            } else {
                database.speedDialDao.insert(
                    SpeedDialItem(
                        id = entry.id,
                        title = entry.title,
                        thumbnailUrl = entry.thumbnail,
                        type = entry.type,
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SpeedDialGrid(
    state: SpeedDialState,
    navController: NavController,
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val pages = state.entries.chunked(9)
    val pagerState = rememberPagerState { pages.size }

    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(state = pagerState, verticalAlignment = Alignment.Top) { page ->
            val rows = pages.getOrNull(page).orEmpty().chunked(3)
            Column(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Con varias páginas todas miden lo mismo
                repeat(if (pages.size > 1) 3 else rows.size) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(3) { column ->
                            val entry = rows.getOrNull(row)?.getOrNull(column)
                            if (entry == null) {
                                Spacer(Modifier.weight(1f).aspectRatio(1f))
                            } else {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(if (entry.type == "ARTIST") CircleShape else RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .combinedClickable(
                                            onClick = {
                                                when (entry.type) {
                                                    "ALBUM" -> navController.navigate("album/${entry.id}")
                                                    "ARTIST" -> navController.navigate("artist/${entry.id}")
                                                    "PLAYLIST" -> navController.navigate("online_playlist/${entry.id}")
                                                    "LOCAL_PLAYLIST" -> navController.navigate("local_playlist/${entry.id}")
                                                    else -> scope.launch {
                                                        // Una canción del teléfono no se puede pedir a YouTube
                                                        val song = database.song(entry.id).first()
                                                        playerConnection.playQueue(
                                                            if (song?.song?.isLocal == true) {
                                                                ListQueue(items = listOf(song.toMediaItem()))
                                                            } else {
                                                                YouTubeQueue(WatchEndpoint(videoId = entry.id))
                                                            }
                                                        )
                                                    }
                                                }
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                state.togglePin(entry)
                                                val message = if (entry.pinned) {
                                                    R.string.speed_dial_unpinned
                                                } else {
                                                    R.string.speed_dial_pinned
                                                }
                                                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                            },
                                        ),
                                ) {
                                    AsyncImage(
                                        model = entry.thumbnail,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    0.5f to Color.Transparent,
                                                    1f to Color.Black.copy(alpha = 0.8f),
                                                )
                                            )
                                    )
                                    Text(
                                        text = entry.title,
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                    )
                                    if (entry.pinned) {
                                        Icon(
                                            painter = painterResource(R.drawable.pin),
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier
                                                .align(if (entry.type == "ARTIST") Alignment.TopCenter else Alignment.TopEnd)
                                                .padding(6.dp)
                                                .size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (pages.size > 1) {
            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(pages.size) { page ->
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (page == pagerState.currentPage) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            )
                    )
                }
            }
        }
    }
}
