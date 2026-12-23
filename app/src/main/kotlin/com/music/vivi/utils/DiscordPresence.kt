package com.music.vivi.utils

import android.content.Context
import androidx.media3.common.Player
import com.music.vivi.R
import com.music.vivi.constants.DiscordAppIdKey
import com.music.vivi.constants.DiscordTokenKey
import com.music.vivi.constants.EnableDiscordRPCKey
import com.music.vivi.extensions.currentMetadata
import com.my.kizzy.rpc.KizzyRPC
import com.my.kizzy.rpc.RpcImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber

/** Muestra en Discord la canción que suena. */
class DiscordPresence(
    private val context: Context,
    private val scope: CoroutineScope,
    private val player: () -> Player,
) {
    private var rpc: KizzyRPC? = null
    private var rpcToken = ""
    private var job: Job? = null

    /** Espera un momento para no enviar varios cambios seguidos. */
    fun refresh() {
        job?.cancel()
        job = scope.launch {
            delay(1000)
            try {
                apply()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Discord presence failed")
            }
        }
    }

    fun destroy() {
        job?.cancel()
        disconnect()
    }

    private fun disconnect() {
        rpc?.closeRPC()
        rpc = null
    }

    private suspend fun apply() {
        val token = context.dataStore.get(DiscordTokenKey, "")
        if (token.isEmpty() || !context.dataStore.get(EnableDiscordRPCKey, false)) {
            disconnect()
            return
        }
        val current = player()
        val song = current.currentMetadata
        if (song == null || !current.isPlaying) {
            // Solo se borra si ya había conexión; no se conecta para no mostrar nada
            rpc?.takeIf { it.isRpcRunning() }?.close()
            return
        }
        if (token != rpcToken) disconnect()
        val client = rpc ?: KizzyRPC(
            token = token,
            device = android.os.Build.DEVICE,
            userAgent = SuperProperties.userAgent,
            superPropertiesBase64 = SuperProperties.superPropertiesBase64,
        ).also {
            rpc = it
            rpcToken = token
        }

        // Sin ID de aplicación propio Discord no admite carátula ni botón
        val appId = context.dataStore.get(DiscordAppIdKey, "").trim().ifEmpty { null }
        val url = "https://music.youtube.com/watch?v=${song.id}"
        val speed = current.playbackParameters.speed
        val now = System.currentTimeMillis()
        val position = current.currentPosition
        val duration = current.duration
        client.setActivity(
            name = context.getString(R.string.app_name).removeSuffix(" Debug"),
            details = song.title,
            state = song.artists.joinToString { it.name },
            largeImage = if (appId != null) song.thumbnailUrl?.let { RpcImage.ExternalImage(it) } else null,
            smallImage = null,
            largeText = song.album?.title,
            buttons = if (appId != null) listOf("YouTube Music" to url) else null,
            startTime = now - (position / speed).toLong(),
            endTime = if (duration > 0) now + ((duration - position) / speed).toLong() else null,
            applicationId = appId,
        )
    }
}
