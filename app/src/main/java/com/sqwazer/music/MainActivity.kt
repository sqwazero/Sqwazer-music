package com.sqwazer.music

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.audiofx.Equalizer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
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
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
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
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class MainActivity : Activity() {

    inner class VinylVisualizerView(context: Context) : View(context) {
        var coverBitmap: Bitmap? = null
        var progressRatio: Float = 0f
        var isPlayingAnim: Boolean = false
        var onSeekRatio: ((Float) -> Unit)? = null

        private var spinAngle = 0f
        private var wavePhase = 0f
        private val barCount = 64
        private val barHeights = FloatArray(barCount) { 0.15f }

        private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val ringBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(70, 255, 255, 255)
        }
        private val ringProgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        private val thumbBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.rgb(236, 72, 153)
        }
        private val discPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.rgb(12, 10, 22)
        }
        private val holeRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(140, 192, 132, 252)
        }
        private val ticker = object : Runnable {
            override fun run() {
                if (isShown && windowVisibility == VISIBLE) {
                    if (isPlayingAnim) {
                        spinAngle = (spinAngle + 0.65f) % 360f
                        wavePhase += 0.18f
                        for (i in 0 until barCount) {
                            val w1 = sin(wavePhase + i * 0.35f)
                            val w2 = cos(wavePhase * 1.4f - i * 0.22f)
                            val target = (0.22f + 0.78f * ((w1 * w2 + 1f) * 0.5f)).coerceIn(0.12f, 1f)
                            barHeights[i] += (target - barHeights[i]) * 0.28f
                        }
                        invalidate()
                    } else {
                        var needRedraw = false
                        for (i in 0 until barCount) {
                            if (barHeights[i] > 0.14f) {
                                barHeights[i] += (0.12f - barHeights[i]) * 0.15f
                                needRedraw = true
                            }
                        }
                        if (needRedraw) invalidate()
                    }
                }
                postDelayed(this, 32L)
            }
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            removeCallbacks(ticker)
            post(ticker)
        }

        override fun onDetachedFromWindow() {
            removeCallbacks(ticker)
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val minSide = minOf(width, height).toFloat()
            if (minSide <= 0f) return

            val discRadius = minSide * 0.255f
            val ringRadius = discRadius + dp(10)
            val maxBarLen = minSide * 0.165f

            barPaint.strokeWidth = dp(3).toFloat()
            barPaint.shader = SweepGradient(
                cx, cy,
                intArrayOf(
                    Color.rgb(236, 72, 153),
                    Color.rgb(147, 51, 234),
                    Color.rgb(99, 102, 241),
                    Color.rgb(236, 72, 153)
                ),
                null
            )

            for (i in 0 until barCount) {
                val angleDeg = (360f / barCount) * i - 90f
                val rad = Math.toRadians(angleDeg.toDouble())
                val startR = ringRadius + dp(6)
                val endR = startR + maxBarLen * barHeights[i]
                val sx = cx + (cos(rad) * startR).toFloat()
                val sy = cy + (sin(rad) * startR).toFloat()
                val ex = cx + (cos(rad) * endR).toFloat()
                val ey = cy + (sin(rad) * endR).toFloat()
                barPaint.alpha = (130 + (125 * barHeights[i]).toInt()).coerceIn(90, 255)
                canvas.drawLine(sx, sy, ex, ey, barPaint)
            }

            ringBgPaint.strokeWidth = dp(4).toFloat()
            canvas.drawCircle(cx, cy, ringRadius, ringBgPaint)

            ringProgPaint.strokeWidth = dp(4).toFloat()
            ringProgPaint.shader = SweepGradient(
                cx, cy,
                intArrayOf(Color.rgb(236, 72, 153), Color.rgb(168, 85, 247), Color.rgb(236, 72, 153)),
                null
            )
            val oval = RectF(cx - ringRadius, cy - ringRadius, cx + ringRadius, cy + ringRadius)
            val sweep = 360f * progressRatio.coerceIn(0f, 1f)
            canvas.drawArc(oval, -90f, sweep, false, ringProgPaint)

            val thumbAngle = Math.toRadians((-90f + sweep).toDouble())
            val tx = cx + (cos(thumbAngle) * ringRadius).toFloat()
            val ty = cy + (sin(thumbAngle) * ringRadius).toFloat()
            thumbBorderPaint.strokeWidth = dp(3).toFloat()
            canvas.drawCircle(tx, ty, dp(7).toFloat(), thumbPaint)
            canvas.drawCircle(tx, ty, dp(7).toFloat(), thumbBorderPaint)

            canvas.save()
            canvas.rotate(spinAngle, cx, cy)
            val bmp = coverBitmap
            if (bmp != null) {
                val clip = Path().apply { addCircle(cx, cy, discRadius, Path.Direction.CW) }
                canvas.clipPath(clip)
                canvas.drawBitmap(bmp, null, RectF(cx - discRadius, cy - discRadius, cx + discRadius, cy + discRadius), discPaint)
            } else {
                val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgMid }
                canvas.drawCircle(cx, cy, discRadius, fallbackPaint)
            }
            canvas.restore()


        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val cx = width / 2f
            val cy = height / 2f
            val dx = event.x - cx
            val dy = event.y - cy
            val dist = hypot(dx, dy)
            val minSide = minOf(width, height).toFloat()
            val discRadius = minSide * 0.255f

            if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
                if (dist >= discRadius * 0.6f && dist <= minSide * 0.48f) {
                    var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                    if (deg < 0f) deg += 360f
                    val ratio = (deg / 360f).coerceIn(0f, 1f)
                    progressRatio = ratio
                    invalidate()
                    onSeekRatio?.invoke(ratio)
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }
    inner class BottomArcView(context: Context) : View(context) {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(235, 14, 11, 26)
        }
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
        private val arcPath = Path()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            arcPath.reset()
            arcPath.moveTo(0f, 0f)
            arcPath.quadTo(w / 2f, h * 0.92f, w, 0f)
            arcPath.lineTo(w, h)
            arcPath.lineTo(0f, h)
            arcPath.close()
            canvas.drawPath(arcPath, fillPaint)

            val linePath = Path().apply {
                moveTo(0f, 0f)
                quadTo(w / 2f, h * 0.92f, w, 0f)
            }
            glowPaint.strokeWidth = dp(3).toFloat()
            glowPaint.shader = LinearGradient(
                0f, 0f, w, 0f,
                intArrayOf(
                    Color.rgb(99, 102, 241),
                    Color.rgb(236, 72, 153),
                    Color.rgb(168, 85, 247)
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(linePath, glowPaint)
        }
    }

    data class SongData(
        val uri: Uri,
        val title: String,
        val artist: String,
        val isOnline: Boolean = false,
        val artworkUrl: String? = null
    )

    data class PlaylistData(
        val name: String,
        val uris: MutableList<String> = mutableListOf()
    )

    data class BookmarkData(
        val uriStr: String,
        val title: String,
        val artist: String,
        val positionMs: Long,
        val isOnline: Boolean = false,
        val artworkUrl: String? = null
    )

    private var player: ExoPlayer? = null
    private var equalizer: Equalizer? = null
    private lateinit var prefs: SharedPreferences
    private lateinit var audioManager: AudioManager

    private lateinit var rootContainer: FrameLayout
    private lateinit var bgImageView: ImageView
    private lateinit var bgDimOverlay: View

    private lateinit var listScreen: LinearLayout
    private lateinit var playerScreen: FrameLayout
    private lateinit var drawerOverlay: View
    private lateinit var drawerPanel: LinearLayout
    private lateinit var drawerPlaylistsContainer: LinearLayout
    private lateinit var drawerBookmarksBadge: TextView

    private lateinit var list: LinearLayout
    private lateinit var drawerBtn: TextView
    private lateinit var libraryTitleText: TextView
    private lateinit var trackCountText: TextView
    private lateinit var settingsBtn: TextView
    private lateinit var searchBox: LinearLayout
    private lateinit var searchInput: EditText
    private lateinit var clearSearchBtn: TextView
    private lateinit var sortBtn: TextView
    private lateinit var newPlaylistBtn: TextView

    private lateinit var navExploreBtn: LinearLayout
    private lateinit var navSearchBtn: LinearLayout
    private lateinit var navLibraryBtn: LinearLayout

    private lateinit var backBtn: TextView
    private lateinit var nowPlayingLabel: TextView
    private lateinit var eqBtn: TextView
    private lateinit var vinylView: VinylVisualizerView
    private lateinit var songTitle: TextView
    private lateinit var songArtist: TextView
    private lateinit var timeCombinedText: TextView
    private lateinit var playButton: TextView
    private lateinit var prevButton: TextView
    private lateinit var nextButton: TextView
    private lateinit var favButton: TextView
    private lateinit var bookmarkPlayerBtn: TextView
    private lateinit var volumeBar: SeekBar

    private lateinit var miniPlayer: LinearLayout
    private lateinit var miniProgress: ProgressBar
    private lateinit var miniCover: ImageView
    private lateinit var miniTitle: TextView
    private lateinit var miniArtist: TextView
    private lateinit var miniPlayButton: TextView

    private lateinit var defaultNote: BitmapDrawable
    private lateinit var defaultNoteBitmap: Bitmap
    private var currentBitmap: Bitmap? = null

    private val handler = Handler(Looper.getMainLooper())
    private var onlineSearchRunnable: Runnable? = null
    private var fadeRunnable: Runnable? = null

    private val localSongs = mutableListOf<SongData>()
    private val onlineSongs = mutableListOf<SongData>()
    private val savedFavorites = mutableListOf<SongData>()
    private val recentSongs = mutableListOf<SongData>()
    private val activeSongs = mutableListOf<SongData>()
    private var playbackQueue: List<SongData> = emptyList()
    private var searchGeneration = 0
    private var onlineError: String? = null

    private val playlists = mutableListOf<PlaylistData>()
    private val bookmarks = mutableListOf<BookmarkData>()
    private var selectedPlaylistIndex = -1

    private var currentSection = 0
    private var sortMode = 0
    private var searchQuery = ""
    private var isSearchExpanded = false
    private var currentSong = 0
    private var playingUriStr: String? = null
    private var isOnlineLoading = false

    private var isShuffle = false
    private var repeatMode = 0

    private var bgDeep = Color.rgb(9, 10, 16)
    private var bgMid = Color.rgb(24, 23, 39)
    private val white = Color.WHITE
    private var neonPurple = Color.rgb(147, 51, 234)
    private var neonViolet = Color.rgb(192, 132, 252)
    private var neonPink = Color.rgb(100, 190, 235)
    private var darkPill = Color.rgb(20, 16, 36)
    private var btnDark = Color.rgb(30, 24, 52)

    private var mediaSession: MediaSession? = null
    private val CHANNEL_ID = "sq_music_channel"
    private val NOTIF_ID = 101
    private val PICK_BG_REQ = 202

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun View.attachSpringClick(scaleDown: Float = 0.93f, action: () -> Unit) {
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

    private fun fadePlayerVolume(fromVol: Float, toVol: Float, durationMs: Long, onDone: (() -> Unit)? = null) {
        fadeRunnable?.let { handler.removeCallbacks(it) }
        val p = player ?: run {
            onDone?.invoke()
            return
        }
        val steps = 12
        val stepDelay = (durationMs / steps).coerceAtLeast(15L)
        var step = 0
        p.volume = fromVol
        fadeRunnable = object : Runnable {
            override fun run() {
                step++
                val t = (step.toFloat() / steps).coerceIn(0f, 1f)
                p.volume = fromVol + (toVol - fromVol) * t
                if (step < steps) {
                    handler.postDelayed(this, stepDelay)
                } else {
                    p.volume = toVol
                    onDone?.invoke()
                }
            }
        }
        handler.post(fadeRunnable!!)
    }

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
                if (p.isPlaying) {
                    val duration = p.duration.coerceAtLeast(0L)
                    val position = p.currentPosition.coerceAtLeast(0L)
                    if (duration > 0) {
                        val ratio = (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                        vinylView.progressRatio = ratio
                        vinylView.invalidate()
                        miniProgress.max = duration.toInt()
                        miniProgress.progress = position.toInt()
                        timeCombinedText.text = "${formatTime(position)} / ${formatTime(duration)}"
                    }
                }
            }
            handler.postDelayed(this, 300)
        }
    }


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        prefs = getSharedPreferences("sqwazer_prefs", Context.MODE_PRIVATE)
        loadSavedThemeColors()
        loadFavoritesFromPrefs()
        loadPlaylistsFromPrefs()
        loadBookmarksFromPrefs()

        window.statusBarColor = bgDeep
        window.navigationBarColor = bgDeep

        defaultNoteBitmap = createNoteBitmap()
        defaultNote = BitmapDrawable(resources, defaultNoteBitmap)

        setupMediaAndNotifications()

        player = ExoPlayer.Builder(this).build().apply {
            setAudioAttributes(androidx.media3.common.AudioAttributes.Builder().setUsage(androidx.media3.common.C.USAGE_MEDIA).setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            setHandleAudioBecomingNoisy(true)
            addListener(object : Player.Listener {
                override fun onAudioSessionIdChanged(audioSessionId: Int) {
                    initEqualizer(audioSessionId)
                }

                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    Toast.makeText(this@MainActivity, "Не удалось воспроизвести трек", Toast.LENGTH_SHORT).show()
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
                    vinylView.isPlayingAnim = isPlaying
                    vinylView.invalidate()
                    updateNotification()
                    updateHomeWidget()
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
            setBackgroundColor(Color.argb(155, Color.red(bgDeep), Color.green(bgDeep), Color.blue(bgDeep)))
            visibility = View.GONE
        }
        rootContainer.addView(bgImageView, FrameLayout.LayoutParams(-1, -1))
        rootContainer.addView(bgDimOverlay, FrameLayout.LayoutParams(-1, -1))

        listScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(10))
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }

        drawerBtn = TextView(this).apply {
            text = "☰"
            textSize = 21f
            setTextColor(white)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(btnDark)
                setStroke(dp(1), neonPurple)
            }
            attachSpringClick(0.88f) { openDrawer() }
        }
        topBar.addView(drawerBtn, LinearLayout.LayoutParams(dp(44), dp(44)).apply { setMargins(0, 0, dp(12), 0) })

        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        libraryTitleText = TextView(this).apply {
            text = "Sq Music"
            textSize = 25f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
        }
        trackCountText = TextView(this).apply {
            text = "Моя музыка ⌄"
            textSize = 13f
            setTextColor(neonViolet)
        }
        titleCol.addView(libraryTitleText)
        titleCol.addView(trackCountText)
        topBar.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        settingsBtn = TextView(this).apply {
            text = "⚙"
            textSize = 21f
            setTextColor(white)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(btnDark)
                setStroke(dp(1), neonPurple)
            }
            attachSpringClick(0.88f) { showSettingsDialog() }
        }
        topBar.addView(settingsBtn, LinearLayout.LayoutParams(dp(44), dp(44)))
        listScreen.addView(topBar)


        val quickGrid = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(12))
        }

        fun makeCircleCategory(iconText: String, labelText: String, iconColor: Int, sectionIndex: Int): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                val circle = TextView(this@MainActivity).apply {
                    text = iconText
                    textSize = 22f
                    setTextColor(iconColor)
                    gravity = Gravity.CENTER
                    typeface = Typeface.DEFAULT_BOLD
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(darkPill)
                        setStroke(dp(1), Color.argb(120, Color.red(iconColor), Color.green(iconColor), Color.blue(iconColor)))
                    }
                }
                val lbl = TextView(this@MainActivity).apply {
                    text = labelText
                    textSize = 11f
                    setTextColor(Color.rgb(205, 200, 225))
                    gravity = Gravity.CENTER
                    setPadding(0, dp(6), 0, 0)
                    maxLines = 1
                }
                addView(circle, LinearLayout.LayoutParams(dp(58), dp(58)))
                addView(lbl)
                attachSpringClick(0.90f) {
                    if (sectionIndex == 6) {
                        openDrawer()
                    } else {
                        switchSection(sectionIndex)
                    }
                }
            }
        }

        quickGrid.addView(makeCircleCategory("♥", "Избранное", neonPink, 2), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        quickGrid.addView(makeCircleCategory("☁", "Онлайн", Color.rgb(56, 189, 248), 1), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        quickGrid.addView(makeCircleCategory("↺", "Недавние", neonViolet, 3), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        quickGrid.addView(makeCircleCategory("▤", "Плейлисты", Color.rgb(168, 85, 247), 6), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        listScreen.addView(quickGrid)

        searchBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(3), dp(8), dp(3))
            background = neonPill(darkPill, dp(22), neonPurple, dp(1))
            visibility = View.GONE
        }
        searchBox.addView(TextView(this).apply {
            text = "⌕"
            textSize = 20f
            setTextColor(neonViolet)
            setPadding(0, 0, dp(8), 0)
        })
        searchInput = EditText(this).apply {
            hint = "Поиск музыки..."
            setHintTextColor(Color.rgb(150, 145, 180))
            setTextColor(white)
            textSize = 15f
            background = null
            isSingleLine = true
            setPadding(0, dp(9), 0, dp(9))
        }
        searchBox.addView(searchInput, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        clearSearchBtn = TextView(this).apply {
            text = "✕"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(neonViolet)
            gravity = Gravity.CENTER
            attachSpringClick(0.88f) {
                if (searchQuery.isNotEmpty()) {
                    searchInput.setText("")
                } else {
                    toggleSearchBar(false)
                }
            }
        }
        searchBox.addView(clearSearchBtn, LinearLayout.LayoutParams(dp(38), dp(38)))
        listScreen.addView(searchBox, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, 0, 0, dp(10))
        })

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString()?.trim() ?: ""
                if (currentSection == 1) {
                    onlineSearchRunnable?.let { handler.removeCallbacks(it) }
                    onlineSearchRunnable = Runnable { fetchOnlineTracks(searchQuery) }
                    handler.postDelayed(onlineSearchRunnable!!, 500)
                } else {
                    renderSongList(animated = false)
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        val actionBarRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), 0, dp(2), dp(8))
        }

        sortBtn = TextView(this).apply {
            text = "Сортировка ⌄"
            textSize = 13f
            setTextColor(Color.rgb(200, 195, 225))
            setPadding(dp(6), dp(8), dp(12), dp(8))
            attachSpringClick(0.92f) {
                sortMode = (sortMode + 1) % 3
                text = when (sortMode) {
                    0 -> "По названию ⌄"
                    1 -> "По артисту ⌄"
                    else -> "Новые ⌄"
                }
                renderSongList(animated = true)
            }
        }
        actionBarRow.addView(sortBtn)
        actionBarRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))

        newPlaylistBtn = TextView(this).apply {
            text = "+  Новый плейлист"
            textSize = 13f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            background = neonPill(btnDark, dp(18), neonPurple, dp(1))
            setPadding(dp(16), dp(9), dp(16), dp(9))
            attachSpringClick(0.93f) { showCreatePlaylistDialog() }
        }
        actionBarRow.addView(newPlaylistBtn)
        listScreen.addView(actionBarRow)


        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this)
        scroll.addView(list)
        listScreen.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        miniPlayer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = neonPill(darkPill, dp(20), neonViolet, dp(1))
            visibility = View.GONE
            attachSpringClick(0.97f) { openFullPlayer() }
        }

        miniProgress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            progressDrawable?.setColorFilter(neonPink, PorterDuff.Mode.SRC_IN)
            setPadding(dp(14), 0, dp(14), 0)
        }
        miniPlayer.addView(miniProgress, LinearLayout.LayoutParams(-1, dp(3)))

        val miniContent = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }

        miniCover = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageDrawable(defaultNote)
        }
        miniContent.addView(miniCover, LinearLayout.LayoutParams(dp(46), dp(46)).apply { setMargins(0, 0, dp(10), 0) })

        val miniTextCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        miniTitle = TextView(this).apply {
            text = "Не выбрано"
            textSize = 15f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
        }
        miniArtist = TextView(this).apply {
            text = "Sq Music"
            textSize = 12f
            setTextColor(neonViolet)
            maxLines = 1
        }
        miniTextCol.addView(miniTitle)
        miniTextCol.addView(miniArtist)
        miniContent.addView(miniTextCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        miniPlayButton = TextView(this).apply {
            text = "▶"
            textSize = 20f
            setTextColor(white)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(neonPink, neonPurple)
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(1), white)
            }
            attachSpringClick(0.88f) { togglePlayPause() }
        }
        miniContent.addView(miniPlayButton, LinearLayout.LayoutParams(dp(46), dp(46)).apply { setMargins(dp(8), 0, 0, 0) })
        miniPlayer.addView(miniContent)

        listScreen.addView(miniPlayer, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, dp(6), 0, dp(6))
        })

        val bottomNavBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = neonPill(darkPill, dp(26), neonPurple, dp(1))
        }

        fun makeNavPill(icon: String, label: String, onClick: () -> Unit): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(8), dp(12), dp(8))
                addView(TextView(this@MainActivity).apply {
                    text = icon
                    textSize = 15f
                    setTextColor(white)
                    setPadding(0, 0, dp(6), 0)
                })
                addView(TextView(this@MainActivity).apply {
                    text = label
                    textSize = 13f
                    setTextColor(white)
                    typeface = Typeface.DEFAULT_BOLD
                })
                attachSpringClick(0.92f) { onClick() }
            }
        }

        navExploreBtn = makeNavPill("◎", "Обзор") {
            toggleSearchBar(false)
            switchSection(1)
        }
        navSearchBtn = makeNavPill("⌕", "Поиск") {
            toggleSearchBar(!isSearchExpanded)
        }
        navLibraryBtn = makeNavPill("▤", "Медиатека") {
            toggleSearchBar(false)
            switchSection(0)
        }

        bottomNavBar.addView(navExploreBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bottomNavBar.addView(navSearchBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bottomNavBar.addView(navLibraryBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        listScreen.addView(bottomNavBar)



playerScreen = FrameLayout(this).apply {
            visibility = View.GONE
        }

        val playerMainCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(18), dp(14), dp(18), dp(115))
        }

        val playerTopBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        backBtn = TextView(this).apply {
            text = "‹"
            textSize = 28f
            setTextColor(white)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(btnDark)
                setStroke(dp(1), neonPurple)
            }
            attachSpringClick(0.88f) { closeFullPlayer() }
        }
        nowPlayingLabel = TextView(this).apply {
            text = "СЕЙЧАС ИГРАЕТ"
            textSize = 14f
            letterSpacing = 0.08f
            setTextColor(neonViolet)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        eqBtn = TextView(this).apply {
            text = "⋮"
            textSize = 24f
            setTextColor(white)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(btnDark)
                setStroke(dp(1), neonPurple)
            }
            attachSpringClick(0.88f) { showEqualizerDialog() }
        }

        playerTopBar.addView(backBtn, LinearLayout.LayoutParams(dp(44), dp(44)))
        playerTopBar.addView(nowPlayingLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        playerTopBar.addView(eqBtn, LinearLayout.LayoutParams(dp(44), dp(44)))
        playerMainCol.addView(playerTopBar, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT))

        vinylView = VinylVisualizerView(this).apply {
            onSeekRatio = { ratio ->
                val dur = player?.duration ?: 0L
                if (dur > 0) {
                    val targetPos = (dur * ratio).toLong()
                    player?.seekTo(targetPos)
                    timeCombinedText.text = "${formatTime(targetPos)} / ${formatTime(dur)}"
                }
            }
        }
        playerMainCol.addView(vinylView, LinearLayout.LayoutParams(-1, 0, 1f))

        songTitle = TextView(this).apply {
            text = "Выбери песню"
            textSize = 22f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
        }
        songArtist = TextView(this).apply {
            text = "Sq Music"
            textSize = 15f
            setTextColor(Color.rgb(200, 195, 225))
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(0, dp(4), 0, 0)
        }
        timeCombinedText = TextView(this).apply {
            text = "0:00 / 0:00"
            textSize = 13f
            setTextColor(neonViolet)
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(6))
        }

        playerMainCol.addView(songTitle)
        playerMainCol.addView(songArtist)
        playerMainCol.addView(timeCombinedText)

        val volumeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(24), dp(4), dp(24), dp(4))
        }
        volumeRow.addView(TextView(this).apply {
            text = "◁"
            textSize = 15f
            setTextColor(neonViolet)
        })
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        volumeBar = SeekBar(this).apply {
            max = maxVol
            progress = curVol
            setPadding(dp(10), dp(6), dp(10), dp(6))
            styleVolumetricSeekBar(this, trackHeightDp = 8, thumbSizeDp = 18)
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
        volumeRow.addView(TextView(this).apply {
            text = "◁))"
            textSize = 15f
            setTextColor(neonViolet)
        })
        playerMainCol.addView(volumeRow, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT))

        playerScreen.addView(playerMainCol, FrameLayout.LayoutParams(-1, -1))
                val bottomArcContainer = FrameLayout(this)
        val arcBg = BottomArcView(this)
        bottomArcContainer.addView(arcBg, FrameLayout.LayoutParams(-1, -1))

        val arcButtonsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(22), dp(18), dp(22), dp(14))
        }

        favButton = TextView(this).apply {
            text = "♡"
            textSize = 24f
            setTextColor(white)
            gravity = Gravity.CENTER
            attachSpringClick(0.85f) { toggleFavorite() }
        }
        prevButton = TextView(this).apply {
            text = "⏮"
            textSize = 24f
            setTextColor(white)
            gravity = Gravity.CENTER
            attachSpringClick(0.88f) { playPrevious() }
        }
        playButton = TextView(this).apply {
            text = "▶"
            textSize = 28f
            setTextColor(white)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(neonPink, neonPurple, Color.rgb(99, 102, 241))
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(2), Color.argb(180, 255, 255, 255))
            }
            attachSpringClick(0.88f) { togglePlayPause() }
        }
        nextButton = TextView(this).apply {
            text = "⏭"
            textSize = 24f
            setTextColor(white)
            gravity = Gravity.CENTER
            attachSpringClick(0.88f) { playNext() }
        }
        bookmarkPlayerBtn = TextView(this).apply {
            text = "⚑"
            textSize = 22f
            setTextColor(white)
            gravity = Gravity.CENTER
            attachSpringClick(0.85f) { addCurrentBookmark() }
        }

        arcButtonsRow.addView(favButton, LinearLayout.LayoutParams(dp(44), dp(44)).apply { topMargin = dp(-14) })
        arcButtonsRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        arcButtonsRow.addView(prevButton, LinearLayout.LayoutParams(dp(48), dp(48)).apply { topMargin = dp(4) })
        arcButtonsRow.addView(playButton, LinearLayout.LayoutParams(dp(68), dp(68)).apply {
            setMargins(dp(14), dp(10), dp(14), 0)
        })
        arcButtonsRow.addView(nextButton, LinearLayout.LayoutParams(dp(48), dp(48)).apply { topMargin = dp(4) })
        arcButtonsRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        arcButtonsRow.addView(bookmarkPlayerBtn, LinearLayout.LayoutParams(dp(44), dp(44)).apply { topMargin = dp(-14) })

        bottomArcContainer.addView(arcButtonsRow, FrameLayout.LayoutParams(-1, -1))
        playerScreen.addView(bottomArcContainer, FrameLayout.LayoutParams(-1, dp(118), Gravity.BOTTOM))

        drawerOverlay = View(this).apply {
            setBackgroundColor(Color.argb(170, 0, 0, 0))
            visibility = View.GONE
            setOnClickListener { closeDrawer() }
        }

        val drawerWidth = (resources.displayMetrics.widthPixels * 0.78f).toInt()
        drawerPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(22, 19, 34))
            setPadding(dp(18), dp(22), dp(16), dp(16))
            visibility = View.GONE
        }

        fun makeDrawerItem(icon: String, label: String, badgeView: TextView? = null, onClick: () -> Unit): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(6), dp(11), dp(6), dp(11))
                addView(TextView(this@MainActivity).apply {
                    text = icon
                    textSize = 18f
                    setTextColor(neonViolet)
                    gravity = Gravity.CENTER
                }, LinearLayout.LayoutParams(dp(32), LinearLayout.LayoutParams.WRAP_CONTENT))
                addView(TextView(this@MainActivity).apply {
                    text = label
                    textSize = 16f
                    setTextColor(white)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(dp(10), 0, 0, 0)
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                if (badgeView != null) {
                    addView(badgeView)
                }
                attachSpringClick(0.95f) {
                    closeDrawer()
                    onClick()
                }
            }
        }
        drawerBookmarksBadge = TextView(this).apply {
            text = bookmarks.size.toString()
            textSize = 12f
            setTextColor(white)
            gravity = Gravity.CENTER
            background = neonPill(btnDark, dp(8), neonPurple, dp(1))
            setPadding(dp(10), dp(3), dp(10), dp(3))
        }

        val addBookmarkQuickBtn = TextView(this).apply {
            text = "+"
            textSize = 15f
            setTextColor(white)
            gravity = Gravity.CENTER
            background = neonPill(btnDark, dp(8), neonPurple, dp(1))
            setPadding(dp(11), dp(2), dp(11), dp(2))
            attachSpringClick(0.88f) {
                closeDrawer()
                addCurrentBookmark()
            }
        }

        drawerPanel.addView(makeDrawerItem("⌂", "Главный экран") { switchSection(0) })
        drawerPanel.addView(makeDrawerItem("♫", "Моя музыка") { switchSection(0) })
        drawerPanel.addView(makeDrawerItem("ılı", "Звуковые эффекты", addBookmarkQuickBtn) { showEqualizerDialog() })
        drawerPanel.addView(makeDrawerItem("⚑", "Закладки", drawerBookmarksBadge) { switchSection(5) })
        drawerPanel.addView(makeDrawerItem("♡", "Избранное") { switchSection(2) })
        drawerPanel.addView(makeDrawerItem("≡", "Очередь") { switchSection(4) })

        val plHeaderRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(16), dp(6), dp(10))
        }
        plHeaderRow.addView(TextView(this).apply {
            text = "PLAYLISTS:"
            textSize = 12f
            letterSpacing = 0.08f
            setTextColor(Color.rgb(175, 170, 200))
            typeface = Typeface.DEFAULT_BOLD
        })
        val plPlusBtn = TextView(this).apply {
            text = "+"
            textSize = 18f
            setTextColor(white)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(btnDark)
                setStroke(dp(2), neonViolet)
            }
            attachSpringClick(0.88f) {
                closeDrawer()
                showCreatePlaylistDialog()
            }
        }
        plHeaderRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        plHeaderRow.addView(plPlusBtn, LinearLayout.LayoutParams(dp(34), dp(34)))
        plHeaderRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        drawerPanel.addView(plHeaderRow)

        drawerPlaylistsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val plScroll = ScrollView(this).apply {
            addView(drawerPlaylistsContainer)
        }
        drawerPanel.addView(plScroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val drawerFooter = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(12), dp(6), dp(4))
        }
        val exitRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@MainActivity).apply {
                text = "⇥"
                textSize = 18f
                setTextColor(neonViolet)
            })
            addView(TextView(this@MainActivity).apply {
                text = "Выход"
                textSize = 16f
                setTextColor(white)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(10), 0, 0, 0)
            })
            attachSpringClick(0.92f) { finish() }
        }
        drawerFooter.addView(exitRow, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val drawerSettingsIcon = TextView(this).apply {
            text = "⚙"
            textSize = 20f
            setTextColor(white)
            gravity = Gravity.CENTER
            attachSpringClick(0.88f) {
                closeDrawer()
                showSettingsDialog()
            }
        }
        val drawerInfoIcon = TextView(this).apply {
            text = "ⓘ"
            textSize = 20f
            setTextColor(white)
            gravity = Gravity.CENTER
            attachSpringClick(0.88f) {
                closeDrawer()
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Sq Music")
                    .setMessage("Музыкальный плеер с винил-визуализатором, онлайн-поиском фрагментов, плейлистами и виджетом.")
                    .setPositiveButton("ОК", null)
                    .show()
            }
        }
        drawerFooter.addView(drawerSettingsIcon, LinearLayout.LayoutParams(dp(40), dp(40)))
        drawerFooter.addView(drawerInfoIcon, LinearLayout.LayoutParams(dp(40), dp(40)).apply { setMargins(dp(6), 0, 0, 0) })
        drawerPanel.addView(drawerFooter)

        rootContainer.addView(listScreen, FrameLayout.LayoutParams(-1, -1))
        rootContainer.addView(playerScreen, FrameLayout.LayoutParams(-1, -1))
        rootContainer.addView(drawerOverlay, FrameLayout.LayoutParams(-1, -1))
        rootContainer.addView(drawerPanel, FrameLayout.LayoutParams(drawerWidth, -1, Gravity.START))

        setContentView(rootContainer)
        if (savedInstanceState == null) {
            val splash = TextView(this).apply {
                text = "♫\nSq Music"
                textSize = 34f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.rgb(192, 132, 252))
                setBackgroundColor(bgDeep)
                isClickable = true
                alpha = 1f
            }
            rootContainer.addView(splash, FrameLayout.LayoutParams(-1, -1))
            splash.animate().alpha(0f).setStartDelay(450L).setDuration(350L)
                .withEndAction { rootContainer.removeView(splash) }.start()
        }
        rebuildDrawerPlaylists()
        loadSavedBackgroundImage()
        handler.post(updateProgressTask)
        checkPermissionsAndLoad()
    }
    private fun openDrawer() {
        rebuildDrawerPlaylists()
        drawerBookmarksBadge.text = bookmarks.size.toString()
        val w = drawerPanel.layoutParams.width.toFloat()
        drawerOverlay.alpha = 0f
        drawerOverlay.visibility = View.VISIBLE
        drawerPanel.translationX = -w
        drawerPanel.visibility = View.VISIBLE

        drawerOverlay.animate().alpha(1f).setDuration(240).start()
        drawerPanel.animate()
            .translationX(0f)
            .setDuration(260)
            .setInterpolator(DecelerateInterpolator(1.5f))
            .start()
    }

    private fun closeDrawer() {
        if (drawerPanel.visibility != View.VISIBLE) return
        val w = drawerPanel.layoutParams.width.toFloat()
        drawerOverlay.animate().alpha(0f).setDuration(200).withEndAction {
            drawerOverlay.visibility = View.GONE
        }.start()
        drawerPanel.animate()
            .translationX(-w)
            .setDuration(220)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                drawerPanel.visibility = View.GONE
            }
            .start()
    }

    private fun toggleSearchBar(expand: Boolean) {
        isSearchExpanded = expand
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        if (expand) {
            searchBox.alpha = 0f
            searchBox.translationY = dp(-12).toFloat()
            searchBox.visibility = View.VISIBLE
            searchBox.animate().alpha(1f).translationY(0f).setDuration(200).start()
            searchInput.requestFocus()
            imm.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT)
        } else {
            imm.hideSoftInputFromWindow(searchInput.windowToken, 0)
            if (searchQuery.isNotEmpty()) {
                searchInput.setText("")
            }
            searchBox.animate().alpha(0f).setDuration(160).withEndAction {
                searchBox.visibility = View.GONE
            }.start()
        }
    }

    private fun switchSection(section: Int) {
        currentSection = section
        if (section == 1 && (onlineSongs.isEmpty() || searchQuery.isNotEmpty())) {
            fetchOnlineTracks(searchQuery)
        } else {
            renderSongList(animated = true)
        }
    }

    private fun rebuildDrawerPlaylists() {
        drawerPlaylistsContainer.removeAllViews()
        playlists.forEachIndexed { idx, pl ->
            val isSelected = currentSection == 6 && selectedPlaylistIndex == idx
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), dp(8), dp(4), dp(8))
            }

            val indicator = View(this).apply {
                setBackgroundColor(if (isSelected) neonPink else Color.TRANSPARENT)
            }
            row.addView(indicator, LinearLayout.LayoutParams(dp(4), dp(24)).apply { setMargins(0, 0, dp(10), 0) })

            val plIcon = TextView(this).apply {
                text = "≡♪"
                textSize = 15f
                setTextColor(if (isSelected) neonPink else neonViolet)
            }
            row.addView(plIcon, LinearLayout.LayoutParams(dp(28), LinearLayout.LayoutParams.WRAP_CONTENT))

            val plName = TextView(this).apply {
                text = "${pl.name} (${pl.uris.size})"
                textSize = 15f
                setTextColor(if (isSelected) neonPink else white)
                typeface = if (isSelected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                maxLines = 1
            }
            row.addView(plName, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            if (pl.name != "Default") {
                val delBtn = TextView(this).apply {
                    text = "✕"
                    textSize = 16f
                    setTextColor(Color.rgb(170, 165, 195))
                    gravity = Gravity.CENTER
                    attachSpringClick(0.85f) {
                        playlists.removeAt(idx)
                        savePlaylistsToPrefs()
                        if (selectedPlaylistIndex == idx) {
                            selectedPlaylistIndex = -1
                            switchSection(0)
                        }
                        rebuildDrawerPlaylists()
                    }
                }
                row.addView(delBtn, LinearLayout.LayoutParams(dp(34), dp(34)))
            }

            row.attachSpringClick(0.95f) {
                selectedPlaylistIndex = idx
                closeDrawer()
                switchSection(6)
            }
            drawerPlaylistsContainer.addView(row)
        }
    }

    private fun showCreatePlaylistDialog() {
        val input = EditText(this).apply {
            hint = "Название плейлиста..."
            setTextColor(white)
            setHintTextColor(Color.GRAY)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        AlertDialog.Builder(this)
            .setTitle("Новый плейлист")
            .setView(input)
            .setPositiveButton("СОЗДАТЬ") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    playlists.add(PlaylistData(name))
                    savePlaylistsToPrefs()
                    rebuildDrawerPlaylists()
                    selectedPlaylistIndex = playlists.lastIndex
                    switchSection(6)
                }
            }
            .setNegativeButton("ОТМЕНА", null)
            .show()
    }

    private fun showAddToPlaylistDialog(song: SongData) {
        if (playlists.isEmpty()) {
            playlists.add(PlaylistData("Default"))
        }
        val itemsList = mutableListOf<String>()
        if (song.isOnline) {
            itemsList.add("⬇  Скачать на телефон (MP3)")
        }
        playlists.forEach { pl ->
            itemsList.add("♫  В плейлист: ${pl.name} (${pl.uris.size})")
        }

        AlertDialog.Builder(this)
            .setTitle(song.title)
            .setItems(itemsList.toTypedArray()) { _, which ->
                if (song.isOnline && which == 0) {
                    downloadOnlineTrack(song)
                } else {
                    val plIdx = if (song.isOnline) which - 1 else which
                    val u = song.uri.toString()
                    if (plIdx in playlists.indices && !playlists[plIdx].uris.contains(u)) {
                        playlists[plIdx].uris.add(u)
                        savePlaylistsToPrefs()
                        rebuildDrawerPlaylists()
                        Toast.makeText(this, "Добавлено в ${playlists[plIdx].name}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNeutralButton("+ Новый плейлист") { _, _ ->
                showCreatePlaylistDialog()
            }
            .show()
    }

    private fun addCurrentBookmark() {
        val song = playbackQueue.getOrNull(currentSong) ?: return
        val pos = player?.currentPosition ?: 0L
        bookmarks.add(
            0,
            BookmarkData(
                uriStr = song.uri.toString(),
                title = song.title,
                artist = song.artist,
                positionMs = pos,
                isOnline = song.isOnline,
                artworkUrl = song.artworkUrl
            )
        )
        saveBookmarksToPrefs()
        drawerBookmarksBadge.text = bookmarks.size.toString()
        AlertDialog.Builder(this)
            .setTitle("⚑ Закладка сохранена")
            .setMessage("${song.title}\nПозиция: ${formatTime(pos)}")
            .setPositiveButton("ОК", null)
            .show()
    }

    private var sleepDeadline = 0L
    private val sleepTask = Runnable {
        sleepDeadline = 0L
        fadeRunnable?.let { handler.removeCallbacks(it) }
        player?.pause()
        player?.volume = 1f
        Toast.makeText(this, "Таймер сна: музыка остановлена", Toast.LENGTH_SHORT).show()
    }

    private fun showSleepTimer() {
        val minutes = intArrayOf(0, 15, 30, 45, 60, 90)
        val remaining = ((sleepDeadline - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L) + 59999L) / 60000L
        AlertDialog.Builder(this)
            .setTitle(if (remaining > 0) "Таймер сна: осталось $remaining мин." else "Таймер сна")
            .setItems(arrayOf("Выключить", "15 минут", "30 минут", "45 минут", "60 минут", "90 минут")) { _, index ->
                handler.removeCallbacks(sleepTask)
                val delay = minutes[index] * 60000L
                sleepDeadline = if (delay == 0L) 0L else android.os.SystemClock.elapsedRealtime() + delay
                if (delay > 0L) handler.postDelayed(sleepTask, delay)
                Toast.makeText(this, if (delay == 0L) "Таймер выключен" else "Таймер: ${minutes[index]} мин.", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun showSettingsDialog() {
        var dialog: AlertDialog? = null
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
            setBackgroundColor(bgMid)
        }

        val title = TextView(this).apply {
            text = "⚙ Настройки Sq Music"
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
                textSize = 15f
                setTextColor(white)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                background = if (isAccent) {
                    GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        intArrayOf(neonPink, neonPurple)
                    ).apply {
                        cornerRadius = dp(18).toFloat()
                        setStroke(dp(1), white)
                    }
                } else {
                    neonPill(btnDark, dp(18), neonPurple, dp(1))
                }
                setPadding(dp(16), dp(14), dp(16), dp(14))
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

        container.addView(makeMenuOption("◷  Таймер сна", false) { showSleepTimer() }, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(10), 0, 0) })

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
        darkPill = Color.argb(220, Color.red(pillBase), Color.green(pillBase), Color.blue(pillBase))
        val btnBase = Color.HSVToColor(floatArrayOf(hue, sat * 0.75f, 0.22f))
        btnDark = Color.argb(230, Color.red(btnBase), Color.green(btnBase), Color.blue(btnBase))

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

        bgDeep = Color.rgb(10, 8, 20)
        bgMid = Color.rgb(26, 13, 56)
        neonPurple = Color.rgb(147, 51, 234)
        neonViolet = Color.rgb(192, 132, 252)
        darkPill = Color.rgb(20, 16, 36)
        btnDark = Color.rgb(30, 24, 52)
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
            darkPill = Color.argb(220, Color.red(pillBase), Color.green(pillBase), Color.blue(pillBase))
            val btnBase = Color.HSVToColor(floatArrayOf(hue, sat * 0.75f, 0.22f))
            btnDark = Color.argb(230, Color.red(btnBase), Color.green(btnBase), Color.blue(btnBase))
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
        bgDimOverlay.setBackgroundColor(Color.argb(155, Color.red(bgDeep), Color.green(bgDeep), Color.blue(bgDeep)))

        styleVolumetricSeekBar(volumeBar, trackHeightDp = 8, thumbSizeDp = 18)
        defaultNoteBitmap = createNoteBitmap()
        defaultNote = BitmapDrawable(resources, defaultNoteBitmap)
        if (currentBitmap == null || playingUriStr == null) {
            miniCover.setImageDrawable(defaultNote)
        }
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

    private fun loadPlaylistsFromPrefs() {
        playlists.clear()
        val jsonStr = prefs.getString("saved_playlists_json", "") ?: ""
        if (jsonStr.isEmpty()) {
            playlists.add(PlaylistData("Default"))
            return
        }
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val name = obj.getString("name")
                val urisArr = obj.optJSONArray("uris") ?: JSONArray()
                val listUris = mutableListOf<String>()
                for (j in 0 until urisArr.length()) {
                    listUris.add(urisArr.getString(j))
                }
                playlists.add(PlaylistData(name, listUris))
            }
        } catch (_: Exception) {}
        if (playlists.isEmpty()) playlists.add(PlaylistData("Default"))
    }

    private fun savePlaylistsToPrefs() {
        val arr = JSONArray()
        playlists.forEach { pl ->
            val uArr = JSONArray()
            pl.uris.forEach { uArr.put(it) }
            val obj = JSONObject().apply {
                put("name", pl.name)
                put("uris", uArr)
            }
            arr.put(obj)
        }
        prefs.edit().putString("saved_playlists_json", arr.toString()).apply()
    }


    private fun loadBookmarksFromPrefs() {
        bookmarks.clear()
        val jsonStr = prefs.getString("saved_bookmarks_json", "[]") ?: "[]"
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                bookmarks.add(
                    BookmarkData(
                        uriStr = obj.getString("uriStr"),
                        title = obj.getString("title"),
                        artist = obj.getString("artist"),
                        positionMs = obj.getLong("positionMs"),
                        isOnline = obj.optBoolean("isOnline", false),
                        artworkUrl = obj.optString("artworkUrl", "").ifEmpty { null }
                    )
                )
            }
        } catch (_: Exception) {}
    }

    private fun saveBookmarksToPrefs() {
        val arr = JSONArray()
        bookmarks.forEach { bm ->
            val obj = JSONObject().apply {
                put("uriStr", bm.uriStr)
                put("title", bm.title)
                put("artist", bm.artist)
                put("positionMs", bm.positionMs)
                put("isOnline", bm.isOnline)
                put("artworkUrl", bm.artworkUrl ?: "")
            }
            arr.put(obj)
        }
        prefs.edit().putString("saved_bookmarks_json", arr.toString()).apply()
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
        val song = playbackQueue.getOrNull(currentSong) ?: return
        toggleFavoriteSong(song)
    }

    private fun updateFavoriteIcon() {
        val song = playbackQueue.getOrNull(currentSong)
        val isFav = song != null && isSongFavorite(song)
        favButton.text = if (isFav) "♥" else "♡"
        favButton.setTextColor(if (isFav) neonPink else white)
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
                .setTitle("Звуковые эффекты")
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
                    styleVolumetricSeekBar(this, trackHeightDp = 8, thumbSizeDp = 18)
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
                .setTitle("ılı Звуковые эффекты Sq Music")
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
        when {
            drawerPanel.visibility == View.VISIBLE -> closeDrawer()
            playerScreen.visibility == View.VISIBLE -> closeFullPlayer()
            isSearchExpanded -> toggleSearchBar(false)
            else -> super.onBackPressed()
        }
    }

    private fun togglePlayPause() {
        val p = player ?: return
        if (p.isPlaying) {
            fadePlayerVolume(1f, 0f, 180L) {
                p.pause()
                p.volume = 1f
            }
        } else if (playbackQueue.isNotEmpty() || activeSongs.isNotEmpty()) {
            if (p.playbackState == Player.STATE_IDLE) {
                playSong(if (playbackQueue.isEmpty()) 0 else currentSong, openPlayer = false, keepQueue = playbackQueue.isNotEmpty())
            } else {
                p.volume = 0f
                p.play()
                fadePlayerVolume(0f, 1f, 220L)
            }
        }
    }

    private fun playPrevious() {
        if (playbackQueue.isEmpty()) return
        val nextIdx = if (isShuffle) playbackQueue.indices.random() else (currentSong - 1 + playbackQueue.size) % playbackQueue.size
        if (player?.isPlaying == true) {
            fadePlayerVolume(1f, 0f, 160L) {
                playSong(nextIdx, openPlayer = false, smoothIn = true, keepQueue = true)
            }
        } else {
            playSong(nextIdx, openPlayer = false, smoothIn = true, keepQueue = true)
        }
    }

    private fun playNext(auto: Boolean = false) {
        if (playbackQueue.isEmpty()) return
        if (auto && repeatMode == 0 && !isShuffle && currentSong == playbackQueue.size - 1) {
            player?.pause()
            player?.seekTo(0)
            return
        }
        val nextIdx = if (isShuffle) playbackQueue.indices.random() else (currentSong + 1) % playbackQueue.size
        if (!auto && player?.isPlaying == true) {
            fadePlayerVolume(1f, 0f, 160L) {
                playSong(nextIdx, openPlayer = false, smoothIn = true, keepQueue = true)
            }
        } else {
            playSong(nextIdx, openPlayer = false, smoothIn = true, keepQueue = true)
        }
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

    private fun styleVolumetricSeekBar(sb: SeekBar, trackHeightDp: Int, thumbSizeDp: Int) {
        val h = dp(trackHeightDp)
        val r = h / 2f

        val bgDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
            setColor(Color.argb(195, Color.red(darkPill), Color.green(darkPill), Color.blue(darkPill)))
            setStroke(dp(1), Color.argb(130, Color.red(neonPurple), Color.green(neonPurple), Color.blue(neonPurple)))
            setSize(-1, h)
        }

        val progressShape = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(neonPurple, neonPink)
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
            setSize(-1, h)
        }
        val clipProgress = ClipDrawable(progressShape, Gravity.START, ClipDrawable.HORIZONTAL)

        val layers = LayerDrawable(arrayOf(bgDrawable, clipProgress)).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
        }

        val thumbSize = dp(thumbSizeDp)
        val thumbDrawable = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(white, neonPink, neonPurple)
        ).apply {
            shape = GradientDrawable.OVAL
            setSize(thumbSize, thumbSize)
            setStroke(dp(2), white)
        }

        sb.progressDrawable = layers
        sb.thumb = thumbDrawable
        sb.splitTrack = false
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

    private fun getCircleBitmap(bitmap: Bitmap): Bitmap {
        val size = minOf(bitmap.width, bitmap.height)
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = size / 2f
        canvas.drawCircle(r, r, r, paint)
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
            val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 35000"
            val cursor = contentResolver.query(uri, projection, selection, null, "${MediaStore.Audio.Media.TITLE} ASC")

            val voicePattern = Regex("^\\d+_\\d{10,}$")

            cursor?.use {
                val idCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)

                while (it.moveToNext()) {
                    val id = it.getLong(idCol)
                    val name = it.getString(titleCol) ?: "Без названия"
                    if (voicePattern.matches(name.trim())) continue

                    val rawArtist = it.getString(artistCol)
                    val artist = if (rawArtist.isNullOrBlank() || rawArtist == "<unknown>") "Неизвестный артист" else rawArtist
                    localSongs.add(SongData(ContentUris.withAppendedId(uri, id), name, artist, isOnline = false))
                }
            }
            renderSongList(animated = true)
        } catch (_: Exception) {}
    }

    private fun fetchOnlineTracks(query: String) {
        val generation = ++searchGeneration
        onlineError = null
        isOnlineLoading = true
        if (currentSection == 1) renderSongList(animated = false)
        Thread {
            val loadedList = mutableListOf<SongData>()
            var failure: String? = null
            try {
                val term = URLEncoder.encode(query.trim().ifEmpty { "music" }, "UTF-8")
                val conn = (URL("https://itunes.apple.com/search?entity=song&limit=50&term=$term").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 10000
                }
                try {
                    if (conn.responseCode != 200) error("HTTP " + conn.responseCode)
                    val results = JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).optJSONArray("results") ?: JSONArray()
                    for (i in 0 until results.length()) {
                        val item = results.getJSONObject(i)
                        val stream = item.optString("previewUrl")
                        if (!stream.startsWith("https://")) continue
                        loadedList.add(SongData(Uri.parse(stream), item.optString("trackName") + " (фрагмент)", item.optString("artistName"), true, item.optString("artworkUrl100").ifEmpty { null }))
                    }
                } finally { conn.disconnect() }
            } catch (_: Exception) { failure = "Онлайн-каталог недоступен. Попробуйте позже." }
            runOnUiThread {
                if (generation != searchGeneration || isDestroyed) return@runOnUiThread
                onlineError = failure
                isOnlineLoading = false
                onlineSongs.clear()
                onlineSongs.addAll(loadedList)
                if (currentSection == 1) renderSongList(animated = true)
            }
        }.start()
    }

    private fun downloadOnlineTrack(song: SongData) {
        Toast.makeText(this, "Скачиваю: ${song.title}", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val safeName = "${song.artist} - ${song.title}"
                    .replace(Regex("[\\\\/:*?\"<>|]"), "_") + ".mp3"

                val conn = (URL(song.uri.toString()).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 15000
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                }

                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, safeName)
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                    put(MediaStore.Audio.Media.ARTIST, song.artist)
                    put(MediaStore.Audio.Media.TITLE, song.title)
                    put(MediaStore.Audio.Media.IS_MUSIC, 1)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/Sq Music")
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
                    runOnUiThread {
                        Toast.makeText(this, "Сохранено в Sq Music!", Toast.LENGTH_SHORT).show()
                        loadMusic()
                    }
                }
            } catch (_: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Ошибка скачивания", Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }


      private fun renderSongList(animated: Boolean = false) {
        list.removeAllViews()

        if (currentSection == 5) {
            libraryTitleText.text = "Закладки"
            trackCountText.text = "Сохранено таймкодов: ${bookmarks.size}"
            if (bookmarks.isEmpty()) {
                list.addView(TextView(this).apply {
                    text = "Закладок пока нет.\nНажмите ⚑ в плеере, чтобы запомнить момент."
                    textSize = 15f
                    setTextColor(Color.LTGRAY)
                    gravity = Gravity.CENTER
                    setPadding(dp(16), dp(36), dp(16), dp(16))
                })
                return
            }
            bookmarks.forEachIndexed { idx, bm ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12), dp(12), dp(10), dp(12))
                    background = neonPill(darkPill, dp(18), neonPurple, dp(1))
                }
                val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                col.addView(TextView(this).apply {
                    text = "⚑ ${bm.title}"
                    textSize = 16f
                    setTextColor(white)
                    typeface = Typeface.DEFAULT_BOLD
                    maxLines = 1
                })
                col.addView(TextView(this).apply {
                    text = "${bm.artist}  •  ${formatTime(bm.positionMs)}"
                    textSize = 13f
                    setTextColor(neonPink)
                    maxLines = 1
                })
                row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

                val delBm = TextView(this).apply {
                    text = "✕"
                    textSize = 16f
                    setTextColor(Color.LTGRAY)
                    gravity = Gravity.CENTER
                    attachSpringClick(0.85f) {
                        bookmarks.removeAt(idx)
                        saveBookmarksToPrefs()
                        drawerBookmarksBadge.text = bookmarks.size.toString()
                        renderSongList(animated = false)
                    }
                }
                row.addView(delBm, LinearLayout.LayoutParams(dp(40), dp(40)))
                row.attachSpringClick(0.97f) {
                    val song = SongData(Uri.parse(bm.uriStr), bm.title, bm.artist, bm.isOnline, bm.artworkUrl)
                    activeSongs.clear()
                    activeSongs.add(song)
                    playSong(0, openPlayer = true, seekToMs = bm.positionMs)
                }
                list.addView(row, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(0, dp(4), 0, dp(4))
                })
            }
            return
        }

        if (currentSection == 4) {
            activeSongs.clear()
            activeSongs.addAll(playbackQueue)
        } else {
            activeSongs.clear()
            if (currentSection == 1 && isOnlineLoading) {
                libraryTitleText.text = "Онлайн · фрагменты"
                trackCountText.text = "Загрузка каталога..."
                list.addView(TextView(this).apply {
                    text = "⏳ Загружаем фрагменты..."
                    textSize = 15f
                    setTextColor(neonViolet)
                    gravity = Gravity.CENTER
                    setPadding(dp(16), dp(40), dp(16), dp(16))
                })
                return
            }

            var sourceList: List<SongData> = when (currentSection) {
                0 -> localSongs
                1 -> onlineSongs
                2 -> savedFavorites
                3 -> recentSongs
                6 -> {
                    val pl = playlists.getOrNull(selectedPlaylistIndex)
                    if (pl == null) emptyList()
                    else {
                        val allKnown = (localSongs + savedFavorites + onlineSongs).associateBy { it.uri.toString() }
                        pl.uris.mapNotNull { allKnown[it] }
                    }
                }
                else -> localSongs
            }

            if (currentSection != 1 && searchQuery.isNotEmpty()) {
                val q = searchQuery.lowercase()
                sourceList = sourceList.filter {
                    it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
                }
            }

            if (currentSection == 0) {
                sourceList = when (sortMode) {
                    1 -> sourceList.sortedBy { it.artist.lowercase() }
                    2 -> sourceList.reversed()
                    else -> sourceList.sortedBy { it.title.lowercase() }
                }
            }
            activeSongs.addAll(sourceList)
        }

        val sectionName = when (currentSection) {
            0 -> "Моя музыка"
            1 -> "Онлайн · фрагменты"
            2 -> "Избранное"
            3 -> "Недавние"
            4 -> "Очередь"
            6 -> playlists.getOrNull(selectedPlaylistIndex)?.name ?: "Плейлист"
            else -> "Медиатека"
        }
        libraryTitleText.text = sectionName
        trackCountText.text = "Треков: ${activeSongs.size} ⌄"

        if (activeSongs.isEmpty()) {
            list.addView(TextView(this).apply {
                text = if (currentSection == 1) onlineError ?: "Треки не найдены" else "Список пока пуст"
                textSize = 15f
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
                setPadding(dp(12), dp(10), dp(8), dp(10))
                background = GradientDrawable().apply {
                    setColor(if (isPlayingNow) bgMid else darkPill)
                    cornerRadius = dp(18).toFloat()
                    setStroke(if (isPlayingNow) dp(2) else dp(1), if (isPlayingNow) neonPink else Color.argb(90, 147, 51, 234))
                }
            }

            val thumb = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageDrawable(defaultNote)
            }
            row.addView(thumb, LinearLayout.LayoutParams(dp(50), dp(50)).apply { setMargins(0, 0, dp(12), 0) })

            val infoCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val titlePrefix = if (isPlayingNow) "▶  " else if (song.isOnline) "☁ " else ""
            infoCol.addView(TextView(this).apply {
                text = "$titlePrefix${song.title}"
                textSize = 16f
                setTextColor(if (isPlayingNow) neonPink else white)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
            })
            infoCol.addView(TextView(this).apply {
                text = song.artist
                textSize = 13f
                setTextColor(Color.rgb(185, 180, 210))
                maxLines = 1
                setPadding(0, dp(2), 0, 0)
            })
            row.addView(infoCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            if (song.isOnline && !song.title.endsWith(" (фрагмент)")) {
                val dlBtn = TextView(this).apply {
                    text = "⬇"
                    textSize = 18f
                    setTextColor(neonPink)
                    gravity = Gravity.CENTER
                    attachSpringClick(0.85f) { downloadOnlineTrack(song) }
                }
                row.addView(dlBtn, LinearLayout.LayoutParams(dp(40), dp(44)))
            }

            val moreBtn = TextView(this).apply {
                text = "⋮"
                textSize = 20f
                setTextColor(neonViolet)
                gravity = Gravity.CENTER
                attachSpringClick(0.85f) { showAddToPlaylistDialog(song) }
            }
            row.addView(moreBtn, LinearLayout.LayoutParams(dp(40), dp(44)))

            if (animated && index < 12) {
                row.alpha = 0f
                row.translationY = dp(12).toFloat()
                row.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay((index * 22L).coerceAtMost(220L))
                    .setDuration(220)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }

            list.addView(row, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dp(4), 0, dp(4))
            })

            Thread {
                try {
                    val bmp = loadSongBitmap(song, 150)
                    if (bmp != null) {
                        val roundedBmp = getRoundedBitmap(bmp, dp(12).toFloat())
                        runOnUiThread {
                            thumb.alpha = 0f
                            thumb.setImageBitmap(roundedBmp)
                            thumb.animate().alpha(1f).setDuration(200).start()
                        }
                    }
                } catch (_: Exception) {}
            }.start()

            row.attachSpringClick(0.97f) {
                playSong(index, openPlayer = true, smoothIn = true)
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
    private fun playSong(index: Int, openPlayer: Boolean, smoothIn: Boolean = false, seekToMs: Long = 0L, keepQueue: Boolean = false) {
        if (!keepQueue) playbackQueue = activeSongs.toList()
        val song = playbackQueue.getOrNull(index) ?: return
        try {
            currentSong = index
            playingUriStr = song.uri.toString()

            recentSongs.removeAll { it.uri.toString() == playingUriStr }
            recentSongs.add(0, song)
            if (recentSongs.size > 40) recentSongs.removeAt(recentSongs.lastIndex)

            player?.setMediaItem(MediaItem.fromUri(song.uri))
            player?.prepare()
            if (seekToMs > 0L) player?.seekTo(seekToMs)
            if (smoothIn) {
                player?.volume = 0f
                player?.play()
                fadePlayerVolume(0f, 1f, 260L)
            } else {
                player?.volume = 1f
                player?.play()
            }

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

            miniProgress.progress = 0
            timeCombinedText.text = "0:00 / 0:00"
            vinylView.progressRatio = 0f
            vinylView.coverBitmap = defaultNoteBitmap
            vinylView.invalidate()
            miniCover.setImageDrawable(defaultNote)
            currentBitmap = defaultNoteBitmap

            updateFavoriteIcon()
            renderSongList(animated = false)
            updateHomeWidget()

            Thread {
                val bmp = loadSongBitmap(song, 650)
                if (bmp != null) {
                    currentBitmap = bmp
                    val miniRounded = getRoundedBitmap(bmp, dp(12).toFloat())
                    runOnUiThread {
                        if (playingUriStr == song.uri.toString()) {
                            vinylView.coverBitmap = bmp
                            vinylView.invalidate()
                            miniCover.setImageBitmap(miniRounded)
                            updateNotification()
                            updateHomeWidget()
                        }
                    }
                }
            }.start()

            if (openPlayer) openFullPlayer()
            updateNotification()
        } catch (_: Exception) {}
    }

    private fun updateHomeWidget() {
        try {
            val song = playbackQueue.getOrNull(currentSong)
            val isPlaying = player?.isPlaying == true
            prefs.edit()
                .putString("widget_title", song?.title ?: "Sq Music")
                .putString("widget_artist", song?.artist ?: "Выбери трек")
                .putBoolean("widget_playing", isPlaying)
                .apply()

            val intent = Intent(this, MusicWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                val ids = AppWidgetManager.getInstance(application)
                    .getAppWidgetIds(ComponentName(application, MusicWidgetProvider::class.java))
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            sendBroadcast(intent)
        } catch (_: Exception) {}
    }

    private fun setupMediaAndNotifications() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "Воспроизведение Sq Music", NotificationManager.IMPORTANCE_LOW)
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
        val song = playbackQueue.getOrNull(currentSong) ?: return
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
        handler.removeCallbacks(sleepTask)
        onlineSearchRunnable?.let { handler.removeCallbacks(it) }
        fadeRunnable?.let { handler.removeCallbacks(it) }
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
