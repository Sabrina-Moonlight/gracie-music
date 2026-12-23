package com.music.vivi.utils

import android.net.Uri
import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import com.music.innertube.utils.completed
import com.music.vivi.db.MusicDatabase
import com.music.vivi.db.entities.Playlist
import com.music.vivi.db.entities.PlaylistEntity
import com.music.vivi.models.toMediaMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.time.LocalDateTime

/** Importa playlists públicas de YouTube Music, Spotify y Apple Music desde su enlace, sin cuenta. */
object PlaylistLinkImporter {
    private data class Track(val title: String, val artists: String)

    private class Source(
        val title: String,
        val thumbnail: String?,
        val songs: List<SongItem> = emptyList(), // YouTube: ya son canciones reales
        val tracks: List<Track> = emptyList(), // Spotify y Apple: hay que buscarlas
    )

    data class Imported(val playlistId: String, val added: Int, val total: Int)

    private val client = OkHttpClient()
    private val linkRegex = Regex(
        """(https?://)?[\w.-]*(youtube\.com|youtu\.be|spotify\.com|music\.apple\.com)/\S+""",
        RegexOption.IGNORE_CASE,
    )

    /** Devuelve el enlace dentro del texto pegado, o null si no es de un servicio admitido. */
    fun extractLink(text: String): String? =
        linkRegex.find(text)?.value?.let { if (it.startsWith("http", ignoreCase = true)) it else "https://$it" }

    /** Primero reúne todas las canciones y solo al final guarda: si se cancela o falla, no queda nada a medias. */
    suspend fun importPlaylist(
        database: MusicDatabase,
        link: String,
        onProgress: (done: Int, total: Int) -> Unit,
    ): Imported = withContext(Dispatchers.IO) {
        val source = read(link)
        val songs = source.songs.ifEmpty {
            source.tracks.mapIndexedNotNull { index, track ->
                currentCoroutineContext().ensureActive()
                val found = YouTube.search("${track.title} ${track.artists}".trim(), YouTube.SearchFilter.FILTER_SONG)
                    .getOrNull()?.items?.filterIsInstance<SongItem>()?.firstOrNull()
                onProgress(index + 1, source.tracks.size)
                found
            }
        }
        currentCoroutineContext().ensureActive()
        check(songs.isNotEmpty()) { "No songs found" }

        val now = LocalDateTime.now()
        val entity = PlaylistEntity(
            name = source.title,
            thumbnailUrl = source.thumbnail,
            createdAt = now,
            lastUpdateTime = now,
            bookmarkedAt = now,
            isEditable = true,
        )
        database.withTransaction {
            insert(entity)
            songs.forEach { insert(it.toMediaMetadata()) }
            addSongToPlaylist(Playlist(entity, 0, emptyList()), songs.map { it.id })
        }
        Imported(entity.id, songs.size, maxOf(source.tracks.size, songs.size))
    }

    private suspend fun read(link: String): Source {
        val uri = Uri.parse(link)
        val host = uri.host.orEmpty().lowercase()
        return when {
            "spotify.com" in host -> readSpotify(uri)
            "music.apple.com" in host -> readApple(link)
            else -> readYouTube(uri)
        }
    }

    private suspend fun readYouTube(uri: Uri): Source {
        val listId = requireNotNull(uri.getQueryParameter("list")?.takeIf { it.isNotBlank() }) { "Missing list id" }
        val page = YouTube.playlist(listId).completed().getOrThrow()
        return Source(page.playlist.title, page.playlist.thumbnail, songs = page.songs)
    }

    private fun readSpotify(uri: Uri): Source {
        val segments = uri.pathSegments
        val index = segments.indexOf("playlist")
        val id = requireNotNull(if (index >= 0) segments.getOrNull(index + 1) else null) { "Not a playlist" }
        // La versión incrustada es pública y trae la lista dentro de un JSON.
        val entity = JSONObject(scriptById(fetch("https://open.spotify.com/embed/playlist/$id"), "__NEXT_DATA__")!!)
            .getJSONObject("props")
            .getJSONObject("pageProps")
            .getJSONObject("state")
            .getJSONObject("data")
            .getJSONObject("entity")
        val list = entity.getJSONArray("trackList")
        val tracks = (0 until list.length()).mapNotNull { i ->
            val item = list.getJSONObject(i)
            val title = item.optString("title").trim()
            if (title.isEmpty()) null else Track(title, item.optString("subtitle").replace('\u00a0', ' '))
        }
        val cover = entity.optJSONObject("coverArt")?.optJSONArray("sources")?.optJSONObject(0)?.optString("url")
        return Source(
            title = entity.optString("name").ifBlank { entity.optString("title") }.ifBlank { "Spotify" },
            thumbnail = cover?.takeIf { it.startsWith("http") },
            tracks = tracks,
        )
    }

    private fun readApple(link: String): Source {
        val html = fetch(link)
        var tracks = emptyList<Track>()
        var title = meta(html, "og:title") ?: "Apple Music"
        val ld = Regex(
            """<script[^>]*type="application/ld\+json"[^>]*>(.*?)</script>""",
            RegexOption.DOT_MATCHES_ALL,
        ).findAll(html)
        for (match in ld) {
            val json = runCatching { JSONObject(match.groupValues[1].trim()) }.getOrNull() ?: continue
            val list = json.optJSONArray("track") ?: continue
            title = json.optString("name").ifBlank { title }
            tracks = (0 until list.length()).mapNotNull { i ->
                val item = list.optJSONObject(i) ?: return@mapNotNull null
                val name = item.optString("name").trim()
                val artist = when (val by = item.opt("byArtist")) {
                    is JSONObject -> by.optString("name")
                    is JSONArray -> (0 until by.length()).joinToString(", ") { by.optJSONObject(it)?.optString("name").orEmpty() }
                    else -> ""
                }
                if (name.isEmpty()) null else Track(name, artist)
            }
            break
        }
        // Sin artistas la búsqueda acierta mucho menos: probar los otros datos de la página.
        if (tracks.isEmpty() || tracks.all { it.artists.isBlank() }) {
            val found = mutableListOf<Track>()
            scriptById(html, "serialized-server-data")?.let { raw ->
                runCatching { scan(JSONTokener(raw).nextValue(), found) }
            }
            if (found.isNotEmpty()) tracks = found
        }
        return Source(title, meta(html, "og:image"), tracks = tracks)
    }

    private fun scan(node: Any?, out: MutableList<Track>) {
        when (node) {
            is JSONObject -> {
                val title = node.optString("title").trim()
                val artist = node.optString("artistName").trim()
                if (title.isNotEmpty() && artist.isNotEmpty()) out.add(Track(title, artist))
                node.keys().forEach { scan(node.opt(it), out) }
            }
            is JSONArray -> for (i in 0 until node.length()) scan(node.opt(i), out)
        }
    }

    private fun scriptById(html: String, id: String): String? =
        Regex("""<script[^>]*id="$id"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
            .find(html)?.groupValues?.get(1)?.trim()

    private fun meta(html: String, property: String): String? =
        Regex("""<meta[^>]*property="$property"[^>]*content="([^"]+)"""")
            .find(html)?.groupValues?.get(1)?.replace("&amp;", "&")?.trim()?.takeIf { it.isNotEmpty() }

    private fun fetch(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .build()
        return client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            response.body.string()
        }
    }
}
