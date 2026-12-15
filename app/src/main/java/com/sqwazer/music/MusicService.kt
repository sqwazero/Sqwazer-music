package com.sqwazer.music

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.audiofx.Equalizer
import android.net.Uri
import android.os.Binder
import android.os.IBinder
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.*

data class Band(val hz: Int, val db: Float)

@androidx.annotation.OptIn(UnstableApi::class)
class MusicService : MediaSessionService() {
    inner class Local : Binder() { val instance get() = this@MusicService }
    private val binder = Local()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs by lazy { getSharedPreferences("transport", Context.MODE_PRIVATE) }
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaSession
    lateinit var library: Library
        private set
    var queue by mutableStateOf(originals)
        private set
    var index by mutableIntStateOf(0)
        private set
    val current get() = queue.getOrNull(index) ?: queue.first()
    var playing by mutableStateOf(false)
        private set
    var waiting by mutableStateOf(false)
        private set
    var position by mutableLongStateOf(0L)
        private set
    var length by mutableLongStateOf(0L)
        private set
    var shuffle by mutableStateOf(false)
        private set
    var repeatMode by mutableIntStateOf(0)
        private set
    var error by mutableStateOf("")
        private set
    var sleepSeconds by mutableLongStateOf(0L)
        private set
    var bands by mutableStateOf<List<Band>>(emptyList())
        private set
    var eqRange by mutableStateOf(-12f..12f)
        private set
    var eqOn by mutableStateOf(false)
        private set
    private var effect: Equalizer? = null
    private var deadline = 0L
    private var pendingSave: Job? = null
    private var widgetKey = ""
    var marks by mutableStateOf<List<Long>>(emptyList())
        private set

