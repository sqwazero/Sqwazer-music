package com.sqwazer.music
import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.audiofx.Equalizer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val duration: Long,
    val uri: Uri,
    val isOnline: Boolean = false
)

val NeonBg = Color(0xFF0A0612)
val NeonSurface = Color(0xFF160E26)
val NeonPurple = Color(0xFF9D4EDD)
val NeonViolet = Color(0xFFC77DFF)
val NeonPink = Color(0xFFFF2A85)

class MainActivity : ComponentActivity() {

    private lateinit var player: ExoPlayer
    private var equalizer: Equalizer? = null

    private var localSongs by mutableStateOf<List<Song>>(emptyList())
    private var onlineSongs by mutableStateOf<List<Song>>(emptyList())
    private var isLoadingOnline by mutableStateOf(false)

    private var currentSong by mutableStateOf<Song?>(null)
    private var isPlaying by mutableStateOf(false)
    private var currentPosition by mutableStateOf(0L)
    private var totalDuration by mutableStateOf(0L)
    private var isShuffle by mutableStateOf(false)
    private var repeatMode by mutableStateOf(Player.REPEAT_MODE_ALL)

    private var favoriteIds by mutableStateOf<Set<String>>(emptySet())
    private var eqPresetIndex by mutableStateOf(0)
    private var eqPresets by mutableStateOf<List<String>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("sq_music_prefs", Context.MODE_PRIVATE)
        favoriteIds = prefs.getStringSet("favorites", emptySet()) ?: emptySet()

