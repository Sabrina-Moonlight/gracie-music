/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.size.Dimension
import com.gracie.music.ui.utils.isDataSaverEnabled

private val WidthHeightRegex = Regex("([=-])w(\\d+)-h(\\d+)")
private val SingleSizeRegex = Regex("=([sw])(\\d+)(?=-|$)")

private const val MAX_SIZE_WIFI = 1200
private const val MAX_SIZE_METERED = 800
private const val SLOW_NETWORK_KBPS = 1_500

/**
 * Pide la carátula a Google en un tamaño acorde a donde se va a dibujar, cuando la URL
 * guardada es más pequeña. Nunca baja la calidad que ya pedía la pantalla.
 * No actúa con el ahorro de datos activado ni con una red muy lenta.
 */
class ArtworkQualityInterceptor(private val context: Context) : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val url = request.data as? String
        if (url == null || isDataSaverEnabled ||
            !(url.contains("googleusercontent.com") || url.contains("ggpht.com"))
        ) {
            return chain.proceed()
        }

        // Sin tamaño fijo (tamaño original) se usa el máximo
        val viewSize = listOfNotNull(
            (chain.size.width as? Dimension.Pixels)?.px,
            (chain.size.height as? Dimension.Pixels)?.px,
        ).maxOrNull() ?: MAX_SIZE_WIFI

        // Primero se mira si hace falta ampliar, para no consultar la red en cada imagen
        if (enlarge(url, viewSize.coerceAtMost(MAX_SIZE_WIFI)) == null) return chain.proceed()

        val larger = enlarge(url, viewSize.coerceAtMost(maxSizeForNetwork()))
            ?: return chain.proceed()

        val result = chain.withRequest(request.newBuilder().data(larger).build()).proceed()
        // Sin internet puede estar guardada solo la pequeña
        return if (result is ErrorResult) chain.proceed() else result
    }

    /** URL con el lado mayor igual a [target], o null si ya es suficiente o no indica tamaño. */
    private fun enlarge(url: String, target: Int): String? {
        WidthHeightRegex.find(url)?.let { match ->
            val (separator, width, height) = match.destructured
            val w = width.toIntOrNull() ?: return null
            val h = height.toIntOrNull() ?: return null
            val longest = maxOf(w, h)
            if (longest <= 0 || longest >= target) return null
            return url.replaceRange(match.range, "${separator}w${w * target / longest}-h${h * target / longest}")
        }
        val match = SingleSizeRegex.find(url) ?: return null
        val (key, size) = match.destructured
        if ((size.toIntOrNull() ?: return null) >= target) return null
        return url.replaceRange(match.range, "=$key$target")
    }

    private fun maxSizeForNetwork(): Int {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return 0
        val speed = manager.getNetworkCapabilities(manager.activeNetwork)
            ?.takeIf { it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) }
            ?.linkDownstreamBandwidthKbps
            ?: return 0
        return when {
            speed in 1..SLOW_NETWORK_KBPS -> 0
            manager.isActiveNetworkMetered -> MAX_SIZE_METERED
            else -> MAX_SIZE_WIFI
        }
    }
}
