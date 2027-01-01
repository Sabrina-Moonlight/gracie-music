/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.extensions

import com.music.innertube.models.WatchEndpoint
import com.gracie.music.models.MediaMetadata
import com.gracie.music.models.PersistQueue
import com.gracie.music.models.QueueData
import com.gracie.music.models.QueueType
import com.gracie.music.playback.queues.ListQueue
import com.gracie.music.playback.queues.LocalAlbumRadio
import com.gracie.music.playback.queues.Queue
import com.gracie.music.playback.queues.YouTubeAlbumRadio
import com.gracie.music.playback.queues.YouTubePlaylistQueue
import com.gracie.music.playback.queues.YouTubeQueue

fun Queue.toPersistQueue(
    title: String?,
    items: List<MediaMetadata>,
    mediaItemIndex: Int,
    position: Long,
): PersistQueue {
    return when (this) {
        is ListQueue -> {
            // isRadio marks a restored/active radio that was flattened to ListQueue
            if (this.isRadio) {
                val seedId = items.getOrNull(mediaItemIndex)?.id
                    ?: items.firstOrNull()?.id
                PersistQueue(
                    title = title,
                    items = items,
                    mediaItemIndex = mediaItemIndex,
                    position = position,
                    queueType = QueueType.YOUTUBE,
                    queueData = QueueData.YouTubeData(
                        videoId = seedId,
                        playlistId = seedId?.let { "RDAMVM$it" },
                    ),
                )
            } else {
                PersistQueue(
                    title = title,
                    items = items,
                    mediaItemIndex = mediaItemIndex,
                    position = position,
                    queueType = QueueType.LIST,
                )
            }
        }
        is YouTubeQueue -> {
            PersistQueue(
                title = title,
                items = items,
                mediaItemIndex = mediaItemIndex,
                position = position,
                queueType = QueueType.YOUTUBE,
                queueData = QueueData.YouTubeData(
                    videoId = endpoint.videoId,
                    playlistId = endpoint.playlistId,
                    params = endpoint.params,
                    continuation = readPrivateContinuation(this),
                ),
            )
        }
        is YouTubePlaylistQueue -> {
            PersistQueue(
                title = title,
                items = items,
                mediaItemIndex = mediaItemIndex,
                position = position,
                queueType = QueueType.YOUTUBE_PLAYLIST,
                queueData = QueueData.YouTubePlaylistData(
                    playlistId = readPrivateString(this, "playlistId").orEmpty(),
                    continuation = readPrivateContinuation(this),
                ),
            )
        }
        is YouTubeAlbumRadio -> {
            PersistQueue(
                title = title,
                items = items,
                mediaItemIndex = mediaItemIndex,
                position = position,
                queueType = QueueType.YOUTUBE_ALBUM_RADIO,
                queueData = QueueData.YouTubeAlbumRadioData(
                    playlistId = readPrivateString(this, "playlistId").orEmpty(),
                    albumSongCount = readPrivateInt(this, "albumSongCount"),
                    continuation = readPrivateContinuation(this),
                    firstTimeLoaded = readPrivateBoolean(this, "firstTimeLoaded"),
                ),
            )
        }
        is LocalAlbumRadio -> {
            PersistQueue(
                title = title,
                items = items,
                mediaItemIndex = mediaItemIndex,
                position = position,
                queueType = QueueType.LOCAL_ALBUM_RADIO,
                queueData = QueueData.LocalAlbumRadioData(
                    albumId = readPrivateString(this, "playlistId")
                        ?: items.firstOrNull()?.album?.id.orEmpty(),
                    startIndex = mediaItemIndex,
                    playlistId = readPrivateString(this, "playlistId"),
                    continuation = readPrivateContinuation(this),
                    firstTimeLoaded = readPrivateBoolean(this, "firstTimeLoaded"),
                ),
            )
        }
        else -> PersistQueue(
            title = title,
            items = items,
            mediaItemIndex = mediaItemIndex,
            position = position,
            queueType = QueueType.LIST,
        )
    }
}

/**
 * Rebuilds a playable Queue from persisted data.
 * Playlist/list keep their songs as-is (no auto-radio).
 * Radio types keep the radio flag so chips/continuation can resume.
 */
fun PersistQueue.toQueue(): Queue {
    return when (queueType) {
        is QueueType.LIST -> ListQueue(
            title = title,
            items = items.map { it.toMediaItem() },
            startIndex = mediaItemIndex,
            position = position,
            isRadio = false,
        )
        is QueueType.YOUTUBE -> {
            val data = queueData as? QueueData.YouTubeData
            val videoId = data?.videoId ?: items.getOrNull(mediaItemIndex)?.id ?: items.firstOrNull()?.id
            val playlistId = data?.playlistId ?: videoId?.let { "RDAMVM$it" }
            if (videoId != null || playlistId != null) {
                YouTubeQueue(
                    endpoint = WatchEndpoint(
                        videoId = videoId,
                        playlistId = playlistId,
                        params = data?.params,
                    ),
                    preloadItem = items.getOrNull(mediaItemIndex),
                )
            } else {
                ListQueue(
                    title = title,
                    items = items.map { it.toMediaItem() },
                    startIndex = mediaItemIndex,
                    position = position,
                    isRadio = true,
                )
            }
        }
        is QueueType.YOUTUBE_PLAYLIST -> {
            // Keep the songs already on disk. Reconstructing SongItem from MediaMetadata
            // is lossy; ListQueue preserves title/order without turning into radio.
            ListQueue(
                title = title,
                items = items.map { it.toMediaItem() },
                startIndex = mediaItemIndex,
                position = position,
                isRadio = false,
            )
        }
        is QueueType.YOUTUBE_ALBUM_RADIO -> {
            // YouTubeAlbumRadio starts from zero: rebuilding it would append the album twice.
            ListQueue(
                title = title,
                items = items.map { it.toMediaItem() },
                startIndex = mediaItemIndex,
                position = position,
                isRadio = false,
            )
        }
        is QueueType.LOCAL_ALBUM_RADIO -> {
            // AlbumWithSongs is not serializable here; keep the loaded track list as ListQueue.
            ListQueue(
                title = title,
                items = items.map { it.toMediaItem() },
                startIndex = mediaItemIndex,
                position = position,
                isRadio = false,
            )
        }
    }
}

private fun readPrivateContinuation(instance: Any): String? =
    runCatching {
        val field = instance.javaClass.getDeclaredField("continuation")
        field.isAccessible = true
        field.get(instance) as? String
    }.getOrNull()

private fun readPrivateString(instance: Any, name: String): String? =
    runCatching {
        val field = instance.javaClass.getDeclaredField(name)
        field.isAccessible = true
        field.get(instance) as? String
    }.getOrNull()

private fun readPrivateInt(instance: Any, name: String): Int =
    runCatching {
        val field = instance.javaClass.getDeclaredField(name)
        field.isAccessible = true
        field.getInt(instance)
    }.getOrDefault(0)

private fun readPrivateBoolean(instance: Any, name: String): Boolean =
    runCatching {
        val field = instance.javaClass.getDeclaredField(name)
        field.isAccessible = true
        field.getBoolean(instance)
    }.getOrDefault(false)
