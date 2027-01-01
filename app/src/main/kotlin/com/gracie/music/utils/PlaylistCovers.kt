/**
 * Gracie Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.gracie.music.utils

import android.content.Context
import android.net.Uri
import com.gracie.music.db.MusicDatabase
import kotlinx.coroutines.flow.first
import java.io.File

/** Carátulas elegidas por el usuario: van en filesDir porque Android puede vaciar cacheDir. */
object PlaylistCovers {
    private const val DIR = "playlist_covers"
    private const val TEMP_PREFIX = "playlist_cover_crop_"

    /** Copia la imagen recortada a un sitio permanente. Devuelve su URI o null si falla. */
    fun save(context: Context, source: Uri, playlistId: String): String? = runCatching {
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val file = File(dir, "${playlistId}_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(source)!!.use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        Uri.fromFile(file).toString()
    }.onFailure { reportException(it) }.getOrNull()

    /** Borra una carátula guardada antes; ignora cualquier otra URL. */
    fun delete(context: Context, url: String?) {
        val path = url?.let { Uri.parse(it) }?.takeIf { it.scheme == "file" }?.path ?: return
        val file = File(path)
        if (file.parentFile == File(context.filesDir, DIR)) file.delete()
    }

    /** Pasa a sitio permanente las carátulas que versiones anteriores dejaron en la caché. */
    suspend fun rescueFromCache(context: Context, database: MusicDatabase) {
        val prefix = "content://${context.packageName}.FileProvider/"
        database.playlistsByCreateDateAsc().first().forEach { item ->
            val url = item.playlist.thumbnailUrl ?: return@forEach
            if (!url.startsWith(prefix)) return@forEach
            val name = Uri.parse(url).lastPathSegment ?: return@forEach
            if (!name.startsWith(TEMP_PREFIX)) return@forEach
            val cached = File(context.cacheDir, name)
            // Si el archivo ya no existe, se quita la referencia rota y vuelven las de las canciones
            val newUrl = if (cached.exists()) {
                save(context, Uri.fromFile(cached), item.playlist.id) ?: return@forEach
            } else {
                null
            }
            database.query { update(item.playlist.copy(thumbnailUrl = newUrl)) }
            cached.delete()
        }
    }
}
