/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.lyrics

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class HttpText(val code: Int, val isSuccessful: Boolean, val body: String?)

/**
 * Descarga una respuesta como texto. Si la búsqueda se cancela (se acabó el tiempo o ya hay
 * letra), la llamada se corta de verdad: con `execute()` había que esperar a que terminara.
 */
internal suspend fun OkHttpClient.fetchText(request: Request): HttpText =
    suspendCancellableCoroutine { continuation ->
        val call = newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val text = response.use { HttpText(it.code, it.isSuccessful, it.body?.string()) }
                        continuation.resume(text)
                    } catch (e: Exception) {
                        continuation.resumeWithException(e)
                    }
                }
            },
        )
    }
