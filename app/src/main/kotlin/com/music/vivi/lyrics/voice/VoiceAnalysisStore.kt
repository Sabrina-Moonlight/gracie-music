/**
 * vivimusic Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.music.vivi.lyrics.voice

import android.content.Context
import android.os.Process
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.util.concurrent.Executors
import kotlin.coroutines.cancellation.CancellationException

/** Lo que oyo el modelo en una cancion: palabras con su inicio (s) y el tamano del audio analizado. */
class VoiceAnalysis(val contentLength: Long, val words: List<TimedWord>)

/**
 * v10: analiza en segundo plano las canciones ya descargadas con el modelo de voz y guarda lo oido en
 * cacheDir/voice_align (un archivo por cancion). Todavia NO cambia las letras (eso es v11). Guarda las
 * palabras oidas, no el emparejamiento con la letra, para poder emparejar con la letra que haya despues.
 * Nunca baja nada de internet.
 */
object VoiceAnalysisStore {
    private const val DIR = "voice_align"
    private const val MAX_FILES = 80
    private const val MAGIC = "V1"

    private val dispatcher = Executors.newSingleThreadExecutor { r ->
        Thread(
            {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
                r.run()
            },
            "VoiceAnalysis",
        ).apply { isDaemon = true }
    }.asCoroutineDispatcher()

    private val mutex = Mutex()

    /** Si la libreria nativa no carga en este telefono, no se vuelve a intentar hasta reiniciar la app. */
    @Volatile
    private var broken = false

    private val _count = MutableStateFlow(0)

    /** Canciones con analisis guardado (para mostrar en Ajustes). */
    val count: StateFlow<Int> = _count

    private fun dir(context: Context): File = File(context.applicationContext.cacheDir, DIR)

    private fun safeName(mediaId: String): String =
        mediaId.map { if (it.isLetterOrDigit() || it == '-' || it == '_') it else '_' }
            .joinToString("")
            .take(64)

    private fun resultFile(context: Context, mediaId: String) = File(dir(context), safeName(mediaId) + ".json")

    private fun failFile(context: Context, mediaId: String) = File(dir(context), safeName(mediaId) + ".fail")

    fun refreshCount(context: Context) {
        _count.value = dir(context).listFiles { f -> f.name.endsWith(".json") }?.size ?: 0
    }

    /** El analisis guardado, solo si es de este mismo audio (mismo tamano). */
    fun read(context: Context, mediaId: String, contentLength: Long): VoiceAnalysis? {
        val file = resultFile(context, mediaId)
        if (!file.isFile) return null
        val analysis = try {
            decode(file.readText())
        } catch (e: Exception) {
            null
        }
        if (analysis == null || analysis.contentLength != contentLength) return null
        return analysis
    }

    /**
     * Deja listo el analisis de la cancion: si ya existe (o ya fallo con este audio) no hace nada; si no,
     * decodifica el audio, lo escucha y lo guarda. Devuelve true si hay analisis guardado al terminar.
     * Se puede cancelar; no deja archivos a medias.
     */
    suspend fun ensure(context: Context, mediaId: String, contentLength: Long): Boolean {
        val ctx = context.applicationContext
        if (broken || contentLength <= 0L || !VoiceModel.isReady(ctx)) return false
        return withContext(dispatcher) {
            mutex.withLock {
                if (read(ctx, mediaId, contentLength) != null) return@withLock true
                if (failedFor(ctx, mediaId, contentLength)) return@withLock false
                val started = System.nanoTime()
                try {
                    // Si la cancion no esta completa en cache, no es un fallo definitivo: se reintenta otro dia.
                    val samples = VoicePcmDecoder.decode(ctx, mediaId, contentLength) ?: return@withLock false
                    val words = VoiceListener.listen(ctx, samples)
                    write(ctx, mediaId, VoiceAnalysis(contentLength, words))
                    Timber.tag("VoiceAnalysis").d(
                        "%s: %d palabras en %d ms",
                        mediaId,
                        words.size,
                        (System.nanoTime() - started) / 1_000_000L,
                    )
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: UnsatisfiedLinkError) {
                    broken = true
                    Timber.tag("VoiceAnalysis").w(e, "libreria de voz no disponible")
                    false
                } catch (e: NoClassDefFoundError) {
                    broken = true
                    Timber.tag("VoiceAnalysis").w(e, "libreria de voz no disponible")
                    false
                } catch (e: Throwable) {
                    Timber.tag("VoiceAnalysis").w(e, "analisis fallido: %s", mediaId)
                    markFailed(ctx, mediaId, contentLength)
                    false
                }
            }
        }
    }

