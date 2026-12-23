package com.music.vivi.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.music.vivi.R
import com.music.vivi.constants.ShowCachedPlaylistKey
import com.music.vivi.constants.ShowDownloadedPlaylistKey
import com.music.vivi.constants.ShowLikedPlaylistKey
import com.music.vivi.constants.ShowTopPlaylistKey
import com.music.vivi.constants.TopSize
import com.music.vivi.utils.rememberPreference

private data class QuickAccess(@DrawableRes val icon: Int, val title: String, val route: String)

/** Tarjetas de la biblioteca para las listas automáticas. Cada una se puede ocultar en Ajustes. */
@Composable
fun LibraryQuickAccess(
    navController: NavController,
    modifier: Modifier = Modifier,
) {
    val showLiked by rememberPreference(ShowLikedPlaylistKey, true)
    val showDownloaded by rememberPreference(ShowDownloadedPlaylistKey, true)
    val showTop by rememberPreference(ShowTopPlaylistKey, true)
    val showCached by rememberPreference(ShowCachedPlaylistKey, true)
    val topSize by rememberPreference(TopSize, "50")

    val cards = listOfNotNull(
        QuickAccess(R.drawable.star_filled_liked, stringResource(R.string.liked), "auto_playlist/liked").takeIf { showLiked },
        QuickAccess(R.drawable.offline, stringResource(R.string.offline), "auto_playlist/downloaded").takeIf { showDownloaded },
        QuickAccess(R.drawable.trending_up, stringResource(R.string.my_top) + " $topSize", "top_playlist/$topSize").takeIf { showTop },
        QuickAccess(R.drawable.cached, stringResource(R.string.cached_playlist), "cache_playlist/cached").takeIf { showCached },
        QuickAccess(R.drawable.history, stringResource(R.string.history), "history"),
        QuickAccess(R.drawable.trending_up, stringResource(R.string.stats), "stats"),
    )
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        // De dos en dos; si queda una sola, ocupa todo el ancho.
        cards.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { card ->
                    Surface(
                        onClick = { navController.navigate(card.route) },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.weight(1f).height(96.dp),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(14.dp),
                        ) {
                            Icon(
                                painter = painterResource(card.icon),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp),
                            )
                            Text(
                                text = card.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
