package com.sqwazer.music

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import org.json.JSONObject

val audioPermission: String
    get() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

fun Context.audioAllowed() = ContextCompat.checkSelfPermission(this, audioPermission) ==
    PackageManager.PERMISSION_GRANTED

class Library(private val ctx: Context, private val scope: CoroutineScope) {
    private val prefs = ctx.getSharedPreferences("collection", Context.MODE_PRIVATE)
    private var scan: Job? = null
    private var indexed = emptyList<Track>()
    private var imports = readTracks(prefs.getString("imports", null))
    var local by mutableStateOf(imports)
        private set
    var granted by mutableStateOf(ctx.audioAllowed())
        private set
    var scanning by mutableStateOf(false)
        private set
    var warning by mutableStateOf("")
        private set
    var favorites by mutableStateOf(readTracks(prefs.getString("likes", null)))
        private set
    var recent by mutableStateOf(readTracks(prefs.getString("recent", null)))
        private set
    var playlists by mutableStateOf(decodeLists())
        private set
    var palette by mutableIntStateOf(prefs.getInt("palette", 0).coerceIn(0, 3))
        private set
    var motion by mutableStateOf(prefs.getBoolean("motion", true))
        private set
    var newest by mutableStateOf(prefs.getBoolean("newest", true))
        private set

    private fun decodeLists(): Map<String,List<Track>> = runCatching {
        val json = JSONObject(prefs.getString("lists", "{}") ?: "{}")
        json.keys().asSequence().associateWith { decodeTracks(json.optJSONArray(it)) }
    }.getOrDefault(emptyMap())

    private fun saveList(key: String, data: List<Track>) {
        prefs.edit().putString(key, data.jsonArray().toString()).apply()
    }
    fun setList(name: String, songs: List<Track>?) {
        playlists = if (songs == null) playlists - name else playlists + (name to songs.distinctBy { it.uri })
        val snapshot = playlists
        val obj = JSONObject()
        snapshot.forEach { (key, value) -> obj.put(key, value.jsonArray()) }
        prefs.edit().putString("lists", obj.toString()).apply()
    }
    fun like(song: Track) {
        favorites = if (favorites.any { it.uri == song.uri }) favorites.filterNot { it.uri == song.uri }
            else favorites.withFirst(song)
        saveList("likes", favorites)
    }
    fun listen(song: Track) {
        if (recent.firstOrNull()?.uri == song.uri) return
        recent = recent.withFirst(song).take(60)
        saveList("recent", recent)
    }
    fun theme(i: Int) { palette = i; prefs.edit().putInt("palette", i).apply() }
    fun animate(b: Boolean) { motion = b; prefs.edit().putBoolean("motion", b).apply() }
    fun sort() {
        newest = !newest
        prefs.edit().putBoolean("newest", newest).apply()
        updateLocal()
    }
    private fun updateLocal() {
        val all = (imports + indexed).distinctBy { it.uri }
        local = if (newest) all else all.sortedBy { it.title.lowercase() }
    }

    fun refresh() {
        scan?.cancel()
        granted = ctx.audioAllowed()
        if (!granted) {
            indexed = emptyList()
            updateLocal()
            scanning = false
            return
        }
        scan = scope.launch {
            scanning = true
            warning = ""
            try {
                indexed = withContext(Dispatchers.IO) { scanMusic(ctx) }
                updateLocal()
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { warning = "Не удалось прочитать медиатеку. Попробуй выбрать файлы вручную." }
            finally { if (isActive) scanning = false }
        }
    }

    fun importFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                uris.distinct().mapNotNull { uri ->
                    runCatching {
                        ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        inspect(ctx, uri)
                    }.getOrNull()
                }
            }
            imports = (result + imports).distinctBy { it.uri }
            saveList("imports", imports)
            updateLocal()
            warning = if (result.size < uris.distinct().size) "Некоторые файлы не удалось добавить." else ""
        }
    }
}

private fun inspect(ctx: Context, uri: Uri): Track {
    val mm = MediaMetadataRetriever()
    try {
        mm.setDataSource(ctx, uri)
        val file = ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Без названия"
        fun meta(k: Int) = mm.extractMetadata(k)?.trim()?.takeIf { it.isNotBlank() }
        return Track(uri.toString(), meta(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: file.substringBeforeLast('.'),
            meta(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: "Неизвестный артист",
            meta(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L,
            album = meta(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty())
    } finally { mm.release() }
}

private fun scanMusic(ctx: Context): List<Track> = buildList {
    val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    val columns = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DISPLAY_NAME)
    ctx.contentResolver.query(base, columns, MediaStore.Audio.Media.IS_MUSIC + " != 0", null,
        MediaStore.Audio.Media.DATE_ADDED + " DESC")?.use { cursor ->
        while (cursor.moveToNext()) {
            val uri = ContentUris.withAppendedId(base, cursor.getLong(0))
            val title = cursor.getString(1)?.takeIf { it.isNotBlank() } ?: cursor.getString(5) ?: "Без названия"
            val artist = cursor.getString(2)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Неизвестный артист"
            add(Track(uri.toString(), title, artist, cursor.getLong(3).coerceAtLeast(0L), album = cursor.getString(4).orEmpty()))
        }
    }
}
