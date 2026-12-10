package com.sqwazer.music

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadataRetriever
import android.media.audiofx.Equalizer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.util.Size
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class MainActivity : Activity() {

    private var player: ExoPlayer? = null
    private var equalizer: Equalizer? = null
    private lateinit var prefs: SharedPreferences

    private lateinit var listScreen: LinearLayout
    private lateinit var playerScreen: LinearLayout
    private lateinit var list: LinearLayout
    private lateinit var trackCountText: TextView
    private lateinit var searchInput: EditText
    private lateinit var clearSearchBtn: TextView
    private lateinit var filterAllBtn: TextView
    private lateinit var filterFavBtn: TextView
    private lateinit var filterOnlineBtn: TextView

    private lateinit var songTitle: TextView
    private lateinit var songArtist: TextView
    private lateinit var cover: ImageView
    private lateinit var playButton: TextView
    private lateinit var shuffleButton: TextView
    private lateinit var repeatButton: TextView
    private lateinit var favButton: TextView
    private lateinit var seekBar: SeekBar
    private lateinit var currentTimeText: TextView
    private lateinit var totalTimeText: TextView

    private lateinit var miniPlayer: LinearLayout
    private lateinit var miniProgress: ProgressBar
    private lateinit var miniCover: ImageView
    private lateinit var miniTitle: TextView
    private lateinit var miniArtist: TextView
    private lateinit var miniPlayButton: TextView

    private lateinit var defaultNote: BitmapDrawable
    private lateinit var defaultNoteBitmap: Bitmap
    private var currentBitmap: Bitmap? = null

    private var isSeeking = false
    private val handler = Handler(Looper.getMainLooper())
    private var onlineSearchRunnable: Runnable? = null

    private val localSongs = mutableListOf<SongData>()
    private val onlineSongs = mutableListOf<SongData>()
    private val savedFavorites = mutableListOf<SongData>()
    private val activeSongs = mutableListOf<SongData>()

    private var currentTab = 0 // 0 - Все треки, 1 - Избранное, 2 - Онлайн
    private var searchQuery = ""
    private var currentSong = 0
    private var playingUriStr: String? = null
    private var isOnlineLoading = false

    private var isShuffle = false
    private var repeatMode = 0

    private val bg = Color.rgb(9, 11, 24)
    private val white = Color.WHITE
    private val purpleActive = Color.rgb(139, 92, 246)
    private val purpleGlow = Color.rgb(167, 139, 250)
    private val cardGlass = Color.argb(205, 24, 28, 56)
    private val btnInactive = Color.rgb(40, 44, 76)

    private var mediaSession: MediaSession? = null
    private val CHANNEL_ID = "sq_music_channel"
    private val NOTIF_ID = 101

    data class SongData(
        val uri: Uri,
        val title: String,
        val artist: String,
        val isOnline: Boolean = false,
        val artworkUrl: String? = null
    )

    private val actionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                "SQWAZER_PREV" -> playPrevious()
                "SQWAZER_PLAY_PAUSE" -> togglePlayPause()
                "SQWAZER_NEXT" -> playNext()
            }
        }
    }

    private val updateProgressTask = object : Runnable {
        override fun run() {
            player?.let { p ->
                if (p.isPlaying && !isSeeking) {
                    val duration = p.duration.coerceAtLeast(0L)
                    val position = p.currentPosition.coerceAtLeast(0L)
                    if (duration > 0) {
                        seekBar.max = duration.toInt()
                        seekBar.progress = position.toInt()
                        miniProgress.max = duration.toInt()
                        miniProgress.progress = position.toInt()
                        currentTimeText.text = formatTime(position)
                        totalTimeText.text = formatTime(duration)
                    }
                }
            }
            handler.postDelayed(this, 400)
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg

        prefs = getSharedPreferences("sqwazer_prefs", Context.MODE_PRIVATE)
        loadFavoritesFromPrefs()

        defaultNoteBitmap = createNoteBitmap()
        defaultNote = BitmapDrawable(resources, defaultNoteBitmap)

        setupMediaAndNotifications()

        player = ExoPlayer.Builder(this).build().apply {
            addListener(object : Player.Listener {
                override fun onAudioSessionIdChanged(audioSessionId: Int) {
                    initEqualizer(audioSessionId)
                }

                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_ENDED) {
                        if (repeatMode == 2) {
                            seekTo(0)
                            play()
                        } else {
                            playNext(auto = true)
                        }
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    val icon = if (isPlaying) "Ⅱ" else "▶"
                    playButton.text = icon
                    miniPlayButton.text = icon
                    updateNotification()
                }
            })
        }

        val rootContainer = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(bg, Color.rgb(34, 18, 76), Color.rgb(14, 16, 36))
            )
        }

        listScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 26, 20, 14)
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(2, 0, 2, 14)
        }

        val logoBadge = TextView(this).apply {
            text = "SQ"
            textSize = 18f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(purpleActive, Color.rgb(92, 52, 210))
            ).apply {
                cornerRadius = 18f
                setStroke(2, purpleGlow)
            }
        }
        topBar.addView(logoBadge, LinearLayout.LayoutParams(68, 68).apply { setMargins(0, 0, 14, 0) })

        val brandCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        brandRow.addView(TextView(this).apply {
            text = "SQ-"
            textSize = 24f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
        })
        brandRow.addView(TextView(this).apply {
            text = "Music"
            textSize = 24f
            setTextColor(purpleGlow)
            typeface = Typeface.DEFAULT_BOLD
        })
        brandCol.addView(brandRow)

        trackCountText = TextView(this).apply {
            text = "Загрузка медиатеки..."
            textSize = 12f
            setTextColor(Color.LTGRAY)
        }
        brandCol.addView(trackCountText)
        topBar.addView(brandCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val scanBtn = TextView(this).apply {
            text = "↻ СКАН"
            textSize = 12f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(btnInactive, 18)
            setPadding(18, 12, 18, 12)
            setOnClickListener { checkPermissionsAndLoad() }
        }
        topBar.addView(scanBtn)
        listScreen.addView(topBar)

        val searchBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16, 4, 12, 4)
            background = GradientDrawable().apply {
                setColor(Color.argb(180, 26, 30, 58))
                cornerRadius = 20f
                setStroke(1, Color.argb(100, 139, 92, 246))
            }
        }
        searchBox.addView(TextView(this).apply {
            text = "🔍"
            textSize = 15f
            setPadding(0, 0, 10, 0)
        })
        searchInput = EditText(this).apply {
            hint = "Поиск музыки (телефон и онлайн)..."
            setHintTextColor(Color.GRAY)
            setTextColor(white)
            textSize = 14f
            background = null
            isSingleLine = true
            setPadding(0, 12, 0, 12)
        }
        searchBox.addView(searchInput, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        clearSearchBtn = TextView(this).apply {
            text = "✕"
            textSize = 15f
            setTextColor(Color.LTGRAY)
            setPadding(12, 8, 8, 8)
            visibility = View.GONE
            setOnClickListener { searchInput.setText("") }
        }
        searchBox.addView(clearSearchBtn)
        listScreen.addView(searchBox, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, 0, 0, 12)
        })
        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString()?.trim() ?: ""
                clearSearchBtn.visibility = if (searchQuery.isEmpty()) View.GONE else View.VISIBLE
                if (currentTab == 2) {
                    onlineSearchRunnable?.let { handler.removeCallbacks(it) }
                    onlineSearchRunnable = Runnable { fetchOnlineTracks(searchQuery) }
                    handler.postDelayed(onlineSearchRunnable!!, 500)
                } else {
                    renderSongList()
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, 12)
        }
        filterAllBtn = TextView(this).apply {
            text = "ВСЕ ТРЕКИ"
            textSize = 11f
            setTextColor(white)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(purpleActive, 16)
            setPadding(0, 13, 0, 13)
            setOnClickListener {
                currentTab = 0
                updateFilterTabs()
                renderSongList()
            }
        }
        filterFavBtn = TextView(this).apply {
            text = "♥ ИЗБРАННОЕ"
            textSize = 11f
            setTextColor(white)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(btnInactive, 16)
            setPadding(0, 13, 0, 13)
            setOnClickListener {
                currentTab = 1
                updateFilterTabs()
                renderSongList()
            }
        }
        filterOnlineBtn = TextView(this).apply {
            text = "🌐 ОНЛАЙН"
            textSize = 11f
            setTextColor(white)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(btnInactive, 16)
            setPadding(0, 13, 0, 13)
            setOnClickListener {
                currentTab = 2
                updateFilterTabs()
                if (onlineSongs.isEmpty() || searchQuery.isNotEmpty()) {
                    fetchOnlineTracks(searchQuery)
                } else {
                    renderSongList()
                }
            }
        }
        filterRow.addView(filterAllBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(0, 0, 4, 0) })
        filterRow.addView(filterFavBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(4, 0, 4, 0) })
        filterRow.addView(filterOnlineBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(4, 0, 0, 0) })
        listScreen.addView(filterRow)

        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this)
        scroll.addView(list)
        listScreen.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        miniPlayer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.rgb(32, 36, 70))
                cornerRadius = 24f
                setStroke(2, purpleActive)
            }
            visibility = View.GONE
            setOnClickListener { openFullPlayer() }
        }

        miniProgress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            progressDrawable?.setColorFilter(purpleGlow, PorterDuff.Mode.SRC_IN)
            setPadding(16, 0, 16, 0)
        }
        miniPlayer.addView(miniProgress, LinearLayout.LayoutParams(-1, 6))

        val miniContent = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(14, 10, 14, 12)
        }

        miniCover = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageDrawable(defaultNote)
        }
        miniContent.addView(miniCover, LinearLayout.LayoutParams(72, 72).apply { setMargins(0, 0, 14, 0) })

        val miniTextCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        miniTitle = TextView(this).apply {
            text = "Не выбрано"
            textSize = 16f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
        }
        miniArtist = TextView(this).apply {
            text = "SQ-Music"
            textSize = 13f
            setTextColor(purpleGlow)
            maxLines = 1
        }
        miniTextCol.addView(miniTitle)
        miniTextCol.addView(miniArtist)
        miniContent.addView(miniTextCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        miniPlayButton = TextView(this).apply {
            text = "▶"
            textSize = 18f
            setTextColor(white)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(purpleActive)
            }
            setOnClickListener { togglePlayPause() }
        }
        miniContent.addView(miniPlayButton, LinearLayout.LayoutParams(72, 72).apply { setMargins(10, 0, 0, 0) })
        miniPlayer.addView(miniContent)

        listScreen.addView(miniPlayer, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, 10, 0, 0)
        })
        playerScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            visibility = View.GONE
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val playerTopBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val backBtn = TextView(this).apply {
            text = "⌄  СПИСОК"
            textSize = 12f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(btnInactive, 18)
            setPadding(18, 12, 18, 12)
            setOnClickListener { closeFullPlayer() }
        }
        val nowPlayingLabel = TextView(this).apply {
            text = "SQ-MUSIC PLAYER"
            textSize = 11f
            setTextColor(purpleGlow)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val eqBtn = TextView(this).apply {
            text = "🎛 ЭКВАЛАЙЗЕР"
            textSize = 12f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(btnInactive, 18)
            setPadding(16, 12, 16, 12)
            setOnClickListener { showEqualizerDialog() }
        }

        playerTopBar.addView(backBtn)
        playerTopBar.addView(nowPlayingLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        playerTopBar.addView(eqBtn)
        playerScreen.addView(playerTopBar, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT))

        val coverWrapper = FrameLayout(this).apply {
            val glowBg = View(this@MainActivity).apply {
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(Color.argb(90, 139, 92, 246), Color.argb(30, 56, 189, 248))
                ).apply { cornerRadius = 60f }
            }
            addView(glowBg, FrameLayout.LayoutParams(680, 680, Gravity.CENTER))

            val coverCard = FrameLayout(this@MainActivity).apply {
                background = GradientDrawable().apply {
                    setColor(Color.rgb(20, 23, 46))
                    cornerRadius = 46f
                    setStroke(2, Color.argb(150, 167, 139, 250))
                }
                setPadding(12, 12, 12, 12)
            }
            cover = ImageView(this@MainActivity).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageDrawable(defaultNote)
            }
            coverCard.addView(cover, FrameLayout.LayoutParams(-1, -1))
            addView(coverCard, FrameLayout.LayoutParams(640, 640, Gravity.CENTER))
        }
        playerScreen.addView(coverWrapper, LinearLayout.LayoutParams(-1, 0, 1f))

        val glassCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 26)
            background = GradientDrawable().apply {
                setColor(cardGlass)
                cornerRadius = 38f
                setStroke(1, Color.argb(110, 167, 139, 250))
            }
        }

        val infoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 0, 4, 16)
        }
        val songTextCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        songTitle = TextView(this).apply {
            text = "Выбери песню"
            textSize = 22f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
        }
        songArtist = TextView(this).apply {
            text = "SQ-Music"
            textSize = 15f
            setTextColor(purpleGlow)
            maxLines = 1
            setPadding(0, 4, 0, 0)
        }
        songTextCol.addView(songTitle)
        songTextCol.addView(songArtist)
        infoRow.addView(songTextCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        favButton = TextView(this).apply {
            text = "♡"
            textSize = 28f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(16, 4, 6, 4)
            setOnClickListener { toggleFavorite() }
        }
        infoRow.addView(favButton)
        glassCard.addView(infoRow)

        val progressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 4, 0, 20)
        }
        currentTimeText = TextView(this).apply { text = "0:00"; textSize = 12f; setTextColor(Color.LTGRAY) }
        seekBar = SeekBar(this).apply {
            progressDrawable?.setColorFilter(purpleActive, PorterDuff.Mode.SRC_IN)
            thumb?.setColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
        }
        totalTimeText = TextView(this).apply { text = "0:00"; textSize = 12f; setTextColor(Color.LTGRAY) }

        progressRow.addView(currentTimeText)
        progressRow.addView(seekBar, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(10, 0, 10, 0)
        })
        progressRow.addView(totalTimeText)
        glassCard.addView(progressRow)

        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) currentTimeText.text = formatTime(progress.toLong())
            }
            override fun onStartTrackingTouch(sb: SeekBar?) { isSeeking = true }
            override fun onStopTrackingTouch(sb: SeekBar?) {
                isSeeking = false
                sb?.let { player?.seekTo(it.progress.toLong()) }
            }
        })

        val controls = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            orientation = LinearLayout.HORIZONTAL
        }

        shuffleButton = makeSideBtn("⇄", false).apply {
            setOnClickListener {
                isShuffle = !isShuffle
                updateModeButtons()
            }
        }
        val prevBtn = makeSideBtn("⏮", true).apply { setOnClickListener { playPrevious() } }

        playButton = TextView(this).apply {
            text = "▶"
            textSize = 26f
            setTextColor(white)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(purpleActive, Color.rgb(92, 52, 210))
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(3, Color.argb(160, 255, 255, 255))
            }
            setOnClickListener { togglePlayPause() }
        }

        val nextBtn = makeSideBtn("⏭", true).apply { setOnClickListener { playNext() } }
        repeatButton = makeSideBtn("↻", false).apply {
            setOnClickListener {
                repeatMode = (repeatMode + 1) % 3
                updateModeButtons()
            }
        }

        controls.addView(shuffleButton)
        controls.addView(prevBtn)
        controls.addView(playButton, LinearLayout.LayoutParams(136, 136).apply { setMargins(14, 0, 14, 0) })
        controls.addView(nextBtn)
        controls.addView(repeatButton)
        glassCard.addView(controls)

        playerScreen.addView(glassCard, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT))

        rootContainer.addView(listScreen, FrameLayout.LayoutParams(-1, -1))
        rootContainer.addView(playerScreen, FrameLayout.LayoutParams(-1, -1))

        setContentView(rootContainer)
        handler.post(updateProgressTask)
        checkPermissionsAndLoad()
    }
    private fun loadFavoritesFromPrefs() {
        savedFavorites.clear()
        val jsonStr = prefs.getString("saved_favorites_json", "[]") ?: "[]"
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                savedFavorites.add(
                    SongData(
                        uri = Uri.parse(obj.getString("uri")),
                        title = obj.getString("title"),
                        artist = obj.getString("artist"),
                        isOnline = obj.optBoolean("isOnline", false),
                        artworkUrl = obj.optString("artworkUrl", "").ifEmpty { null }
                    )
                )
            }
        } catch (_: Exception) {}
    }

    private fun saveFavoritesToPrefs() {
        val arr = JSONArray()
        savedFavorites.forEach { song ->
            val obj = JSONObject().apply {
                put("uri", song.uri.toString())
                put("title", song.title)
                put("artist", song.artist)
                put("isOnline", song.isOnline)
                put("artworkUrl", song.artworkUrl ?: "")
            }
            arr.put(obj)
        }
        prefs.edit().putString("saved_favorites_json", arr.toString()).apply()
    }

    private fun isSongFavorite(song: SongData): Boolean {
        val u = song.uri.toString()
        return savedFavorites.any { it.uri.toString() == u }
    }

    private fun toggleFavoriteSong(song: SongData) {
        val u = song.uri.toString()
        val existingIdx = savedFavorites.indexOfFirst { it.uri.toString() == u }
        if (existingIdx >= 0) {
            savedFavorites.removeAt(existingIdx)
        } else {
            savedFavorites.add(0, song)
        }
        saveFavoritesToPrefs()
        updateFavoriteIcon()
        renderSongList()
    }

    private fun toggleFavorite() {
        val song = activeSongs.getOrNull(currentSong) ?: return
        toggleFavoriteSong(song)
    }

    private fun updateFavoriteIcon() {
        val song = activeSongs.getOrNull(currentSong)
        val isFav = song != null && isSongFavorite(song)
        favButton.text = if (isFav) "♥" else "♡"
        favButton.setTextColor(if (isFav) Color.rgb(255, 95, 135) else Color.LTGRAY)
    }

    private fun updateFilterTabs() {
        filterAllBtn.background = rounded(if (currentTab == 0) purpleActive else btnInactive, 16)
        filterFavBtn.background = rounded(if (currentTab == 1) purpleActive else btnInactive, 16)
        filterOnlineBtn.background = rounded(if (currentTab == 2) purpleActive else btnInactive, 16)
    }

    private fun updateModeButtons() {
        shuffleButton.background = rounded(if (isShuffle) purpleActive else btnInactive, 20)
        shuffleButton.setTextColor(if (isShuffle) white else Color.LTGRAY)

        when (repeatMode) {
            0 -> {
                repeatButton.text = "↻"
                repeatButton.background = rounded(btnInactive, 20)
                repeatButton.setTextColor(Color.LTGRAY)
            }
            1 -> {
                repeatButton.text = "↻"
                repeatButton.background = rounded(purpleActive, 20)
                repeatButton.setTextColor(white)
            }
            2 -> {
                repeatButton.text = "↻1"
                repeatButton.background = rounded(purpleActive, 20)
                repeatButton.setTextColor(white)
            }
        }
    }

    private fun initEqualizer(sessionId: Int) {
        if (sessionId == 0) return
        try {
            equalizer?.release()
            equalizer = Equalizer(0, sessionId).apply { enabled = true }
        } catch (_: Exception) {}
    }

    private fun showEqualizerDialog() {
        if (equalizer == null) {
            val sessionId = player?.audioSessionId ?: 0
            if (sessionId != 0) initEqualizer(sessionId)
        }
        val eq = equalizer
        if (eq == null) {
            AlertDialog.Builder(this)
                .setTitle("Эквалайзер")
                .setMessage("Сначала включи любую песню, чтобы настроить звук.")
                .setPositiveButton("ОК", null)
                .show()
            return
        }

        try {
            val container = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(40, 24, 40, 20)
                setBackgroundColor(Color.rgb(22, 25, 48))
            }

            val presetsRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, 0, 20)
            }

            val bandSliders = mutableListOf<SeekBar>()
            val numBands = eq.numberOfBands.toInt()
            val minLevel = eq.bandLevelRange[0]
            val maxLevel = eq.bandLevelRange[1]
            val range = maxLevel - minLevel

            val presetNames = listOf("Обычный", "Бас", "Рок", "Поп")
            val presetCurves = listOf(
                listOf(0, 0, 0, 0, 0),
                listOf(800, 500, 0, -200, 200),
                listOf(600, 200, -200, 400, 700),
                listOf(-200, 400, 600, 300, -200)
            )

            presetNames.forEachIndexed { pIdx, pName ->
                val btn = TextView(this).apply {
                    text = pName
                    textSize = 11f
                    setTextColor(white)
                    gravity = Gravity.CENTER
                    typeface = Typeface.DEFAULT_BOLD
                    background = rounded(purpleActive, 14)
                    setPadding(8, 12, 8, 12)
                    setOnClickListener {
                        val curve = presetCurves[pIdx]
                        for (i in 0 until minOf(numBands, curve.size)) {
                            val target = curve[i].coerceIn(minLevel.toInt(), maxLevel.toInt()).toShort()
                            eq.setBandLevel(i.toShort(), target)
                            bandSliders.getOrNull(i)?.progress = target - minLevel
                        }
                    }
                }
                presetsRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(4, 0, 4, 0)
                })
            }
            container.addView(presetsRow)

            for (i in 0 until numBands) {
                val band = i.toShort()
                val freqHz = eq.getCenterFreq(band) / 1000
                val labelText = if (freqHz >= 1000) "${freqHz / 1000} кГц" else "$freqHz Гц"

                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, 10, 0, 10)
                }

                val freqLabel = TextView(this).apply {
                    text = labelText
                    textSize = 12f
                    setTextColor(Color.LTGRAY)
                }

                val slider = SeekBar(this).apply {
                    max = range
                    progress = eq.getBandLevel(band) - minLevel
                    progressDrawable?.setColorFilter(purpleActive, PorterDuff.Mode.SRC_IN)
                    thumb?.setColorFilter(white, PorterDuff.Mode.SRC_IN)
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                            if (fromUser) {
                                try { eq.setBandLevel(band, (p + minLevel).toShort()) } catch (_: Exception) {}
                            }
                        }
                        override fun onStartTrackingTouch(sb: SeekBar?) {}
                        override fun onStopTrackingTouch(sb: SeekBar?) {}
                    })
                }
                bandSliders.add(slider)

                row.addView(freqLabel, LinearLayout.LayoutParams(130, LinearLayout.LayoutParams.WRAP_CONTENT))
                row.addView(slider, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                container.addView(row)
            }

            AlertDialog.Builder(this)
                .setTitle("🎛 Эквалайзер SQ-Music")
                .setView(container)
                .setPositiveButton("ГОТОВО", null)
                .show()
        } catch (_: Exception) {}
    }

    private fun openFullPlayer() {
        listScreen.visibility = View.GONE
        playerScreen.visibility = View.VISIBLE
    }

    private fun closeFullPlayer() {
        playerScreen.visibility = View.GONE
        listScreen.visibility = View.VISIBLE
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (playerScreen.visibility == View.VISIBLE) closeFullPlayer() else super.onBackPressed()
    }

    private fun togglePlayPause() {
        player?.let {
            if (it.isPlaying) it.pause()
            else if (activeSongs.isNotEmpty()) {
                if (it.playbackState == Player.STATE_IDLE) playSong(currentSong, openPlayer = false)
                else it.play()
            }
        }
    }

    private fun playPrevious() {
        if (activeSongs.isEmpty()) return
        currentSong = if (isShuffle) activeSongs.indices.random() else (currentSong - 1 + activeSongs.size) % activeSongs.size
        playSong(currentSong, openPlayer = false)
    }

    private fun playNext(auto: Boolean = false) {
        if (activeSongs.isEmpty()) return
        if (auto && repeatMode == 0 && !isShuffle && currentSong == activeSongs.size - 1) {
            player?.pause()
            player?.seekTo(0)
            return
        }
        currentSong = if (isShuffle) activeSongs.indices.random() else (currentSong + 1) % activeSongs.size
        playSong(currentSong, openPlayer = false)
    }
    private fun formatTime(ms: Long): String {
        val totalSeconds = ms / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return String.format("%d:%02d", minutes, seconds)
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
        setStroke(1, Color.rgb(90, 100, 160))
    }

    private fun makeSideBtn(textValue: String, isPrimary: Boolean) = TextView(this).apply {
        text = textValue
        textSize = if (isPrimary) 18f else 17f
        setTextColor(if (isPrimary) Color.WHITE else Color.LTGRAY)
        gravity = Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD
        background = rounded(if (isPrimary) Color.rgb(65, 68, 115) else btnInactive, 20)
        setPadding(4, 18, 4, 18)
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(6, 0, 6, 0)
        }
    }

    private fun getRoundedBitmap(bitmap: Bitmap, cornerRadiusPx: Float): Bitmap {
        val output = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat())
        canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(bitmap, 0f, 0f, paint)
        return output
    }

    private fun createNoteBitmap(): Bitmap {
        val size = 200
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(65, 55, 125)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), 36f, 36f, paint)
        paint.color = Color.WHITE
        paint.textSize = 104f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("♫", size / 2f, size / 2f + 36f, paint)
        return bmp
    }

    private fun checkPermissionsAndLoad() {
        val needed = mutableListOf<String>()
        val audioPerm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

        if (ContextCompat.checkSelfPermission(this, audioPerm) != PackageManager.PERMISSION_GRANTED) {
            needed.add(audioPerm)
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (needed.isEmpty()) loadMusic()
        else ActivityCompat.requestPermissions(this, needed.toTypedArray(), 100)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val audioPerm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE
        if (ContextCompat.checkSelfPermission(this, audioPerm) == PackageManager.PERMISSION_GRANTED) {
            loadMusic()
        }
    }

    private fun loadMusic() {
        try {
            localSongs.clear()
            val uri = if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.DURATION
            )
            val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 30000"
            val cursor = contentResolver.query(uri, projection, selection, null, "${MediaStore.Audio.Media.TITLE} ASC")

            cursor?.use {
                val idCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)

                while (it.moveToNext()) {
                    val id = it.getLong(idCol)
                    val name = it.getString(titleCol) ?: "Без названия"
                    val rawArtist = it.getString(artistCol)
                    val artist = if (rawArtist.isNullOrBlank() || rawArtist == "<unknown>") "Неизвестный артист" else rawArtist
                    localSongs.add(SongData(ContentUris.withAppendedId(uri, id), name, artist, isOnline = false))
                }
            }
            if (currentTab == 0) trackCountText.text = "Найдено треков: ${localSongs.size}"
            renderSongList()
        } catch (_: Exception) {}
    }

    private fun fetchOnlineTracks(query: String) {
        isOnlineLoading = true
        if (currentTab == 2) renderSongList()

        Thread {
            val loadedList = mutableListOf<SongData>()
            try {
                val hosts = listOf(
                    "https://audius.co",
                    "https://audius.co",
                    "https://audius.co"
                )
                var responseText: String? = null
                var activeHost = hosts[0]

                for (host in hosts) {
                    try {
                        val apiUrl = if (query.isEmpty()) {
                            "$host/v1/tracks/trending?limit=30&app_name=SQMusic"
                        } else {
                            val encoded = URLEncoder.encode(query, "UTF-8")
                            "$host/v1/tracks/search?query=$encoded&limit=30&app_name=SQMusic"
                        }
                        val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 6000
                            readTimeout = 6000
                            requestMethod = "GET"
                        }
                        if (conn.responseCode == 200) {
                            responseText = conn.inputStream.bufferedReader().use { it.readText() }
                            activeHost = host
                            break
                        }
                    } catch (_: Exception) {}
                }

                if (responseText != null) {
                    val dataArr = JSONObject(responseText).optJSONArray("data") ?: JSONArray()
                    for (i in 0 until dataArr.length()) {
                        val item = dataArr.getJSONObject(i)
                        val trackId = item.optString("id")
                        val title = item.optString("title", "Без названия")
                        val userObj = item.optJSONObject("user")
                        val artist = userObj?.optString("name", "Неизвестный артист") ?: "Неизвестный артист"
                        val artObj = item.optJSONObject("artwork")
                        val artUrl = artObj?.optString("480x480")?.ifEmpty { artObj.optString("150x150") }

                        if (trackId.isNotEmpty()) {
                            val streamUri = Uri.parse("$activeHost/v1/tracks/$trackId/stream?app_name=SQMusic")
                            loadedList.add(SongData(streamUri, title, artist, isOnline = true, artworkUrl = artUrl))
                        }
                    }
                }
            } catch (_: Exception) {}

            runOnUiThread {
                isOnlineLoading = false
                onlineSongs.clear()
                onlineSongs.addAll(loadedList)
                if (currentTab == 2) renderSongList()
            }
        }.start()
    }

    private fun renderSongList() {
        list.removeAllViews()
        activeSongs.clear()

        if (currentTab == 2 && isOnlineLoading) {
            trackCountText.text = "Поиск в интернете..."
            list.addView(TextView(this).apply {
                text = "⏳ Загружаем треки из сети..."
                textSize = 15f
                setTextColor(purpleGlow)
                gravity = Gravity.CENTER
                setPadding(20, 80, 20, 20)
            })
            return
        }

                var sourceList: List<SongData> = when (currentTab) {
            0 -> localSongs
            1 -> savedFavorites
            else -> onlineSongs
        }

        if (currentTab != 2 && searchQuery.isNotEmpty()) {
            val q = searchQuery.lowercase()
            sourceList = sourceList.filter {
                it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
            }
        }

        activeSongs.addAll(sourceList)

        trackCountText.text = when (currentTab) {
            0 -> "На телефоне: ${activeSongs.size}"
            1 -> "В избранном: ${activeSongs.size}"
            else -> if (searchQuery.isEmpty()) "Топ онлайн: ${activeSongs.size}" else "Найдено онлайн: ${activeSongs.size}"
        }

        if (activeSongs.isEmpty()) {
            val emptyMsg = when {
                currentTab == 2 -> "Ничего не найдено.\nПроверьте интернет или измените запрос."
                searchQuery.isNotEmpty() -> "Ничего не найдено по запросу «$searchQuery»"
                currentTab == 1 -> "В избранном пока пусто.\nНажмите ♡ рядом с любым треком (на телефоне или онлайн)."
                else -> "Музыка на телефоне не найдена"
            }
            list.addView(TextView(this).apply {
                text = emptyMsg
                textSize = 15f
                setTextColor(Color.LTGRAY)
                gravity = Gravity.CENTER
                setPadding(20, 60, 20, 20)
            })
            return
        }

        activeSongs.forEachIndexed { index, song ->
            val uriStr = song.uri.toString()
            val isPlayingNow = uriStr == playingUriStr

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(16, 16, 18, 16)
                background = GradientDrawable().apply {
                    setColor(if (isPlayingNow) Color.rgb(46, 42, 88) else Color.rgb(30, 34, 64))
                    cornerRadius = 22f
                    setStroke(if (isPlayingNow) 2 else 1, if (isPlayingNow) purpleGlow else Color.rgb(75, 85, 140))
                }
            }

            val thumb = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageDrawable(defaultNote)
            }
            row.addView(thumb, LinearLayout.LayoutParams(96, 96).apply { setMargins(0, 0, 16, 0) })

            val infoCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val titlePrefix = when {
                isPlayingNow -> "▶  "
                song.isOnline -> "🌐 "
                else -> ""
            }
            val titleView = TextView(this).apply {
                text = "$titlePrefix${song.title}"
                textSize = 17f
                setTextColor(if (isPlayingNow) purpleGlow else Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
            }
            val artistView = TextView(this).apply {
                text = song.artist
                textSize = 14f
                setTextColor(Color.LTGRAY)
                maxLines = 1
                setPadding(0, 4, 0, 0)
            }
            infoCol.addView(titleView)
            infoCol.addView(artistView)
            row.addView(infoCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            val isFav = isSongFavorite(song)
            val heartBtn = TextView(this).apply {
                text = if (isFav) "♥" else "♡"
                textSize = 22f
                setTextColor(if (isFav) Color.rgb(255, 95, 135) else Color.GRAY)
                setPadding(14, 8, 6, 8)
                setOnClickListener { toggleFavoriteSong(song) }
            }
            row.addView(heartBtn)

            list.addView(row, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, 7, 0, 7)
            })

            Thread {
                try {
                    val bmp = loadSongBitmap(song, 160)
                    if (bmp != null) {
                        val roundedBmp = getRoundedBitmap(bmp, 28f)
                        runOnUiThread { thumb.setImageBitmap(roundedBmp) }
                    }
                } catch (_: Exception) {}
            }.start()

            row.setOnClickListener {
                currentSong = index
                playSong(index, openPlayer = true)
            }
        }
    }

    private fun loadSongBitmap(song: SongData, reqSize: Int): Bitmap? {
        return try {
            if (song.isOnline) {
                val urlStr = song.artworkUrl ?: return null
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                conn.inputStream.use { BitmapFactory.decodeStream(it) }
            } else if (Build.VERSION.SDK_INT >= 29) {
                contentResolver.loadThumbnail(song.uri, Size(reqSize, reqSize), null)
            } else {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(this, song.uri)
                val art = retriever.embeddedPicture
                retriever.release()
                if (art != null) BitmapFactory.decodeByteArray(art, 0, art.size) else null
            }
        } catch (_: Exception) {
            null
        }
    }
    private fun playSong(index: Int, openPlayer: Boolean) {
        val song = activeSongs.getOrNull(index) ?: return
        try {
            currentSong = index
            playingUriStr = song.uri.toString()

            player?.setMediaItem(MediaItem.fromUri(song.uri))
            player?.prepare()
            player?.play()

            songTitle.text = song.title
            songArtist.text = song.artist
            miniTitle.text = song.title
            miniArtist.text = song.artist
            miniPlayer.visibility = View.VISIBLE

            seekBar.progress = 0
            miniProgress.progress = 0
            currentTimeText.text = "0:00"
            updateFavoriteIcon()
            renderSongList()

            cover.setImageDrawable(defaultNote)
            miniCover.setImageDrawable(defaultNote)
            currentBitmap = defaultNoteBitmap

            Thread {
                val bmp = loadSongBitmap(song, 640)
                if (bmp != null) {
                    currentBitmap = bmp
                    val bigRounded = getRoundedBitmap(bmp, 48f)
                    val miniRounded = getRoundedBitmap(bmp, 22f)
                    runOnUiThread {
                        if (playingUriStr == song.uri.toString()) {
                            cover.setImageBitmap(bigRounded)
                            miniCover.setImageBitmap(miniRounded)
                            updateNotification()
                        }
                    }
                }
            }.start()

            if (openPlayer) openFullPlayer()
            updateNotification()
        } catch (_: Exception) {}
    }

    private fun setupMediaAndNotifications() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "Воспроизведение SQ-Music", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }

        mediaSession = MediaSession(this, "SqMusicSession").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { togglePlayPause() }
                override fun onPause() { togglePlayPause() }
                override fun onSkipToNext() { playNext() }
                override fun onSkipToPrevious() { playPrevious() }
            })
            isActive = true
        }

        val filter = IntentFilter().apply {
            addAction("SQWAZER_PREV")
            addAction("SQWAZER_PLAY_PAUSE")
            addAction("SQWAZER_NEXT")
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(actionReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(actionReceiver, filter)
        }
    }

    private fun updateNotification() {
        val song = activeSongs.getOrNull(currentSong) ?: return
        try {
            val isPlaying = player?.isPlaying == true
            val state = if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
            mediaSession?.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS)
                    .setState(state, player?.currentPosition ?: 0L, 1f)
                    .build()
            )

            val openIntent = PendingIntent.getActivity(
                this, 0, Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val prevIntent = PendingIntent.getBroadcast(
                this, 1, Intent("SQWAZER_PREV").setPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val playIntent = PendingIntent.getBroadcast(
                this, 2, Intent("SQWAZER_PLAY_PAUSE").setPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val nextIntent = PendingIntent.getBroadcast(
                this, 3, Intent("SQWAZER_NEXT").setPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val playIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play

            val builder = if (Build.VERSION.SDK_INT >= 26) {
                Notification.Builder(this, CHANNEL_ID)
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(this)
            }

            val notification = builder
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(song.title)
                .setContentText(song.artist)
                .setLargeIcon(currentBitmap ?: defaultNoteBitmap)
                .setContentIntent(openIntent)
                .setOngoing(isPlaying)
                .addAction(Notification.Action.Builder(android.R.drawable.ic_media_previous, "Назад", prevIntent).build())
                .addAction(Notification.Action.Builder(playIcon, "Пауза", playIntent).build())
                .addAction(Notification.Action.Builder(android.R.drawable.ic_media_next, "Вперёд", nextIntent).build())
                .setStyle(Notification.MediaStyle().setMediaSession(mediaSession?.sessionToken).setShowActionsInCompactView(0, 1, 2))
                .build()

            getSystemService(NotificationManager::class.java)?.notify(NOTIF_ID, notification)
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        handler.removeCallbacks(updateProgressTask)
        try { unregisterReceiver(actionReceiver) } catch (_: Exception) {}
        getSystemService(NotificationManager::class.java)?.cancel(NOTIF_ID)
        equalizer?.release()
        equalizer = null
        mediaSession?.release()
        player?.release()
        player = null
        super.onDestroy()
    }
}

