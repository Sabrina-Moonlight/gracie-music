/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.playback.queues

import androidx.media3.common.MediaItem
import com.gracie.music.extensions.metadata
import com.gracie.music.models.MediaMetadata

class ListQueue(
    val title: String? = null,
    val items: List<MediaItem>,
    val startIndex: Int = 0,
    val position: Long = 0L,
    val isRadio: Boolean = false,
) : Queue {
    override val preloadItem: MediaMetadata?
        get() = items.getOrNull(startIndex)?.metadata

    override suspend fun getInitialStatus() = Queue.Status(title, items, startIndex, position)

    override fun hasNextPage(): Boolean = false

    override suspend fun nextPage() = throw UnsupportedOperationException()
}
