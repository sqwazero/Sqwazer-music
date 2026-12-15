package com.sqwazer.music

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class Track(
    val uri: String, val title: String, val artist: String, val ms: Long,
    val art: String = "", val album: String = "", val link: String = ""
) {
    val online get() = uri.startsWith("https://")
    val original get() = uri.startsWith("sq:")
    fun json(): JSONObject = JSONObject().put("uri", uri).put("title", title)
        .put("artist", artist).put("ms", ms).put("art", art).put("album", album).put("link", link)
}

val originals = listOf(
    Track("sq:drive", "Ночной драйв", "Sq Originals", 65672, "drive", "После заката"),
    Track("sq:coffee", "Тёплый винил", "Sq Originals", 60593, "coffee", "После заката"),
    Track("sq:tide", "Прилив", "Sq Originals", 56783, "tide", "После заката")
)

fun List<Track>.jsonArray() = JSONArray().also { out -> forEach { out.put(it.json()) } }
fun decodeTracks(array: JSONArray?): List<Track> = buildList {
    if (array == null) return@buildList
    for (i in 0 until array.length()) {
        val o = array.optJSONObject(i) ?: continue
        val u = o.optString("uri")
        if (u.startsWith("content://") || u.startsWith("https://") || originals.any { it.uri == u }) {
            add(Track(u, o.optString("title"), o.optString("artist"), o.optLong("ms"),
                o.optString("art"), o.optString("album"), o.optString("link")))
        }
    }
}

fun readTracks(raw: String?): List<Track> = runCatching {
    decodeTracks(JSONArray(raw ?: "[]"))
}.getOrDefault(emptyList())

fun List<Track>.withFirst(song: Track) = listOf(song) + filterNot { it.uri == song.uri }
fun List<Track>.matching(q: String): List<Track> {
    val words = q.trim().split(Regex("\\s+"))
    return if (q.isBlank()) this else filter { t ->
        val text = t.title + " " + t.artist + " " + t.album
        words.all { text.contains(it, ignoreCase = true) }
    }
}

fun clock(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return if (seconds >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", seconds/3600, seconds/60%60, seconds%60)
    else String.format(Locale.ROOT, "%d:%02d", seconds/60, seconds%60)
}

fun countLabel(n: Int): String {
    val end = when {
        n%100 in 11..14 -> "треков"
        n%10 == 1 -> "трек"
        n%10 in 2..4 -> "трека"
        else -> "треков"
    }
    return "$n $end"
}

object Audius {
    private const val base = "https://api.audius.co/v1/tracks"
    private const val app = "app_name=SqMusic"
    fun search(query: String): List<Track> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val route = if (encoded.isEmpty()) "trending?time=week" else "search?query=$encoded"
        val conn = URL("$base/$route&limit=45&$app").openConnection() as HttpURLConnection
        conn.connectTimeout = 7000
        conn.readTimeout = 10000
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("User-Agent", "SqMusic/2.0 (Android)")
        return try {
            when (conn.responseCode) {
                200 -> parse(conn.inputStream.bufferedReader().use { it.readText() })
                429 -> error("Слишком много запросов. Попробуй чуть позже.")
                401, 403 -> error("Audius ограничил доступ к каталогу.")
                else -> error("Каталог Audius временно недоступен.")
            }
        } finally { conn.disconnect() }
    }

    fun parse(body: String): List<Track> {
        val data = JSONObject(body).getJSONArray("data")
        val idPattern = Regex("[A-Za-z0-9_-]+")
        return buildList {
            for (i in 0 until data.length()) {
                val row = data.optJSONObject(i) ?: continue
                val id = row.optString("id")
                val title = row.optString("title").trim()
                if (!id.matches(idPattern) || title.isEmpty() || !row.optBoolean("is_streamable", true) ||
                    row.optBoolean("is_stream_gated") || row.optBoolean("is_unlisted") ||
                    !row.isNull("stream_conditions") || row.optJSONObject("access")?.optBoolean("stream", true) == false) continue
                val art = row.optJSONObject("artwork")
                val cover = listOf("480x480", "1000x1000", "150x150").mapNotNull { art?.optString(it) }
                    .firstOrNull { it.startsWith("https://") }.orEmpty()
                val artist = row.optJSONObject("user")?.optString("name").orEmpty().ifBlank { "Audius" }
                val path = row.optString("permalink").takeIf { it.startsWith("/") && !it.startsWith("//") }
                add(Track("$base/$id/stream?$app", title, artist, row.optLong("duration") * 1000L,
                    cover, "Audius", if (path == null) "" else "https://audius.co$path"))
            }
        }.distinctBy { it.uri }
    }
}