    override fun onCreate() {
        super.onCreate()
        library = Library(applicationContext, scope)
        player = ExoPlayer.Builder(this)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL).build()
        session = MediaSession.Builder(this, player)
            .setSessionActivity(PendingIntent.getActivity(this, 5, Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .build()
        addSession(session)
        val saved = readTracks(prefs.getString("queue", null))
        queue = saved.ifEmpty { originals }
        index = prefs.getInt("index", 0).coerceIn(queue.indices)
        position = prefs.getLong("position", 0L).coerceAtLeast(0L)
        if (current.ms > 0 && position >= current.ms - 500) position = 0
        length = current.ms
        loadMarks()
        player.shuffleModeEnabled = prefs.getBoolean("shuffle", false)
        player.repeatMode = prefs.getInt("repeat", Player.REPEAT_MODE_OFF).coerceIn(0, 2)
        player.setMediaItems(queue.map { media(it) }, index, position)
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) = attachEq(audioSessionId)
            override fun onPlayerError(e: PlaybackException) {
                error = if (current.online) "Не удалось открыть трек. Проверь интернет или выбери другую запись."
                    else "Нет доступа к треку. Проверь файл и разрешение на чтение музыки."
            }
            override fun onEvents(player: Player, events: Player.Events) {
                sync()
                if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) ||
                    events.contains(Player.EVENT_POSITION_DISCONTINUITY) ||
                    events.contains(Player.EVENT_IS_PLAYING_CHANGED)) savePosition()
            }
        })
        sync()
        attachEq(player.audioSessionId)
        scope.launch {
            var last = SystemClock.elapsedRealtime()
            while (isActive) {
                delay(if (playing) 350L else 900L)
                val now = SystemClock.elapsedRealtime()
                if (playing) {
                    position = player.currentPosition.coerceAtLeast(0L)
                    if (now - last >= 10000L) { savePosition(); last = now }
                }
                if (deadline > 0) {
                    sleepSeconds = (deadline - now + 999).coerceAtLeast(0L)/1000
                    if (now >= deadline) {
                        deadline = 0L
                        player.pause()
                    }
                }
            }
        }
    }

    private fun media(t: Track): MediaItem {
        val raw = when (t.uri) {
            "sq:drive" -> R.raw.drive
            "sq:coffee" -> R.raw.coffee
            "sq:tide" -> R.raw.tide
            else -> null
        }
        val url = if (raw == null) t.uri else "android.resource://$packageName/$raw"
        val meta = MediaMetadata.Builder().setTitle(t.title).setArtist(t.artist).setAlbumTitle(t.album)
        if (t.art.startsWith("https://")) meta.setArtworkUri(Uri.parse(t.art))
        if (t.art == "drive") meta.setArtworkUri(Uri.parse("android.resource://$packageName/" + R.drawable.night))
        return MediaItem.Builder().setMediaId(t.uri).setUri(url).setMediaMetadata(meta.build()).build()
    }

    private fun sync() {
        val old = index
        index = player.currentMediaItemIndex.coerceIn(queue.indices)
        if (old != index) loadMarks()
        position = player.currentPosition.coerceAtLeast(0L)
        length = player.duration.takeIf { it > 0 } ?: current.ms
        waiting = player.playWhenReady && player.playbackState == Player.STATE_BUFFERING
        playing = player.isPlaying
        shuffle = player.shuffleModeEnabled
        repeatMode = player.repeatMode
        if (playing) { error = ""; library.listen(current) }
        val key = current.uri + playing
        if (widgetKey != key) {
            widgetKey = key
            MusicWidgetProvider.show(this, current, playing)
        }
    }

    private fun savePosition() {
        prefs.edit().putLong("position", player.currentPosition.coerceAtLeast(0L))
            .putInt("index", index).putBoolean("shuffle", shuffle).putInt("repeat", repeatMode).apply()
    }

    private fun saveQueue() {
        val snapshot = queue
        pendingSave?.cancel()
        pendingSave = scope.launch {
            val encoded = withContext(Dispatchers.Default) { snapshot.jsonArray().toString() }
            prefs.edit().putString("queue", encoded).apply()
            savePosition()
        }
    }

    fun start(songs: List<Track>, at: Int = 0) {
        if (at !in songs.indices) return
        error = ""
        queue = songs.toList()
        index = at
        loadMarks()
        player.setMediaItems(queue.map { media(it) }, index, 0)
        player.prepare()
        player.play()
        sync()
        saveQueue()
    }

    fun toggle() {
        if (player.isPlaying || waiting) { player.pause(); return }
        error = ""
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
    }

    fun select(i: Int) {
        if (i !in queue.indices) return
        error = ""
        player.seekTo(i, 0L)
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
    }
    fun step(forward: Boolean) {
        if (!forward && player.currentPosition > 3500) { seek(0); return }
        val next = if (forward) player.nextMediaItemIndex else player.previousMediaItemIndex
        select(if (next == C.INDEX_UNSET) { if (forward) 0 else queue.lastIndex } else next)
    }
    fun seek(ms: Long) {
        val target = ms.coerceIn(0L, length.coerceAtLeast(0))
        player.seekTo(target)
        position = target
    }
    fun enqueue(t: Track, next: Boolean) {
        val slot = if (next) index+1 else queue.size
        queue = queue.toMutableList().apply { add(slot,t) }
        player.addMediaItem(slot, media(t))
        saveQueue()
    }
    fun remove(i: Int) {
        if (i !in queue.indices || i == index) return
        queue = queue.toMutableList().apply { removeAt(i) }
        player.removeMediaItem(i)
        sync()
        saveQueue()
    }
    fun moveUp(i: Int) {
        if (i !in 1..queue.lastIndex) return
        queue = queue.toMutableList().apply { add(i-1, removeAt(i)) }
        player.moveMediaItem(i, i-1)
        sync()
        saveQueue()
    }
    fun changeShuffle() {
        player.shuffleModeEnabled = !shuffle
        sync()
        savePosition()
    }
    fun changeRepeat() {
        player.repeatMode = when (repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        sync()
        savePosition()
    }
    fun timer(minutes: Int) {
        sleepSeconds = minutes * 60L
        deadline = if (minutes > 0) SystemClock.elapsedRealtime() + sleepSeconds*1000L else 0
    }

    private fun loadMarks() {
        marks = prefs.getString("marks:" + current.uri, null)?.split(',')?.mapNotNull { it.toLongOrNull() }.orEmpty()
    }
    fun mark(value: Long) {
        marks = if (value in marks) marks - value else (marks + value).sorted()
        prefs.edit().putString("marks:" + current.uri, marks.joinToString(",")).apply()
    }

    private fun attachEq(id: Int) {
        runCatching { effect?.release() }
        effect = null
        bands = emptyList()
        if (id <= 0) return
        runCatching {
            val eq = Equalizer(0, id)
            effect = eq
            val range = eq.bandLevelRange
            eqRange = (range[0]/100f)..(range[1]/100f)
            bands = (0 until eq.numberOfBands.toInt()).map {
                val hz = eq.getCenterFreq(it.toShort())/1000
                val gain = prefs.getFloat("gain$hz", 0f).coerceIn(eqRange)
                eq.setBandLevel(it.toShort(), (gain*100).toInt().toShort())
                Band(hz, gain)
            }
            eq.enabled = prefs.getBoolean("eq", false)
            eqOn = eq.enabled
        }.onFailure { bands = emptyList() }
    }
    fun enableEq(enabled: Boolean) {
        val eq = effect ?: return
        runCatching {
            eq.enabled = enabled
            eqOn = eq.enabled
            prefs.edit().putBoolean("eq", eqOn).apply()
        }
    }
    fun gain(i: Int, db: Float) {
        val eq = effect ?: return
        val b = bands.getOrNull(i) ?: return
        val v = db.coerceIn(eqRange)
        runCatching {
            if (!eqOn) enableEq(true)
            eq.setBandLevel(i.toShort(), (v*100).toInt().toShort())
            bands = bands.toMutableList().apply { set(i, b.copy(db = v)) }
            prefs.edit().putFloat("gain" + b.hz, v).apply()
        }
    }

    override fun onBind(intent: Intent?): IBinder? =
        if (intent?.action == LOCAL_BIND) binder else super.onBind(intent)
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession = session
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            PREVIOUS -> step(false)
            TOGGLE -> toggle()
            NEXT -> step(true)
            else -> return super.onStartCommand(intent, flags, startId)
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        savePosition()
        if (pendingSave?.isActive == true) prefs.edit().putString("queue", queue.jsonArray().toString()).apply()
        scope.cancel()
        MusicWidgetProvider.show(this, current, false)
        runCatching { effect?.release() }
        session.release()
        player.release()
        super.onDestroy()
    }
    companion object {
        const val LOCAL_BIND = "com.sqwazer.music.bind"
        const val PREVIOUS = "com.sqwazer.music.prev"
        const val TOGGLE = "com.sqwazer.music.toggle"
        const val NEXT = "com.sqwazer.music.next"
    }
}