    /** Borra todos los analisis guardados (al borrar el modelo). */
    fun clear(context: Context) {
        dir(context).deleteRecursively()
        _count.value = 0
    }

    private fun failedFor(context: Context, mediaId: String, contentLength: Long): Boolean {
        val file = failFile(context, mediaId)
        if (!file.isFile) return false
        return try {
            file.readText().trim().toLongOrNull() == contentLength
        } catch (e: Exception) {
            false
        }
    }

    private fun markFailed(context: Context, mediaId: String, contentLength: Long) {
        try {
            val d = dir(context)
            d.mkdirs()
            failFile(context, mediaId).writeText(contentLength.toString())
            prune(d)
        } catch (e: Exception) {
            // Sin marca, solo se reintenta: no es grave.
        }
    }

    private fun write(context: Context, mediaId: String, analysis: VoiceAnalysis) {
        val d = dir(context)
        d.mkdirs()
        val target = resultFile(context, mediaId)
        val tmp = File(d, target.name + ".tmp")
        tmp.writeText(encode(analysis))
        if (!tmp.renameTo(target)) {
            tmp.delete()
            throw java.io.IOException("no se pudo guardar el analisis")
        }
        failFile(context, mediaId).delete()
        prune(d)
        refreshCount(context)
    }

    private fun prune(dir: File) {
        val files = dir.listFiles() ?: return
        if (files.size <= MAX_FILES) return
        files.sortedBy { it.lastModified() }.take(files.size - MAX_FILES).forEach { it.delete() }
    }

    /** Formato: "V1<TAB>tamano<TAB>n" y luego n lineas "inicio<TAB>palabra". */
    internal fun encode(analysis: VoiceAnalysis): String {
        val sb = StringBuilder()
        sb.append(MAGIC).append('\t').append(analysis.contentLength).append('\t').append(analysis.words.size).append('\n')
        for (w in analysis.words) {
            val text = w.text.map { if (it.isWhitespace()) ' ' else it }.joinToString("").trim()
            if (text.isEmpty()) continue
            sb.append(w.start).append('\t').append(text).append('\n')
        }
        return sb.toString()
    }

    /** Lee lo escrito por [encode]; null si el archivo esta cortado o no es de este formato. */
    internal fun decode(text: String): VoiceAnalysis? {
        val lines = text.split('\n')
        val header = lines.firstOrNull()?.split('\t') ?: return null
        if (header.size != 3 || header[0] != MAGIC) return null
        val length = header[1].toLongOrNull() ?: return null
        val declared = header[2].toIntOrNull() ?: return null
        val words = ArrayList<TimedWord>()
        for (i in 1 until lines.size) {
            val line = lines[i]
            if (line.isEmpty()) continue
            val tab = line.indexOf('\t')
            if (tab <= 0) return null
            val start = line.substring(0, tab).toDoubleOrNull() ?: return null
            words += TimedWord(line.substring(tab + 1), start)
        }
        // Menos palabras que las declaradas solo si alguna quedo vacia al guardar; mas, nunca.
        if (words.size > declared) return null
        if (declared > 0 && words.isEmpty()) return null
        return VoiceAnalysis(length, words)
    }
}