        player = ExoPlayer.Builder(this).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    val id = mediaItem?.mediaId ?: return
                    val all = localSongs + onlineSongs
                    currentSong = all.find { it.id == id } ?: currentSong
                }

                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_READY) {
                        totalDuration = duration.coerceAtLeast(0L)
                        setupEqualizer()
                    }
                }
            })
        }

        setContent {
            SQMusicApp()
        }
    }
    private fun loadLocalSongs() {
        lifecycleScope.launch(Dispatchers.IO) {
            val list = mutableListOf<Song>()
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }

            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.DURATION
            )
            val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"

            contentResolver.query(
                collection,
                projection,
                selection,
                null,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol) ?: "Без названия"
                    val artist = cursor.getString(artistCol) ?: "Неизвестный"
                    val duration = cursor.getLong(durCol)
                    val uri = ContentUris.withAppendedId(collection, id)
                    if (duration > 5000L) {
                        list.add(Song("local_$id", title, artist, duration, uri, isOnline = false))
                    }
                }
            }
            withContext(Dispatchers.Main) {
                localSongs = list
            }
        }
    }

    private fun searchHitmo(query: String) {
        isLoadingOnline = true
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val encoded = URLEncoder.encode(query.trim(), "UTF-8")
                val apiUrl = if (encoded.isEmpty()) {
                    "https://bakha.me"
                } else {
                    "https://bakha.me"
                }

                val conn = URL(apiUrl).openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                conn.setRequestProperty("User-Agent", "Mozilla/5.0")
                conn.connectTimeout = 10000
                conn.readTimeout = 10000

                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(text)
                val songsArray = json.optJSONArray("songs")
                val results = mutableListOf<Song>()

                if (songsArray != null) {
                    for (i in 0 until songsArray.length()) {
                        val item = songsArray.getJSONObject(i)
                        val title = item.optString("title", "Без названия")
                        val artist = item.optString("artist", "Неизвестный")
                        val link = item.optString("download", "")
                        val durStr = item.optString("duration", "00:00")

                        if (link.isNotEmpty()) {
                            val parts = durStr.split(":")
                            val durMs = if (parts.size == 2) {
                                ((parts[0].toLongOrNull() ?: 0L) * 60 + (parts[1].toLongOrNull() ?: 0L)) * 1000L
                            } else 0L

                            results.add(
                                Song(
                                    id = "hitmo_${i}_${link.hashCode()}",
                                    title = title,
                                    artist = artist,
                                    duration = durMs,
                                    uri = Uri.parse(link),
                                    isOnline = true
                                )
                            )
                        }
                    }
                }

                withContext(Dispatchers.Main) {
                    onlineSongs = results
                    isLoadingOnline = false
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    isLoadingOnline = false
                    Toast.makeText(this@MainActivity, "Ошибка загрузки Hitmo", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun downloadSong(song: Song) {
        Toast.makeText(this, "Скачиваю: ${song.title}", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val safeName = "${song.artist} - ${song.title}"
                    .replace(Regex("[\\\\/:*?\"<>|]"), "_") + ".mp3"

                val conn = URL(song.uri.toString()).openConnection() as HttpURLConnection
                conn.setRequestProperty("User-Agent", "Mozilla/5.0")
                conn.connect()

                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, safeName)
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                    put(MediaStore.Audio.Media.ARTIST, song.artist)
                    put(MediaStore.Audio.Media.TITLE, song.title)
                    put(MediaStore.Audio.Media.IS_MUSIC, 1)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/SQ-Music")
                        put(MediaStore.Audio.Media.IS_PENDING, 1)
                    }
                }

                val destUri = contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                if (destUri != null) {
                    contentResolver.openOutputStream(destUri)?.use { out ->
                        conn.inputStream.use { inp -> inp.copyTo(out) }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        values.clear()
                        values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                        contentResolver.update(destUri, values, null, null)
                    }
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@MainActivity, "Сохранено в SQ-Music!", Toast.LENGTH_SHORT).show()
                        loadLocalSongs()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@MainActivity, "Не удалось скачать трек", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun playSongFromList(song: Song, list: List<Song>) {
        val index = list.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        val mediaItems = list.map {
            MediaItem.Builder().setMediaId(it.id).setUri(it.uri).build()
        }
        player.setMediaItems(mediaItems, index, 0L)
        player.prepare()
        player.play()
        currentSong = song
    }

    private fun toggleFavorite(songId: String) {
        val updated = if (favoriteIds.contains(songId)) favoriteIds - songId else favoriteIds + songId
        favoriteIds = updated
        getSharedPreferences("sq_music_prefs", Context.MODE_PRIVATE)
            .edit().putStringSet("favorites", updated).apply()
    }

    private fun setupEqualizer() {
        try {
            if (equalizer == null && player.audioSessionId != 0) {
                equalizer = Equalizer(0, player.audioSessionId).apply { enabled = true }
                val count = equalizer?.numberOfPresets?.toInt() ?: 0
                eqPresets = (0 until count).map { equalizer?.getPresetName(it.toShort()) ?: "Пресет $it" }
            }
        } catch (_: Exception) { }
    }

    private fun applyEqPreset(index: Int) {
        try {
            equalizer?.usePreset(index.toShort())
            eqPresetIndex = index
        } catch (_: Exception) { }
    }

    override fun onDestroy() {
        equalizer?.release()
        player.release()
        super.onDestroy()
    }
    @Composable
    fun SQMusicApp() {
        val context = LocalContext.current
        var selectedTab by remember { mutableStateOf(0) }
        var searchQuery by remember { mutableStateOf("") }
        var showFullPlayer by remember { mutableStateOf(false) }

        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

        val launcher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) loadLocalSongs()
        }

        LaunchedEffect(Unit) {
            if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
                loadLocalSongs()
            } else {
                launcher.launch(permission)
            }
            searchHitmo("")
        }

        LaunchedEffect(isPlaying) {
            while (isPlaying) {
                currentPosition = player.currentPosition.coerceAtLeast(0L)
                delay(500L)
            }
        }

        val displayedSongs = when (selectedTab) {
            0 -> localSongs.filter {
                it.title.contains(searchQuery, ignoreCase = true) ||
                        it.artist.contains(searchQuery, ignoreCase = true)
            }
            1 -> onlineSongs
            else -> (localSongs + onlineSongs).filter { favoriteIds.contains(it.id) }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(NeonBg)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "SQ-MUSIC",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = NeonViolet
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        if (selectedTab == 1) searchHitmo(it)
                    },
                    placeholder = {
                        Text(
                            if (selectedTab == 1) "Поиск музыки на Hitmo..." else "Поиск по списку...",
                            color = Color.Gray
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = NeonViolet)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = {
                                searchQuery = ""
                                if (selectedTab == 1) searchHitmo("")
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.Gray)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonPurple,
                        unfocusedBorderColor = Color(0xFF2D1B4E),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = NeonViolet,
                        focusedContainerColor = NeonSurface,
                        unfocusedContainerColor = NeonSurface
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val tabs = listOf("На устройстве", "Hitmo Онлайн", "Избранное")
                    tabs.forEachIndexed { index, title ->
                        val active = selectedTab == index
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) NeonPurple else NeonSurface)
                                .clickable {
                                    selectedTab = index
                                    if (index == 1 && onlineSongs.isEmpty()) {
                                        searchHitmo(searchQuery)
                                    }
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                color = if (active) Color.White else Color.LightGray,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (selectedTab == 1 && isLoadingOnline) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = NeonViolet)
                    }
                } else if (displayedSongs.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (selectedTab == 1) "Ничего не найдено на Hitmo" else "Список пуст",
                            color = Color.Gray,
                            fontSize = 16.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = if (currentSong != null) 100.dp else 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(displayedSongs, key = { it.id }) { song ->
                            SongRow(
                                song = song,
                                isCurrent = currentSong?.id == song.id,
                                isFavorite = favoriteIds.contains(song.id),
                                onClick = { playSongFromList(song, displayedSongs) },
                                onFavoriteClick = { toggleFavorite(song.id) },
                                onDownloadClick = { downloadSong(song) }
                            )
                        }
                    }
                }
            }

            currentSong?.let { song ->
                MiniPlayer(
                    song = song,
                    isPlaying = isPlaying,
                    progress = if (totalDuration > 0) currentPosition.toFloat() / totalDuration else 0f,
                    onPlayPause = { if (player.isPlaying) player.pause() else player.play() },
                    onNext = { if (player.hasNextMediaItem()) player.seekToNext() },
                    onClick = { showFullPlayer = true },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(12.dp)
                )
            }

            if (showFullPlayer && currentSong != null) {
                FullScreenPlayer(
                    song = currentSong!!,
                    isPlaying = isPlaying,
                    currentPos = currentPosition,
                    totalDur = totalDuration,
                    isFavorite = favoriteIds.contains(currentSong!!.id),
                    isShuffle = isShuffle,
                    repeatMode = repeatMode,
                    eqPresets = eqPresets,
                    eqPresetIndex = eqPresetIndex,
                    onClose = { showFullPlayer = false },
                    onPlayPause = { if (player.isPlaying) player.pause() else player.play() },
                    onNext = { if (player.hasNextMediaItem()) player.seekToNext() },
                    onPrev = { if (player.hasPreviousMediaItem()) player.seekToPrevious() },
                    onSeek = { pos ->
                        currentPosition = pos
                        player.seekTo(pos)
                    },
                    onToggleFavorite = { toggleFavorite(currentSong!!.id) },
                    onDownload = { downloadSong(currentSong!!) },
                    onToggleShuffle = {
                        isShuffle = !isShuffle
                        player.shuffleModeEnabled = isShuffle
                    },
                    onToggleRepeat = {
                        repeatMode = if (repeatMode == Player.REPEAT_MODE_ALL) {
                            Player.REPEAT_MODE_ONE
                        } else {
                            Player.REPEAT_MODE_ALL
                        }
                        player.repeatMode = repeatMode
                    },
                    onSelectEq = { applyEqPreset(it) }
                )
            }
        }
    }
    @Composable
    fun SongRow(
        song: Song,
        isCurrent: Boolean,
        isFavorite: Boolean,
        onClick: () -> Unit,
        onFavoriteClick: () -> Unit,
        onDownloadClick: () -> Unit
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(if (isCurrent) Color(0xFF241442) else NeonSurface)
                .border(
                    width = if (isCurrent) 1.5.dp else 0.dp,
                    color = if (isCurrent) NeonViolet else Color.Transparent,
                    shape = RoundedCornerShape(16.dp)
                )
                .clickable { onClick() }
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.linearGradient(listOf(NeonPurple, NeonPink))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isCurrent && isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    color = if (isCurrent) NeonViolet else Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = song.artist,
                    color = Color.LightGray,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (song.isOnline) {
                IconButton(onClick = onDownloadClick) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Скачать",
                        tint = NeonViolet
                    )
                }
            }

            IconButton(onClick = onFavoriteClick) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Избранное",
                    tint = if (isFavorite) NeonPink else Color.Gray
                )
            }
        }
    }
    @Composable
    fun MiniPlayer(
        song: Song,
        isPlaying: Boolean,
        progress: Float,
        onPlayPause: () -> Unit,
        onNext: () -> Unit,
        onClick: () -> Unit,
        modifier: Modifier = Modifier
    ) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF1F1238))
                .border(1.dp, NeonPurple, RoundedCornerShape(18.dp))
                .clickable { onClick() }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.linearGradient(listOf(NeonPurple, NeonPink))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Album, contentDescription = null, tint = Color.White)
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = song.artist,
                        color = NeonViolet,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = onPlayPause) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Пауза/Пуск",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }

                IconButton(onClick = onNext) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Следующий",
                        tint = NeonViolet,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = NeonPink,
                trackColor = Color(0xFF341E5C)
            )
        }
    }


       @Composable
    fun FullScreenPlayer(
        song: Song,
        isPlaying: Boolean,
        currentPos: Long,
        totalDur: Long,
        isFavorite: Boolean,
        isShuffle: Boolean,
        repeatMode: Int,
        eqPresets: List<String>,
        eqPresetIndex: Int,
        onClose: () -> Unit,
        onPlayPause: () -> Unit,
        onNext: () -> Unit,
        onPrev: () -> Unit,
        onSeek: (Long) -> Unit,
        onToggleFavorite: () -> Unit,
        onDownload: () -> Unit,
        onToggleShuffle: () -> Unit,
        onToggleRepeat: () -> Unit,
        onSelectEq: (Int) -> Unit
    ) {
        val context = LocalContext.current
        val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
        val maxVol = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat().coerceAtLeast(1f) }
        var volume by remember {
            mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) / maxVol)
        }
        var showEqDialog by remember { mutableStateOf(false) }

        fun formatTime(ms: Long): String {
            val totalSec = (ms / 1000).coerceAtLeast(0L)
            val min = totalSec / 60
            val sec = totalSec % 60
            return "%02d:%02d".format(min, sec)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF1E0D3B), NeonBg)))
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Свернуть",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Text(
                    text = if (song.isOnline) "HITMO ОНЛАЙН" else "НА УСТРОЙСТВЕ",
                    color = NeonViolet,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = { showEqDialog = true }) {
                    Icon(
                        Icons.Rounded.Equalizer,
                        contentDescription = "Эквалайзер",
                        tint = NeonViolet,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            Box(
                modifier = Modifier
                    .size(230.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(Brush.linearGradient(listOf(NeonPurple, NeonPink)))
                    .border(2.dp, NeonViolet, RoundedCornerShape(32.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(100.dp)
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = song.artist,
                        color = NeonViolet,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (song.isOnline) {
                    IconButton(onClick = onDownload) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Скачать",
                            tint = NeonViolet,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Избранное",
                        tint = if (isFavorite) NeonPink else Color.Gray,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Slider(
                value = if (totalDur > 0) (currentPos.toFloat() / totalDur).coerceIn(0f, 1f) else 0f,
                onValueChange = { ratio ->
                    if (totalDur > 0) onSeek((ratio * totalDur).toLong())
                },
                colors = SliderDefaults.colors(
                    thumbColor = NeonPink,
                    activeTrackColor = NeonPurple,
                    inactiveTrackColor = Color(0xFF2D1B4E)
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = formatTime(currentPos), color = Color.LightGray, fontSize = 12.sp)
                Text(text = formatTime(totalDur), color = Color.LightGray, fontSize = 12.sp)
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleShuffle) {
                    Icon(
                        Icons.Rounded.Shuffle,
                        contentDescription = "Перемешать",
                        tint = if (isShuffle) NeonPink else Color.Gray,
                        modifier = Modifier.size(26.dp)
                    )
                }

                IconButton(onClick = onPrev, modifier = Modifier.size(52.dp)) {
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        contentDescription = "Назад",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(NeonPurple, NeonPink)))
                        .clickable { onPlayPause() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Пуск/Пауза",
                        tint = Color.White,
                        modifier = Modifier.size(40.dp)
                    )
                }

                IconButton(onClick = onNext, modifier = Modifier.size(52.dp)) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = "Вперёд",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }

                IconButton(onClick = onToggleRepeat) {
                    Icon(
                        imageVector = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = "Повтор",
                        tint = if (repeatMode == Player.REPEAT_MODE_ONE) NeonPink else NeonViolet,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.VolumeDown, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(20.dp))
                Slider(
                    value = volume,
                    onValueChange = {
                        volume = it
                        val target = (it * maxVol).toInt().coerceIn(0, maxVol.toInt())
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = NeonViolet,
                        activeTrackColor = NeonViolet,
                        inactiveTrackColor = Color(0xFF2D1B4E)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                )
                Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = NeonViolet, modifier = Modifier.size(20.dp))
            }
        }
        if (showEqDialog) {
            AlertDialog(
                onDismissRequest = { showEqDialog = false },
                containerColor = NeonSurface,
                title = {
                    Text("Эквалайзер", color = Color.White, fontWeight = FontWeight.Bold)
                },
                text = {
                    if (eqPresets.isEmpty()) {
                        Text("Эквалайзер станет доступен после запуска трека.", color = Color.LightGray)
                    } else {
                        Column {
                            eqPresets.forEachIndexed { index, name ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onSelectEq(index)
                                            showEqDialog = false
                                        }
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = index == eqPresetIndex,
                                        onClick = {
                                            onSelectEq(index)
                                            showEqDialog = false
                                        },
                                        colors = RadioButtonDefaults.colors(selectedColor = NeonPink)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(name, color = Color.White)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showEqDialog = false }) {
                        Text("Закрыть", color = NeonViolet)
                    }
                }
            )
        }
    }
}

