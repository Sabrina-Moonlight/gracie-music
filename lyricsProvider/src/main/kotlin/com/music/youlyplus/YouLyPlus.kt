package com.music.youlyplus

import com.music.youlyplus.models.LyricLine
import com.music.youlyplus.models.LyricsResponse
import com.music.youlyplus.models.Syllable
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

/**
 * Cliente de LyricsPlus (el servidor que usa la extensión YouLyPlus).
 * Pregunta a varios servidores a la vez y se queda con el primero que responde bien.
 */
object YouLyPlus {

    private val SERVERS = listOf(
        "https://lyricsplus.prjktla.my.id",
        "https://lyricsplus.atomix.one",
        "https://lyricsplus.binimum.org",
        "https://lyricsplus.prjktla.workers.dev",
        "https://lyricsplus-seven.vercel.app",
        "https://lyrics-plus-backend.vercel.app",
    )

    /** Fuentes en orden de preferencia (Apple primero: letra limpia). */
    private const val SOURCES = "apple,lyricsplus,spotify"

    private val lastGoodServer = AtomicReference<String?>(null)

    private fun serversInOrder(): List<String> {
        val good = lastGoodServer.get() ?: return SERVERS
        return listOf(good) + SERVERS.filterNot { it == good }
    }

    private val client by lazy {
        HttpClient(OkHttp) {
            install(HttpTimeout) {
                connectTimeoutMillis = 3_000
                requestTimeoutMillis = 5_000
            }
            install(ContentNegotiation) {
                json(Json { isLenient = true; ignoreUnknownKeys = true })
            }
            expectSuccess = true
        }
    }

    private class Query(
        val title: String,
        val artist: String,
        val duration: Int,
        val album: String?,
        val id: String?,
        val isrc: String?,
    )

    /** Primera letra válida de cualquier servidor. */
    suspend fun getLyrics(
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
        id: String? = null,
        isrc: String? = null,
    ): Result<String> = runCatching {
        val query = Query(title, artist, duration, album, id, isrc)
        val answers = Channel<Pair<String, String?>>(Channel.UNLIMITED)
        val found = coroutineScope<String?> {
            val jobs = serversInOrder().map { server ->
                launch(Dispatchers.IO) { answers.send(server to ask(server, query)) }
            }
            repeat(jobs.size) {
                val (server, lrc) = answers.receive()
                // Una letra con todos los tiempos en 00:00 no sirve: se sigue con los demás servidores.
                if (!lrc.isNullOrBlank() && lrc.hasRealTiming()) {
                    lastGoodServer.set(server)
                    jobs.forEach { it.cancel() }
                    return@coroutineScope lrc
                }
            }
            null
        }
        found ?: throw IllegalStateException("YouLyPlus: ningún servidor tiene esta letra sincronizada")
    }

    /** Entrega cada letra distinta según va llegando de los servidores. */
    suspend fun getAllLyrics(
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
        id: String? = null,
        isrc: String? = null,
        callback: (String) -> Unit,
    ) {
        val query = Query(title, artist, duration, album, id, isrc)
        val answers = Channel<String?>(Channel.UNLIMITED)
        val seen = HashSet<String>()
        coroutineScope {
            val servers = serversInOrder()
            servers.forEach { server ->
                launch(Dispatchers.IO) { answers.send(ask(server, query)) }
            }
            repeat(servers.size) {
                val lrc = answers.receive()
                if (!lrc.isNullOrBlank() && seen.add(lrc)) callback(lrc)
            }
        }
    }

    /** Pide la letra a un servidor (con las fuentes preferidas; si no las acepta, sin ellas). */
    private suspend fun ask(server: String, q: Query): String? = coroutineScope {
        // Las dos peticiones (con y sin fuentes preferidas) salen a la vez: antes la segunda
        // esperaba a que la primera fallara y el límite de tiempo la cortaba antes de empezar.
        val preferred = async(Dispatchers.IO) { request(server, q, SOURCES) }
        val plain = async(Dispatchers.IO) { request(server, q, null) }
        // La preferida tiene ventaja un rato; si tarda, no se pierde la otra: antes se esperaba
        // hasta 5 s por ella y la app cortaba (4,8 s) aunque la otra ya hubiera llegado.
        // "" = respondió sin letra; null = todavía no responde.
        val inTime = withTimeoutOrNull(PREFERRED_PRIORITY_MS) { preferred.await()?.toLrc().orEmpty() }
        if (inTime != null && inTime.hasRealTiming()) {
            plain.cancel()
            return@coroutineScope inTime
        }
        val second = plain.await()?.toLrc()
        if (second != null && second.hasRealTiming()) {
            preferred.cancel()
            second
        } else {
            val first = preferred.await()?.toLrc()
            if (first != null && first.hasRealTiming()) first else first ?: second
        }
    }

    // Cuánto se espera a la petición con fuentes preferidas antes de aceptar la otra.
    private const val PREFERRED_PRIORITY_MS = 2_500L

    /** True si los tiempos de línea sirven: varios distintos, no casi todos en 00:00. */
    private fun String.hasRealTiming(): Boolean {
        val starts = LINE_START.findAll(this).map {
            val (m, sec, frac) = it.destructured
            m.toLong() * 60_000L + sec.toLong() * 1000L + (frac.padEnd(3, '0').take(3).toLongOrNull() ?: 0L)
        }.toList()
        val distinct = starts.toSet().size
        return distinct >= 2 && distinct * 2 >= starts.size
    }

