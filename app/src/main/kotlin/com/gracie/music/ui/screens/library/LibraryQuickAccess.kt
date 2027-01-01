/**
 * Gracie Music
 * Accesos rápidos de la biblioteca: Me gusta, Descargadas, Mi top y En caché.
 * El diseño es el de Gracie Music.
 * Licensed under GPL-3.0 | See git history for contributors
 */
package com.gracie.music.ui.screens.library

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.gracie.music.R
import com.gracie.music.constants.ShowCachedPlaylistKey
import com.gracie.music.constants.ShowDownloadedPlaylistKey
import com.gracie.music.constants.ShowLikedPlaylistKey
import com.gracie.music.constants.ShowTopPlaylistKey
import com.gracie.music.constants.TopSize
import com.gracie.music.utils.rememberPreference
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/** true si Ajustes > Apariencia deja visible al menos una de las cuatro listas. */
@Composable
internal fun hasLibraryQuickAccess(): Boolean {
    val showLiked by rememberPreference(ShowLikedPlaylistKey, true)
    val showDownloaded by rememberPreference(ShowDownloadedPlaylistKey, true)
    val showTop by rememberPreference(ShowTopPlaylistKey, true)
    val showCached by rememberPreference(ShowCachedPlaylistKey, true)
    return showLiked || showDownloaded || showTop || showCached
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LibraryQuickAccess(
    navController: NavController,
    viewModel: LibraryQuickAccessViewModel = hiltViewModel(),
) {
    val showLiked by rememberPreference(ShowLikedPlaylistKey, true)
    val showDownloaded by rememberPreference(ShowDownloadedPlaylistKey, true)
    val showTop by rememberPreference(ShowTopPlaylistKey, true)
    val showCached by rememberPreference(ShowCachedPlaylistKey, true)
    val topSize by rememberPreference(TopSize, "50")

    val likedCount by viewModel.likedCount.collectAsState()
    val recentLikedThumbnails by viewModel.recentLikedThumbnails.collectAsState()
    val downloadedCount by viewModel.downloadedCount.collectAsState()
    val cachedCount by viewModel.cachedCount.collectAsState()
    val topFlow = remember(topSize) { viewModel.topCount(topSize.toIntOrNull() ?: 50) }
    val topCount by topFlow.collectAsState(initial = 0)

    val hasRightStack = showDownloaded || showTop
    val hasTopRow = showLiked || hasRightStack
    Column(
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        if (hasTopRow) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (showLiked) {
                    Column(
                        verticalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .weight(1f)
                            .height(122.dp)
                            .clip(
                                RoundedCornerShape(
                                    topStart = 24.dp,
                                    topEnd = if (!hasRightStack) 24.dp else 6.dp,
                                    bottomStart = if (!showCached) 24.dp else 6.dp,
                                    bottomEnd = if (!showCached && !hasRightStack) 24.dp else 6.dp
                                )
                            )
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { navController.navigate("auto_playlist/liked") }
                            .padding(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(MaterialShapes.Cookie9Sided.toShape())
                                    .background(MaterialTheme.colorScheme.secondaryContainer)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.favorite),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (recentLikedThumbnails.isNotEmpty()) {
                                var currentThumbIndex by remember { mutableIntStateOf(0) }
                                LaunchedEffect(recentLikedThumbnails) {
                                    currentThumbIndex = 0
                                    if (recentLikedThumbnails.size > 1) {
                                        while (isActive) {
                                            delay(3000L)
                                            currentThumbIndex = (currentThumbIndex + 1) % recentLikedThumbnails.size
                                        }
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                ) {
                                    Crossfade(
                                        targetState = recentLikedThumbnails[currentThumbIndex % recentLikedThumbnails.size],
                                        animationSpec = tween(900),
                                        label = "liked_thumb"
                                    ) { url ->
                                        AsyncImage(
                                            model = url,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.liked),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = pluralStringResource(R.plurals.n_song, likedCount, likedCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (hasRightStack) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (showDownloaded) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(
                                        when {
                                            showLiked && showTop -> 59.5.dp
                                            showLiked -> 122.dp
                                            else -> 64.dp
                                        }
                                    )
                                    .clip(
                                        RoundedCornerShape(
                                            topStart = if (!showLiked) 24.dp else 6.dp,
                                            topEnd = 24.dp,
                                            bottomStart = if (!showTop && !showCached && !showLiked) 24.dp else 6.dp,
                                            bottomEnd = if (!showTop && !showCached) 24.dp else 6.dp
                                        )
                                    )
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable { navController.navigate("auto_playlist/downloaded") }
                                    .padding(horizontal = 12.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(MaterialShapes.Cookie9Sided.toShape())
                                        .background(MaterialTheme.colorScheme.secondaryContainer)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.offline),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.offline),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = pluralStringResource(R.plurals.n_song, downloadedCount, downloadedCount),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (showTop) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(
                                        when {
                                            showLiked && showDownloaded -> 59.5.dp
                                            showLiked -> 122.dp
                                            else -> 64.dp
                                        }
                                    )
                                    .clip(
                                        RoundedCornerShape(
                                            topStart = if (!showLiked && !showDownloaded) 24.dp else 6.dp,
                                            topEnd = if (!showDownloaded) 24.dp else 6.dp,
                                            bottomStart = if (!showCached && !showLiked) 24.dp else 6.dp,
                                            bottomEnd = if (!showCached) 24.dp else 6.dp
                                        )
                                    )
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable { navController.navigate("top_playlist/$topSize") }
                                    .padding(horizontal = 12.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(MaterialShapes.Cookie9Sided.toShape())
                                        .background(MaterialTheme.colorScheme.secondaryContainer)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.trending_up),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.my_top) + " $topSize",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = pluralStringResource(R.plurals.n_song, topCount, topCount),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showCached) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(
                        RoundedCornerShape(
                            topStart = if (!hasTopRow) 24.dp else 6.dp,
                            topEnd = if (!hasTopRow) 24.dp else 6.dp,
                            bottomStart = 24.dp,
                            bottomEnd = 24.dp
                        )
                    )
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable { navController.navigate("cache_playlist/cached") }
                    .padding(horizontal = 12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(MaterialShapes.Cookie9Sided.toShape())
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.cached),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.cached_playlist),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = pluralStringResource(R.plurals.n_song, cachedCount, cachedCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
