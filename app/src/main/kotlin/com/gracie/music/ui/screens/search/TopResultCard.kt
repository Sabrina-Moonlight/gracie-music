package com.gracie.music.ui.screens.search

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.models.YTItem
import com.gracie.music.R

/** Tarjeta grande para el resultado principal de la búsqueda. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TopResultCard(
    item: YTItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPlayEndpoint: (WatchEndpoint) -> Unit,
    modifier: Modifier = Modifier,
) {
    val subtitle = when (item) {
        is SongItem -> item.artists.joinToString { it.name }
        is AlbumItem -> item.artists?.joinToString { it.name }.orEmpty()
        is PlaylistItem -> item.author?.name.orEmpty()
        is ArtistItem -> ""
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(28.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = item.thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(96.dp)
                        .clip(if (item is ArtistItem) CircleShape else RoundedCornerShape(16.dp)),
                )
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle.isNotEmpty()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            val shuffle = when (item) {
                is ArtistItem -> item.shuffleEndpoint
                is PlaylistItem -> item.shuffleEndpoint
                else -> null
            }
            val radio = when (item) {
                is ArtistItem -> item.radioEndpoint
                is PlaylistItem -> item.radioEndpoint
                else -> null
            }
            if (item is SongItem || shuffle != null || radio != null) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (item is SongItem) {
                        TopResultButton(R.drawable.play, R.string.play, Modifier.weight(1f), false, onClick)
                    }
                    if (shuffle != null) {
                        TopResultButton(R.drawable.shuffle, R.string.shuffle, Modifier.weight(1f), false) {
                            onPlayEndpoint(shuffle)
                        }
                    }
                    if (radio != null) {
                        TopResultButton(R.drawable.radio, R.string.radio, Modifier.weight(1f), true) {
                            onPlayEndpoint(radio)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopResultButton(
    icon: Int,
    label: Int,
    modifier: Modifier,
    tonal: Boolean,
    onClick: () -> Unit,
) {
    val content: @Composable () -> Unit = {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (tonal) {
        FilledTonalButton(onClick = onClick, modifier = modifier) { content() }
    } else {
        Button(onClick = onClick, modifier = modifier) { content() }
    }
}