    private val LINE_START = Regex("""^\[(\d+):(\d{2})(?:[.:](\d+))?]""", RegexOption.MULTILINE)

    private suspend fun request(server: String, q: Query, sources: String?): LyricsResponse? =
        runCatching {
            client.get(server.trimEnd('/') + "/v2/lyrics/get") {
                parameter("title", q.title)
                parameter("artist", q.artist)
                if (q.duration > 0) parameter("duration", q.duration)
                q.album?.takeIf { it.isNotBlank() }?.let { parameter("album", it) }
                q.id?.let { parameter("id", it) }
                q.isrc?.let { parameter("isrc", it) }
                sources?.let { parameter("source", it) }
            }.body<LyricsResponse>()
        }.getOrNull()

    // ---- Conversión a LRC (con tiempo por sílaba si el servidor lo trae) ----

    private fun LyricsResponse.toLrc(): String? {
        val synced = syncedLyrics?.takeIf { it.isNotBlank() }
        val fromLines = lyrics?.takeIf { it.isNotEmpty() }?.let { linesToLrc(it) }
        // La lista de líneas gana si trae tiempo por sílaba y el otro campo es solo por línea.
        val hasSyllables = lyrics?.any { !it.syllabus.isNullOrEmpty() } == true
        if (hasSyllables && synced?.contains('<') != true && fromLines?.hasRealTiming() == true) return fromLines
        if (synced != null && synced.hasRealTiming()) return synced
        // Si ese campo viene roto, la lista de líneas puede traer los tiempos buenos.
        if (fromLines != null && fromLines.hasRealTiming()) return fromLines
        return synced ?: fromLines ?: plainLyrics?.takeIf { it.isNotBlank() }
    }

    private fun linesToLrc(lines: List<LyricLine>): String? {
        val out = ArrayList<String>()
        for (line in lines) {
            val start = line.time ?: 0L
            val syllables = line.syllabus.orEmpty()
            // Dúos: el servidor dice quién canta la línea (v1, v2…); la pantalla de letra lo alinea.
            val agent = line.element?.singer?.trim()?.takeIf { it.isNotEmpty() && '}' !in it }
                ?.let { "{agent:$it}" }.orEmpty()
            if (syllables.isEmpty()) {
                out.add(stamp(start, '[', ']') + agent + (line.text ?: ""))
                continue
            }
            val main = syllables.filter { it.isBackground != true }
            if (main.isNotEmpty()) {
                val lineStart = if (syllables.first().isBackground != true) start else (main.first().time ?: start)
                syllableLine(lineStart, main, background = false, fallbackEnd = start + (line.duration ?: 0L), agent = agent)
                    ?.let { out.add(it) }
            }
            // Cada tramo seguido de voz de fondo va en su propia línea {bg}.
            var run = ArrayList<Syllable>()
            for (s in syllables) {
                if (s.isBackground == true) {
                    run.add(s)
                } else if (run.isNotEmpty()) {
                    syllableLine(run.first().time ?: start, run, true, 0L, agent)?.let { out.add(it) }
                    run = ArrayList()
                }
            }
            if (run.isNotEmpty()) syllableLine(run.first().time ?: start, run, true, 0L, agent)?.let { out.add(it) }
        }
        return out.joinToString("\n").takeIf { it.isNotBlank() }
    }

    private fun syllableLine(
        start: Long,
        parts: List<Syllable>,
        background: Boolean,
        fallbackEnd: Long,
        agent: String = "",
    ): String? {
        val texts = parts.map { p ->
            val t = p.text.orEmpty()
            if (background) t.replace("(", "").replace(")", "") else t
        }
        if (texts.all { it.isBlank() }) return null

        val sb = StringBuilder(stamp(start, '[', ']'))
        if (background) sb.append("{bg}")
        sb.append(agent)
        parts.forEachIndexed { i, p ->
            val wordStart = p.time ?: 0L
            sb.append(stamp(wordStart, '<', '>')).append(texts[i])
            // Fin real de la sílaba: si hay pausa antes de la siguiente, se marca con un tramo vacío.
            // Sin esto la palabra duraba hasta la siguiente y la pausa quedaba dentro.
            val nextStart = parts.getOrNull(i + 1)?.time ?: return@forEachIndexed
            val duration = p.duration ?: 0L
            if (duration <= 0L) return@forEachIndexed
            val wordEnd = wordStart + maxOf(duration, MIN_SYLLABLE_MS)
            if (nextStart - wordEnd > MIN_PAUSE_MS) {
                sb.append(stamp(wordEnd, '<', '>'))
                // El espacio entre palabras puede venir al principio de la siguiente.
                if (texts[i + 1].firstOrNull()?.isWhitespace() == true) sb.append(' ')
            }
        }

        // Marca final: sin ella la última palabra dura hasta la línea siguiente.
        val lastStart = parts.last().time ?: start
        val syllableEnd = parts.maxOf { (it.time ?: 0L) + (it.duration ?: 0L) }
        val end = if (syllableEnd > lastStart) syllableEnd else fallbackEnd
        if (end > lastStart) sb.append(stamp(end, '<', '>'))
        return sb.toString().trimEnd()
    }

    private const val MIN_SYLLABLE_MS = 220L
    private const val MIN_PAUSE_MS = 20L

    private fun stamp(ms: Long, open: Char, close: Char): String {
        val total = ms / 1000
        return "%c%02d:%02d.%03d%c".format(Locale.US, open, total / 60, total % 60, ms % 1000, close)
    }
}
