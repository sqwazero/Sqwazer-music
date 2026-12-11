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
import android.media.AudioManager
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
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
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
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class MainActivity : Activity() {
        private var player: ExoPlayer? = null
    private var equalizer: Equalizer? = null
    private lateinit var prefs: SharedPreferences
    private lateinit var audioManager: AudioManager

    private lateinit var rootContainer: FrameLayout
    private lateinit var bgImageView: ImageView
    private lateinit var bgDimOverlay: View

    private lateinit var listScreen: LinearLayout
    private lateinit var playerScreen: LinearLayout
    private lateinit var list: LinearLayout
    private lateinit var logoBadge: TextView
    private lateinit var musicBrandText: TextView
    private lateinit var menuBtn: TextView
    private lateinit var trackCountText: TextView
    private lateinit var searchBox: LinearLayout
    private lateinit var searchInput: EditText
    private lateinit var clearSearchBtn: TextView
    private lateinit var filterAllBtn: TextView
    private lateinit var filterFavBtn: TextView
    private lateinit var filterOnlineBtn: TextView
    private lateinit var backBtn: TextView
    private lateinit var nowPlayingLabel: TextView
    private lateinit var eqBtn: TextView
    private lateinit var outerGlow: View
    private lateinit var coverCard: FrameLayout
    private lateinit var titlePill: LinearLayout
    private lateinit var actionCapsule: LinearLayout
    private lateinit var listShortcutBtn: TextView
    private lateinit var eqShortcutBtn: TextView

    private lateinit var songTitle: TextView
    private lateinit var songArtist: TextView
    private lateinit var cover: ImageView
    private lateinit var playButton: TextView
    private lateinit var shuffleButton: TextView
    private lateinit var repeatButton: TextView
    private lateinit var favButton: TextView
    private lateinit var seekBar: SeekBar
    private lateinit var volumeBar: SeekBar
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

    private var currentTab = 0
    private var searchQuery = ""
    private var currentSong = 0
    private var playingUriStr: String? = null
    private var isOnlineLoading = false

    private var isShuffle = false
    private var repeatMode = 0

    private var bgDeep = Color.rgb(7, 5, 16)
    private var bgMid = Color.rgb(24, 11, 52)
    private val white = Color.WHITE
    private var neonPurple = Color.rgb(147, 51, 234)
    private var neonViolet = Color.rgb(192, 132, 252)
    private var darkPill = Color.rgb(19, 13, 38)
    private var btnDark = Color.rgb(26, 18, 50)

    private var mediaSession: MediaSession? = null
    private val CHANNEL_ID = "sq_music_channel"
    private val NOTIF_ID = 101
    private val PICK_BG_REQ = 202

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun View.attachSpringClick(scaleDown: Float = 0.94f, action: () -> Unit) {
        setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().cancel()
                    v.animate()
                        .scaleX(scaleDown)
                        .scaleY(scaleDown)
                        .setDuration(90)
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().cancel()
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(180)
                        .setInterpolator(OvershootInterpolator(1.6f))
                        .start()
                }
            }
            false
        }
        setOnClickListener { action() }
    }

    private fun animateTextSmooth(tv: TextView, newText: String) {
        if (tv.text.toString() == newText) return
        tv.animate().cancel()
        tv.animate()
            .alpha(0f)
            .setDuration(110)
            .withEndAction {
                tv.text = newText
                tv.animate().alpha(1f).setDuration(160).start()
            }
            .start()
    }

    private fun animateCoverSwap(iv: ImageView, applyImage: () -> Unit) {
        iv.animate().cancel()
        iv.animate()
            .alpha(0.35f)
            .scaleX(0.92f)
            .scaleY(0.92f)
            .setDuration(130)
            .withEndAction {
                applyImage()
                iv.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(220)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
            .start()
    }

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

        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        prefs = getSharedPreferences("sqwazer_prefs", Context.MODE_PRIVATE)
        loadSavedThemeColors()
        loadFavoritesFromPrefs()

        window.statusBarColor = bgDeep
        window.navigationBarColor = bgDeep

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
                    val targetScale = if (isPlaying) 1.0f else 0.94f
                    coverCard.animate()
                        .scaleX(targetScale)
                        .scaleY(targetScale)
                        .setDuration(260)
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                    updateNotification()
                }
            })
        }

        rootContainer = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(bgDeep, bgMid, bgDeep)
            )
        }

        bgImageView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
        }
        bgDimOverlay = View(this).apply {
            setBackgroundColor(Color.argb(145, Color.red(bgDeep), Color.green(bgDeep), Color.blue(bgDeep)))
            visibility = View.GONE
        }
        rootContainer.addView(bgImageView, FrameLayout.LayoutParams(-1, -1))
        rootContainer.addView(bgDimOverlay, FrameLayout.LayoutParams(-1, -1))

        listScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(16), dp(14), dp(10))
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), 0, dp(2), dp(12))
        }

        logoBadge = TextView(this).apply {
            text = "SQ"
            textSize = 20f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(neonViolet, neonPurple, Color.rgb(76, 29, 149))
            ).apply {
                cornerRadius = dp(14).toFloat()
                setStroke(dp(2), white)
            }
        }
        topBar.addView(logoBadge, LinearLayout.LayoutParams(dp(46), dp(46)).apply { setMargins(0, 0, dp(10), 0) })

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
        musicBrandText = TextView(this).apply {
            text = "Music"
            textSize = 24f
            setTextColor(neonViolet)
            typeface = Typeface.DEFAULT_BOLD
        }
        brandRow.addView(musicBrandText)
        brandCol.addView(brandRow)

        trackCountText = TextView(this).apply {
            text = "Загрузка медиатеки..."
            textSize = 13f
            setTextColor(Color.rgb(200, 195, 225))
        }
        brandCol.addView(trackCountText)
        topBar.addView(brandCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        menuBtn = TextView(this).apply {
            text = "⋮"
            textSize = 26f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(neonPurple, bgMid)
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(2), neonViolet)
            }
            attachSpringClick(0.90f) { showSettingsDialog() }
        }
        topBar.addView(menuBtn, LinearLayout.LayoutParams(dp(48), dp(48)))
        listScreen.addView(topBar)


        searchBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(4), dp(8), dp(4))
            background = neonPill(darkPill, dp(18), neonPurple, dp(2))
        }
        searchBox.addView(TextView(this).apply {
            text = "🔍"
            textSize = 18f
            setPadding(0, 0, dp(8), 0)
        })
        searchInput = EditText(this).apply {
            hint = "Поиск музыки (телефон и онлайн)..."
            setHintTextColor(Color.rgb(160, 155, 190))
            setTextColor(white)
            textSize = 16f
            background = null
            isSingleLine = true
            setPadding(0, dp(10), 0, dp(10))
        }
        searchBox.addView(searchInput, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        clearSearchBtn = TextView(this).apply {
            text = "✕"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(neonViolet)
            gravity = Gravity.CENTER
            visibility = View.GONE
            attachSpringClick(0.88f) { searchInput.setText("") }
        }
        searchBox.addView(clearSearchBtn, LinearLayout.LayoutParams(dp(42), dp(42)))
        listScreen.addView(searchBox, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, 0, 0, dp(10))
        })

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString()?.trim() ?: ""
                if (searchQuery.isEmpty() && clearSearchBtn.visibility == View.VISIBLE) {
                    clearSearchBtn.animate().alpha(0f).scaleX(0.7f).scaleY(0.7f).setDuration(140)
                        .withEndAction { clearSearchBtn.visibility = View.GONE }.start()
                } else if (searchQuery.isNotEmpty() && clearSearchBtn.visibility != View.VISIBLE) {
                    clearSearchBtn.alpha = 0f
                    clearSearchBtn.scaleX = 0.7f
                    clearSearchBtn.scaleY = 0.7f
                    clearSearchBtn.visibility = View.VISIBLE
                    clearSearchBtn.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(160).start()
                }

                if (currentTab == 2) {
                    onlineSearchRunnable?.let { handler.removeCallbacks(it) }
                    onlineSearchRunnable = Runnable { fetchOnlineTracks(searchQuery) }
                    handler.postDelayed(onlineSearchRunnable!!, 500)
                } else {
                    renderSongList(animated = false)
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }
        filterAllBtn = TextView(this).apply {
            text = "ВСЕ ТРЕКИ"
            textSize = 13f
            setTextColor(white)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = neonPill(neonPurple, dp(16), neonViolet, dp(2))
            setPadding(0, dp(14), 0, dp(14))
            attachSpringClick(0.95f) {
                if (currentTab != 0) {
                    currentTab = 0
                    updateFilterTabs()
                    renderSongList(animated = true)
                }
            }
        }
        filterFavBtn = TextView(this).apply {
            text = "♥ ИЗБРАННОЕ"
            textSize = 13f
            setTextColor(white)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = neonPill(btnDark, dp(16), neonPurple, dp(1))
            setPadding(0, dp(14), 0, dp(14))
            attachSpringClick(0.95f) {
                if (currentTab != 1) {
                    currentTab = 1
                    updateFilterTabs()
                    renderSongList(animated = true)
                }
            }
        }
        filterOnlineBtn = TextView(this).apply {
            text = "🌐 ОНЛАЙН"
            textSize = 13f
            setTextColor(white)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = neonPill(btnDark, dp(16), neonPurple, dp(1))
            setPadding(0, dp(14), 0, dp(14))
            attachSpringClick(0.95f) {
                if (currentTab != 2) {
                    currentTab = 2
                    updateFilterTabs()
                    if (onlineSongs.isEmpty() || searchQuery.isNotEmpty()) {
                        fetchOnlineTracks(searchQuery)
                    } else {
                        renderSongList(animated = true)
                    }
                }
            }
        }
        filterRow.addView(filterAllBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(0, 0, dp(4), 0) })
        filterRow.addView(filterFavBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
        filterRow.addView(filterOnlineBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(4), 0, 0, 0) })
        listScreen.addView(filterRow)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this)
        scroll.addView(list)
        listScreen.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        miniPlayer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = neonPill(darkPill, dp(22), neonViolet, dp(2))
            visibility = View.GONE
            attachSpringClick(0.97f) { openFullPlayer() }
        }

        miniProgress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            progressDrawable?.setColorFilter(neonViolet, PorterDuff.Mode.SRC_IN)
            setPadding(dp(14), 0, dp(14), 0)
        }
        miniPlayer.addView(miniProgress, LinearLayout.LayoutParams(-1, dp(4)))

        val miniContent = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(12))
        }

        miniCover = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageDrawable(defaultNote)
        }
        miniContent.addView(miniCover, LinearLayout.LayoutParams(dp(54), dp(54)).apply { setMargins(0, 0, dp(12), 0) })

        val miniTextCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        miniTitle = TextView(this).apply {
            text = "Не выбрано"
            textSize = 17f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
        }
        miniArtist = TextView(this).apply {
            text = "SQ-Music"
            textSize = 14f
            setTextColor(neonViolet)
            maxLines = 1
        }
        miniTextCol.addView(miniTitle)
        miniTextCol.addView(miniArtist)
        miniContent.addView(miniTextCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        miniPlayButton = TextView(this).apply {
            text = "▶"
            textSize = 24f
            setTextColor(white)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(neonViolet, neonPurple)
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(2), white)
            }
            attachSpringClick(0.88f) { togglePlayPause() }
        }
        miniContent.addView(miniPlayButton, LinearLayout.LayoutParams(dp(56), dp(56)).apply { setMargins(dp(10), 0, 0, 0) })
        miniPlayer.addView(miniContent)

        listScreen.addView(miniPlayer, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, dp(8), 0, 0)
        })

        playerScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(14))
            visibility = View.GONE
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val playerTopBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        backBtn = TextView(this).apply {
            text = "⌄"
            textSize = 26f
            setTextColor(neonViolet)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(btnDark)
                setStroke(dp(2), neonPurple)
            }
            attachSpringClick(0.88f) { closeFullPlayer() }
        }
        nowPlayingLabel = TextView(this).apply {
            text = "СЕЙЧАС ИГРАЕТ"
            textSize = 15f
            letterSpacing = 0.08f
            setTextColor(neonViolet)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        eqBtn = TextView(this).apply {
            text = "⋮"
            textSize = 26f
            setTextColor(neonViolet)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(btnDark)
                setStroke(dp(2), neonPurple)
            }
            attachSpringClick(0.88f) { showEqualizerDialog() }
        }

        playerTopBar.addView(backBtn, LinearLayout.LayoutParams(dp(48), dp(48)))
        playerTopBar.addView(nowPlayingLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        playerTopBar.addView(eqBtn, LinearLayout.LayoutParams(dp(48), dp(48)))
        playerScreen.addView(playerTopBar, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT))
        val coverWrapper = FrameLayout(this).apply {
            outerGlow = View(this@MainActivity).apply {
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(Color.argb(105, Color.red(neonPurple), Color.green(neonPurple), Color.blue(neonPurple)),
                        Color.argb(55, Color.red(neonViolet), Color.green(neonViolet), Color.blue(neonViolet)))
                ).apply {
                    cornerRadius = dp(34).toFloat()
                }
            }
            addView(outerGlow, FrameLayout.LayoutParams(dp(268), dp(268), Gravity.CENTER))

            coverCard = FrameLayout(this@MainActivity).apply {
                background = GradientDrawable().apply {
                    setColor(darkPill)
                    cornerRadius = dp(28).toFloat()
                    setStroke(dp(2), neonViolet)
                }
                setPadding(dp(4), dp(4), dp(4), dp(4))
            }
            cover = ImageView(this@MainActivity).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageDrawable(defaultNote)
            }
            coverCard.addView(cover, FrameLayout.LayoutParams(-1, -1))
            addView(coverCard, FrameLayout.LayoutParams(dp(254), dp(254), Gravity.CENTER))
        }
        playerScreen.addView(coverWrapper, LinearLayout.LayoutParams(-1, 0, 1f))

        titlePill = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(14), dp(18), dp(14))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(darkPill, bgMid, darkPill)
            ).apply {
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), neonPurple)
            }
        }
        songTitle = TextView(this).apply {
            text = "Выбери песню"
            textSize = 21f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
        }
        songArtist = TextView(this).apply {
            text = "SQ-Music"
            textSize = 15f
            setTextColor(neonViolet)
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(0, dp(3), 0, 0)
        }
        titlePill.addView(songTitle)
        titlePill.addView(songArtist)
        playerScreen.addView(titlePill, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, dp(4), 0, dp(10))
        })

        seekBar = SeekBar(this).apply {
            progressDrawable?.setColorFilter(neonPurple, PorterDuff.Mode.SRC_IN)
            thumb?.setColorFilter(neonViolet, PorterDuff.Mode.SRC_IN)
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        playerScreen.addView(seekBar, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT))

        val timeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), 0, dp(12), dp(8))
        }
        currentTimeText = TextView(this).apply {
            text = "0:00"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(200, 190, 230))
        }
        totalTimeText = TextView(this).apply {
            text = "0:00"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(200, 190, 230))
            gravity = Gravity.END
        }
        timeRow.addView(currentTimeText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        timeRow.addView(totalTimeText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        playerScreen.addView(timeRow, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT))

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
            setPadding(0, dp(2), 0, dp(14))
        }

        shuffleButton = makeSquareBtn("⇄", false).apply {
            textSize = 21f
            attachSpringClick(0.88f) {
                isShuffle = !isShuffle
                updateModeButtons()
            }
        }
        val prevBtn = makeSquareBtn("⏮", true).apply {
            textSize = 24f
            attachSpringClick(0.88f) { playPrevious() }
        }

        playButton = TextView(this).apply {
            text = "▶"
            textSize = 32f
            setTextColor(white)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(neonViolet, neonPurple, bgMid)
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(3), white)
            }
            attachSpringClick(0.88f) { togglePlayPause() }
        }

        val nextBtn = makeSquareBtn("⏭", true).apply {
            textSize = 24f
            attachSpringClick(0.88f) { playNext() }
        }
        repeatButton = makeSquareBtn("↻", false).apply {
            textSize = 21f
            attachSpringClick(0.88f) {
                repeatMode = (repeatMode + 1) % 3
                updateModeButtons()
            }
        }

        controls.addView(shuffleButton, LinearLayout.LayoutParams(dp(48), dp(48)).apply { setMargins(dp(4), 0, dp(4), 0) })
        controls.addView(prevBtn, LinearLayout.LayoutParams(dp(58), dp(58)).apply { setMargins(dp(6), 0, dp(8), 0) })
        controls.addView(playButton, LinearLayout.LayoutParams(dp(78), dp(78)).apply { setMargins(dp(6), 0, dp(6), 0) })
        controls.addView(nextBtn, LinearLayout.LayoutParams(dp(58), dp(58)).apply { setMargins(dp(8), 0, dp(6), 0) })
        controls.addView(repeatButton, LinearLayout.LayoutParams(dp(48), dp(48)).apply { setMargins(dp(4), 0, dp(4), 0) })
        playerScreen.addView(controls)

        actionCapsule = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(bgMid, darkPill, bgMid)
            ).apply {
                cornerRadius = dp(26).toFloat()
                setStroke(dp(1), neonPurple)
            }
        }

        favButton = TextView(this).apply {
            text = "♡"
            textSize = 28f
            setTextColor(neonViolet)
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(6))
            attachSpringClick(0.85f) { toggleFavorite() }
        }
        listShortcutBtn = TextView(this).apply {
            text = "≡+"
            textSize = 26f
            setTextColor(white)
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(6))
            attachSpringClick(0.88f) { closeFullPlayer() }
        }
        eqShortcutBtn = TextView(this).apply {
            text = "🎛"
            textSize = 24f
            setTextColor(white)
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(6))
            attachSpringClick(0.88f) { showEqualizerDialog() }
        }

        actionCapsule.addView(favButton, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        actionCapsule.addView(listShortcutBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        actionCapsule.addView(eqShortcutBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        playerScreen.addView(actionCapsule, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, 0, 0, dp(10))
        })

        val volumeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(8), dp(4))
        }
        volumeRow.addView(TextView(this).apply { text = "🔈"; textSize = 18f; setTextColor(Color.LTGRAY) })

        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        volumeBar = SeekBar(this).apply {
            max = maxVol
            progress = curVol
            progressDrawable?.setColorFilter(neonPurple, PorterDuff.Mode.SRC_IN)
            thumb?.setColorFilter(neonViolet, PorterDuff.Mode.SRC_IN)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        volumeRow.addView(volumeBar, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(dp(8), 0, dp(8), 0)
        })
        volumeRow.addView(TextView(this).apply { text = "🔊"; textSize = 18f; setTextColor(Color.LTGRAY) })
        playerScreen.addView(volumeRow, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT))

        rootContainer.addView(listScreen, FrameLayout.LayoutParams(-1, -1))
        rootContainer.addView(playerScreen, FrameLayout.LayoutParams(-1, -1))

        setContentView(rootContainer)
        loadSavedBackgroundImage()
        handler.post(updateProgressTask)
        checkPermissionsAndLoad()
    }

    private fun showSettingsDialog() {
        var dialog: AlertDialog? = null
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
            setBackgroundColor(bgMid)
        }

        val title = TextView(this).apply {
            text = "⚙ Настройки SQ-Music"
            textSize = 20f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(16))
        }
        container.addView(title)

        fun makeMenuOption(label: String, isAccent: Boolean, onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                textSize = 16f
                setTextColor(white)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                background = if (isAccent) {
                    GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        intArrayOf(neonPurple, bgMid)
                    ).apply {
                        cornerRadius = dp(18).toFloat()
                        setStroke(dp(2), neonViolet)
                    }
                } else {
                    neonPill(btnDark, dp(18), neonPurple, dp(1))
                }
                setPadding(dp(16), dp(16), dp(16), dp(16))
                attachSpringClick(0.95f) {
                    dialog?.dismiss()
                    onClick()
                }
            }
        }

        val scanOpt = makeMenuOption("↻  Сканировать музыку", false) {
            checkPermissionsAndLoad()
        }
        val bgOpt = makeMenuOption("🖼  Выбрать фото на фон", true) {
            val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "image/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivityForResult(Intent.createChooser(intent, "Выбери фото для фона"), PICK_BG_REQ)
        }
        val resetOpt = makeMenuOption("🌌  Стандартный неоновый фон", false) {
            resetBackgroundToDefault()
        }

        container.addView(scanOpt, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, dp(10)) })
        container.addView(bgOpt, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, dp(10)) })
        container.addView(resetOpt, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT))

        dialog = AlertDialog.Builder(this)
            .setView(container)
            .create()
        dialog.show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PICK_BG_REQ && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            Thread {
                try {
                    val rawBmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return@Thread
                    val maxDim = 1280
                    val scale = minOf(1f, maxDim.toFloat() / maxOf(rawBmp.width, rawBmp.height))
                    val finalBmp = if (scale < 1f) {
                        Bitmap.createScaledBitmap(rawBmp, (rawBmp.width * scale).toInt(), (rawBmp.height * scale).toInt(), true)
                    } else rawBmp

                    val file = File(filesDir, "custom_bg.jpg")
                    FileOutputStream(file).use { out ->
                        finalBmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
                    }

                    val dominantColor = extractDominantColor(finalBmp)
                    runOnUiThread {
                        bgImageView.alpha = 0f
                        bgDimOverlay.alpha = 0f
                        bgImageView.setImageBitmap(finalBmp)
                        bgImageView.visibility = View.VISIBLE
                        bgDimOverlay.visibility = View.VISIBLE
                        bgImageView.animate().alpha(1f).setDuration(350).start()
                        bgDimOverlay.animate().alpha(1f).setDuration(350).start()
                        applyThemeFromColor(dominantColor, save = true)
                    }
                } catch (_: Exception) {}
            }.start()
        }
    }

    private fun extractDominantColor(bmp: Bitmap): Int {
        val small = Bitmap.createScaledBitmap(bmp, 40, 40, true)
        val buckets = mutableMapOf<Int, Int>()
        val hsv = FloatArray(3)
        var bestFallback = Color.rgb(147, 51, 234)
        var bestFallbackScore = -1f

        for (x in 0 until small.width) {
            for (y in 0 until small.height) {
                val px = small.getPixel(x, y)
                Color.colorToHSV(px, hsv)
                val sat = hsv[1]
                val valB = hsv[2]
                val score = sat * 2f + valB
                if (score > bestFallbackScore && valB > 0.15f) {
                    bestFallbackScore = score
                    bestFallback = px
                }
                if (sat > 0.22f && valB in 0.18f..0.95f) {
                    val qHue = ((hsv[0] / 15f).toInt() * 15).coerceIn(0, 345)
                    val qSat = (((sat * 4).toInt()) / 4f).coerceIn(0.35f, 0.95f)
                    val qVal = (((valB * 4).toInt()) / 4f).coerceIn(0.45f, 0.92f)
                    val quantized = Color.HSVToColor(floatArrayOf(qHue.toFloat(), qSat, qVal))
                    buckets[quantized] = (buckets[quantized] ?: 0) + 1
                }
            }
        }
        return buckets.maxByOrNull { it.value }?.key ?: bestFallback
    }
    private fun applyThemeFromColor(baseColor: Int, save: Boolean) {
        val hsv = FloatArray(3)
        Color.colorToHSV(baseColor, hsv)
        val hue = hsv[0]
        val sat = hsv[1].coerceIn(0.35f, 0.90f)

        neonPurple = Color.HSVToColor(floatArrayOf(hue, sat, 0.78f))
        neonViolet = Color.HSVToColor(floatArrayOf(hue, (sat * 0.65f).coerceIn(0.20f, 0.75f), 0.98f))
        bgDeep = Color.HSVToColor(floatArrayOf(hue, (sat * 0.85f).coerceIn(0.30f, 0.90f), 0.08f))
        bgMid = Color.HSVToColor(floatArrayOf(hue, (sat * 0.80f).coerceIn(0.25f, 0.85f), 0.22f))
        val pillBase = Color.HSVToColor(floatArrayOf(hue, sat * 0.75f, 0.15f))
        darkPill = Color.argb(215, Color.red(pillBase), Color.green(pillBase), Color.blue(pillBase))
        val btnBase = Color.HSVToColor(floatArrayOf(hue, sat * 0.75f, 0.20f))
        btnDark = Color.argb(225, Color.red(btnBase), Color.green(btnBase), Color.blue(btnBase))

        if (save) {
            prefs.edit().putInt("theme_base_color", baseColor).apply()
        }
        refreshUiColors()
    }

    private fun resetBackgroundToDefault() {
        val file = File(filesDir, "custom_bg.jpg")
        if (file.exists()) file.delete()
        prefs.edit().remove("theme_base_color").apply()

        bgImageView.setImageDrawable(null)
        bgImageView.visibility = View.GONE
        bgDimOverlay.visibility = View.GONE

        bgDeep = Color.rgb(7, 5, 16)
        bgMid = Color.rgb(24, 11, 52)
        neonPurple = Color.rgb(147, 51, 234)
        neonViolet = Color.rgb(192, 132, 252)
        darkPill = Color.rgb(19, 13, 38)
        btnDark = Color.rgb(26, 18, 50)
        refreshUiColors()
    }

    private fun loadSavedThemeColors() {
        if (prefs.contains("theme_base_color")) {
            val savedBase = prefs.getInt("theme_base_color", Color.rgb(147, 51, 234))
            val hsv = FloatArray(3)
            Color.colorToHSV(savedBase, hsv)
            val hue = hsv[0]
            val sat = hsv[1].coerceIn(0.35f, 0.90f)

            neonPurple = Color.HSVToColor(floatArrayOf(hue, sat, 0.78f))
            neonViolet = Color.HSVToColor(floatArrayOf(hue, (sat * 0.65f).coerceIn(0.20f, 0.75f), 0.98f))
            bgDeep = Color.HSVToColor(floatArrayOf(hue, (sat * 0.85f).coerceIn(0.30f, 0.90f), 0.08f))
            bgMid = Color.HSVToColor(floatArrayOf(hue, (sat * 0.80f).coerceIn(0.25f, 0.85f), 0.22f))
            val pillBase = Color.HSVToColor(floatArrayOf(hue, sat * 0.75f, 0.15f))
            darkPill = Color.argb(215, Color.red(pillBase), Color.green(pillBase), Color.blue(pillBase))
            val btnBase = Color.HSVToColor(floatArrayOf(hue, sat * 0.75f, 0.20f))
            btnDark = Color.argb(225, Color.red(btnBase), Color.green(btnBase), Color.blue(btnBase))
        }
    }

    private fun loadSavedBackgroundImage() {
        val file = File(filesDir, "custom_bg.jpg")
        if (file.exists()) {
            val bmp = BitmapFactory.decodeFile(file.absolutePath)
            if (bmp != null) {
                bgImageView.setImageBitmap(bmp)
                bgImageView.visibility = View.VISIBLE
                bgDimOverlay.visibility = View.VISIBLE
            }
        }
        refreshUiColors()
    }

    private fun refreshUiColors() {
        window.statusBarColor = bgDeep
        window.navigationBarColor = bgDeep

        rootContainer.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(bgDeep, bgMid, bgDeep)
        )
        bgDimOverlay.setBackgroundColor(Color.argb(145, Color.red(bgDeep), Color.green(bgDeep), Color.blue(bgDeep)))

        logoBadge.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(neonViolet, neonPurple, bgMid)
        ).apply {
            cornerRadius = dp(14).toFloat()
            setStroke(dp(2), white)
        }
        musicBrandText.setTextColor(neonViolet)

        menuBtn.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(neonPurple, bgMid)
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke(dp(2), neonViolet)
        }

        searchBox.background = neonPill(darkPill, dp(18), neonPurple, dp(2))
        clearSearchBtn.setTextColor(neonViolet)
        updateFilterTabs()

        miniPlayer.background = neonPill(darkPill, dp(22), neonViolet, dp(2))
        miniProgress.progressDrawable?.setColorFilter(neonViolet, PorterDuff.Mode.SRC_IN)
        miniArtist.setTextColor(neonViolet)
        miniPlayButton.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(neonViolet, neonPurple)
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke(dp(2), white)
        }

        backBtn.setTextColor(neonViolet)
        backBtn.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(btnDark)
            setStroke(dp(2), neonPurple)
        }
        nowPlayingLabel.setTextColor(neonViolet)
        eqBtn.setTextColor(neonViolet)
        eqBtn.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(btnDark)
            setStroke(dp(2), neonPurple)
        }

        outerGlow.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.argb(105, Color.red(neonPurple), Color.green(neonPurple), Color.blue(neonPurple)),
                Color.argb(55, Color.red(neonViolet), Color.green(neonViolet), Color.blue(neonViolet)))
        ).apply {
            cornerRadius = dp(34).toFloat()
        }
        coverCard.background = GradientDrawable().apply {
            setColor(darkPill)
            cornerRadius = dp(28).toFloat()
            setStroke(dp(2), neonViolet)
        }
        titlePill.background = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(darkPill, bgMid, darkPill)
        ).apply {
            cornerRadius = dp(22).toFloat()
            setStroke(dp(1), neonPurple)
        }
        songArtist.setTextColor(neonViolet)

        seekBar.progressDrawable?.setColorFilter(neonPurple, PorterDuff.Mode.SRC_IN)
        seekBar.thumb?.setColorFilter(neonViolet, PorterDuff.Mode.SRC_IN)
        volumeBar.progressDrawable?.setColorFilter(neonPurple, PorterDuff.Mode.SRC_IN)
        volumeBar.thumb?.setColorFilter(neonViolet, PorterDuff.Mode.SRC_IN)

        playButton.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(neonViolet, neonPurple, bgMid)
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke(dp(3), white)
        }
        actionCapsule.background = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(bgMid, darkPill, bgMid)
        ).apply {
            cornerRadius = dp(26).toFloat()
            setStroke(dp(1), neonPurple)
        }

        defaultNoteBitmap = createNoteBitmap()
        defaultNote = BitmapDrawable(resources, defaultNoteBitmap)
        if (currentBitmap == null || playingUriStr == null) {
            cover.setImageDrawable(defaultNote)
            miniCover.setImageDrawable(defaultNote)
        }

        updateModeButtons()
        updateFavoriteIcon()
        renderSongList(animated = false)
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
        renderSongList(animated = false)
    }

    private fun toggleFavorite() {
        val song = activeSongs.getOrNull(currentSong) ?: return
        toggleFavoriteSong(song)
    }

    private fun updateFavoriteIcon() {
        val song = activeSongs.getOrNull(currentSong)
        val isFav = song != null && isSongFavorite(song)
        favButton.text = if (isFav) "♥" else "♡"
        favButton.setTextColor(if (isFav) Color.rgb(255, 85, 145) else neonViolet)
    }

    private fun updateFilterTabs() {
        val tabs = listOf(filterAllBtn, filterFavBtn, filterOnlineBtn)
        tabs.forEachIndexed { index, btn ->
            val isSelected = currentTab == index
            btn.background = if (isSelected) neonPill(neonPurple, dp(16), neonViolet, dp(2)) else neonPill(btnDark, dp(16), neonPurple, dp(1))
            val targetScale = if (isSelected) 1.02f else 0.98f
            btn.animate().scaleX(targetScale).scaleY(targetScale).setDuration(180).start()
        }
    }

    private fun updateModeButtons() {
        shuffleButton.background = if (isShuffle) neonPill(neonPurple, dp(16), neonViolet, dp(2)) else neonPill(btnDark, dp(16), neonPurple, dp(1))
        shuffleButton.setTextColor(if (isShuffle) white else neonViolet)

        when (repeatMode) {
            0 -> {
                repeatButton.text = "↻"
                repeatButton.background = neonPill(btnDark, dp(16), neonPurple, dp(1))
                repeatButton.setTextColor(neonViolet)
            }
            1 -> {
                repeatButton.text = "↻"
                repeatButton.background = neonPill(neonPurple, dp(16), neonViolet, dp(2))
                repeatButton.setTextColor(white)
            }
            2 -> {
                repeatButton.text = "↻1"
                repeatButton.background = neonPill(neonPurple, dp(16), neonViolet, dp(2))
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
                setPadding(dp(20), dp(14), dp(20), dp(12))
                setBackgroundColor(bgMid)
            }

            val presetsRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, 0, dp(12))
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
                    textSize = 13f
                    setTextColor(white)
                    gravity = Gravity.CENTER
                    typeface = Typeface.DEFAULT_BOLD
                    background = neonPill(neonPurple, dp(12), neonViolet, dp(1))
                    setPadding(dp(4), dp(10), dp(4), dp(10))
                    attachSpringClick(0.92f) {
                        val curve = presetCurves[pIdx]
                        for (i in 0 until minOf(numBands, curve.size)) {
                            val target = curve[i].coerceIn(minLevel.toInt(), maxLevel.toInt()).toShort()
                            eq.setBandLevel(i.toShort(), target)
                            bandSliders.getOrNull(i)?.progress = target - minLevel
                        }
                    }
                }
                presetsRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(dp(3), 0, dp(3), 0)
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
                    setPadding(0, dp(6), 0, dp(6))
                }

                val freqLabel = TextView(this).apply {
                    text = labelText
                    textSize = 13f
                    setTextColor(Color.LTGRAY)
                }

                val slider = SeekBar(this).apply {
                    max = range
                    progress = eq.getBandLevel(band) - minLevel
                    progressDrawable?.setColorFilter(neonPurple, PorterDuff.Mode.SRC_IN)
                    thumb?.setColorFilter(neonViolet, PorterDuff.Mode.SRC_IN)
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

                row.addView(freqLabel, LinearLayout.LayoutParams(dp(64), LinearLayout.LayoutParams.WRAP_CONTENT))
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
        volumeBar.progress = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (playerScreen.visibility == View.VISIBLE) return

        val screenH = rootContainer.height.takeIf { it > 0 }?.toFloat()
            ?: resources.displayMetrics.heightPixels.toFloat()

        playerScreen.animate().cancel()
        listScreen.animate().cancel()

        playerScreen.alpha = 0f
        playerScreen.translationY = screenH * 0.24f
        playerScreen.visibility = View.VISIBLE

        playerScreen.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(330)
            .setInterpolator(DecelerateInterpolator(1.6f))
            .start()

        listScreen.animate()
            .alpha(0f)
            .scaleX(0.95f)
            .scaleY(0.95f)
            .setDuration(240)
            .withEndAction {
                if (playerScreen.visibility == View.VISIBLE) {
                    listScreen.visibility = View.GONE
                    listScreen.alpha = 1f
                    listScreen.scaleX = 1f
                    listScreen.scaleY = 1f
                }
            }
            .start()
    }

    private fun closeFullPlayer() {
        if (playerScreen.visibility != View.VISIBLE) return

        val screenH = rootContainer.height.takeIf { it > 0 }?.toFloat()
            ?: resources.displayMetrics.heightPixels.toFloat()

        playerScreen.animate().cancel()
        listScreen.animate().cancel()

        listScreen.visibility = View.VISIBLE
        listScreen.alpha = 0f
        listScreen.scaleX = 0.96f
        listScreen.scaleY = 0.96f

        listScreen.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(290)
            .setInterpolator(DecelerateInterpolator())
            .start()

        playerScreen.animate()
            .alpha(0f)
            .translationY(screenH * 0.24f)
            .setDuration(240)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                playerScreen.visibility = View.GONE
                playerScreen.alpha = 1f
                playerScreen.translationY = 0f
            }
            .start()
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

    private fun neonPill(bgColor: Int, radius: Int, borderColor: Int, strokeWidth: Int = 1) = GradientDrawable().apply {
        setColor(bgColor)
        cornerRadius = radius.toFloat()
        setStroke(strokeWidth, borderColor)
    }

    private fun makeSquareBtn(textValue: String, isPrimary: Boolean) = TextView(this).apply {
        text = textValue
        textSize = if (isPrimary) 24f else 21f
        setTextColor(if (isPrimary) Color.WHITE else neonViolet)
        gravity = Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD
        background = neonPill(btnDark, dp(16), if (isPrimary) neonViolet else neonPurple, if (isPrimary) dp(2) else dp(1))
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
            color = bgMid
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), 36f, 36f, paint)
        paint.color = neonViolet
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
            renderSongList(animated = true)
        } catch (_: Exception) {}
    }

    private fun fetchOnlineTracks(query: String) {
        isOnlineLoading = true
        if (currentTab == 2) renderSongList(animated = false)

        Thread {
            val loadedList = mutableListOf<SongData>()
            try {
                val baseHost = "https://" + "api.audius.co"
                val apiUrl = if (query.isEmpty()) {
                    "$baseHost/v1/tracks/trending?limit=30&app_name=SQMusic"
                } else {
                    val encoded = URLEncoder.encode(query, "UTF-8")
                    "$baseHost/v1/tracks/search?query=$encoded&limit=30&app_name=SQMusic"
                }

                val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "SQ-Music/1.0")
                }

                if (conn.responseCode == 200) {
                    val responseText = conn.inputStream.bufferedReader().use { it.readText() }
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
                            val streamUri = Uri.parse("$baseHost/v1/tracks/$trackId/stream?app_name=SQMusic")
                            loadedList.add(SongData(streamUri, title, artist, isOnline = true, artworkUrl = artUrl))
                        }
                    }
                }
            } catch (_: Exception) {}

            runOnUiThread {
                isOnlineLoading = false
                onlineSongs.clear()
                onlineSongs.addAll(loadedList)
                if (currentTab == 2) renderSongList(animated = true)
            }
        }.start()
    }


    private fun renderSongList(animated: Boolean = false) {
        list.removeAllViews()
        activeSongs.clear()

        if (currentTab == 2 && isOnlineLoading) {
            trackCountText.text = "Поиск в интернете..."
            list.addView(TextView(this).apply {
                text = "⏳ Загружаем треки из сети..."
                textSize = 16f
                setTextColor(neonViolet)
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(40), dp(16), dp(16))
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
                currentTab == 1 -> "В избранном пока пусто.\nНажмите ♡ рядом с любым треком."
                else -> "Музыка на телефоне не найдена"
            }
            list.addView(TextView(this).apply {
                text = emptyMsg
                textSize = 16f
                setTextColor(Color.LTGRAY)
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(36), dp(16), dp(16))
            })
            return
        }

        activeSongs.forEachIndexed { index, song ->
            val uriStr = song.uri.toString()
            val isPlayingNow = uriStr == playingUriStr

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(12), dp(10), dp(12))
                background = GradientDrawable().apply {
                    setColor(if (isPlayingNow) bgMid else darkPill)
                    cornerRadius = dp(18).toFloat()
                    setStroke(if (isPlayingNow) dp(2) else dp(1), if (isPlayingNow) neonViolet else neonPurple)
                }
            }

            val thumb = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageDrawable(defaultNote)
            }
            row.addView(thumb, LinearLayout.LayoutParams(dp(56), dp(56)).apply { setMargins(0, 0, dp(12), 0) })

            val infoCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val titlePrefix = when {
                isPlayingNow -> "▶  "
                song.isOnline -> "🌐 "
                else -> ""
            }
            val titleView = TextView(this).apply {
                text = "$titlePrefix${song.title}"
                textSize = 17f
                setTextColor(if (isPlayingNow) neonViolet else Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
            }
            val artistView = TextView(this).apply {
                text = song.artist
                textSize = 14f
                setTextColor(Color.rgb(195, 185, 225))
                maxLines = 1
                setPadding(0, dp(3), 0, 0)
            }
            infoCol.addView(titleView)
            infoCol.addView(artistView)
            row.addView(infoCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            val isFav = isSongFavorite(song)
            val heartBtn = TextView(this).apply {
                text = if (isFav) "♥" else "♡"
                textSize = 26f
                setTextColor(if (isFav) Color.rgb(255, 85, 145) else neonViolet)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(btnDark)
                    setStroke(dp(1), if (isFav) Color.rgb(255, 85, 145) else neonPurple)
                }
                attachSpringClick(0.85f) { toggleFavoriteSong(song) }
            }
            row.addView(heartBtn, LinearLayout.LayoutParams(dp(46), dp(46)).apply { setMargins(dp(8), 0, 0, 0) })

            if (animated && index < 12) {
                row.alpha = 0f
                row.translationY = dp(14).toFloat()
                row.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay((index * 24L).coerceAtMost(240L))
                    .setDuration(230)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }

            list.addView(row, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dp(5), 0, dp(5))
            })

            Thread {
                try {
                    val bmp = loadSongBitmap(song, 160)
                    if (bmp != null) {
                        val roundedBmp = getRoundedBitmap(bmp, dp(14).toFloat())
                        runOnUiThread {
                            thumb.alpha = 0f
                            thumb.setImageBitmap(roundedBmp)
                            thumb.animate().alpha(1f).setDuration(200).start()
                        }
                    }
                } catch (_: Exception) {}
            }.start()

            row.attachSpringClick(0.97f) {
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

            animateTextSmooth(songTitle, song.title)
            animateTextSmooth(songArtist, song.artist)
            animateTextSmooth(miniTitle, song.title)
            animateTextSmooth(miniArtist, song.artist)

            if (miniPlayer.visibility != View.VISIBLE) {
                miniPlayer.alpha = 0f
                miniPlayer.translationY = dp(40).toFloat()
                miniPlayer.visibility = View.VISIBLE
                miniPlayer.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(300)
                    .setInterpolator(DecelerateInterpolator(1.5f))
                    .start()
            }

            seekBar.progress = 0
            miniProgress.progress = 0
            currentTimeText.text = "0:00"
            updateFavoriteIcon()
            renderSongList(animated = false)

            cover.setImageDrawable(defaultNote)
            miniCover.setImageDrawable(defaultNote)
            currentBitmap = defaultNoteBitmap

            Thread {
                val bmp = loadSongBitmap(song, 650)
                if (bmp != null) {
                    currentBitmap = bmp
                    val bigRounded = getRoundedBitmap(bmp, dp(24).toFloat())
                    val miniRounded = getRoundedBitmap(bmp, dp(12).toFloat())
                    runOnUiThread {
                        if (playingUriStr == song.uri.toString()) {
                            animateCoverSwap(cover) { cover.setImageBitmap(bigRounded) }
                            animateCoverSwap(miniCover) { miniCover.setImageBitmap(miniRounded) }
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

