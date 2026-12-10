package com.sqwazer.music

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadataRetriever
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Size
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

class MainActivity : Activity() {

    private var player: ExoPlayer? = null
    private lateinit var listScreen: LinearLayout
    private lateinit var playerScreen: LinearLayout
    private lateinit var list: LinearLayout

    private lateinit var songTitle: TextView
    private lateinit var songArtist: TextView
    private lateinit var cover: ImageView
    private lateinit var playButton: TextView
    private lateinit var shuffleButton: TextView
    private lateinit var repeatButton: TextView
    private lateinit var seekBar: SeekBar
    private lateinit var currentTimeText: TextView
    private lateinit var totalTimeText: TextView

    private lateinit var miniPlayer: LinearLayout
    private lateinit var miniCover: ImageView
    private lateinit var miniTitle: TextView
    private lateinit var miniArtist: TextView
    private lateinit var miniPlayButton: TextView

    private lateinit var defaultNote: BitmapDrawable
    private lateinit var defaultNoteBitmap: Bitmap
    private var currentBitmap: Bitmap? = null

    private var isSeeking = false
    private val handler = Handler(Looper.getMainLooper())

    private val songs = mutableListOf<MediaItem>()
    private val songNames = mutableListOf<String>()
    private val songCovers = mutableListOf<Uri?>()
    private val songArtists = mutableListOf<String>()
    private var currentSong = 0

    private var isShuffle = false
    private var repeatMode = 0

    private val bg = Color.rgb(12, 16, 34)
    private val white = Color.WHITE
    private val purpleActive = Color.rgb(139, 92, 246)
    private val btnInactive = Color.rgb(55, 58, 95)

    private var mediaSession: MediaSession? = null
    private val CHANNEL_ID = "sqwazer_music_channel"
    private val NOTIF_ID = 101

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
                        currentTimeText.text = formatTime(position)
                        totalTimeText.text = formatTime(duration)
                    }
                }
            }
            handler.postDelayed(this, 500)
        }
    }
        override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg

        defaultNoteBitmap = createNoteBitmap()
        defaultNote = BitmapDrawable(resources, defaultNoteBitmap)

        setupMediaAndNotifications()

        player = ExoPlayer.Builder(this).build().apply {
            addListener(object : Player.Listener {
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
                intArrayOf(bg, Color.rgb(35, 25, 75), bg)
            )
        }

        listScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 28, 22, 16)
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 0, 4, 14)
        }

        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleCol.addView(TextView(this).apply {
            text = "SQWAZER MUSIC"
            textSize = 22f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
        })
        titleCol.addView(TextView(this).apply {
            text = "МОЯ МЕДИАТЕКА"
            textSize = 11f
            setTextColor(Color.LTGRAY)
        })
        topBar.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val scanBtn = TextView(this).apply {
            text = "↻ СКАНИРОВАТЬ"
            textSize = 12f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(purpleActive, 18)
            setPadding(16, 12, 16, 12)
            setOnClickListener { checkPermissionsAndLoad() }
        }
        topBar.addView(scanBtn)
        listScreen.addView(topBar)

        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this)
        scroll.addView(list)
        listScreen.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        miniPlayer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(14, 10, 14, 10)
            background = rounded(Color.rgb(45, 48, 86), 22)
            visibility = View.GONE
            setOnClickListener { openFullPlayer() }
        }

        miniCover = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageDrawable(defaultNote)
        }
        miniPlayer.addView(miniCover, LinearLayout.LayoutParams(62, 62).apply { setMargins(0, 0, 14, 0) })

        val miniTextCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        miniTitle = TextView(this).apply {
            text = "Не выбрано"
            textSize = 15f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
        }
        miniArtist = TextView(this).apply {
            text = "SQWAZER MUSIC"
            textSize = 12f
            setTextColor(Color.LTGRAY)
            maxLines = 1
        }
        miniTextCol.addView(miniTitle)
        miniTextCol.addView(miniArtist)
        miniPlayer.addView(miniTextCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        miniPlayButton = TextView(this).apply {
            text = "▶"
            textSize = 18f
            setTextColor(white)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(purpleActive, 20)
            setOnClickListener { togglePlayPause() }
        }
        miniPlayer.addView(miniPlayButton, LinearLayout.LayoutParams(64, 64).apply { setMargins(10, 0, 0, 0) })

        listScreen.addView(miniPlayer, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, 10, 0, 0)
        })
        playerScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 24)
            visibility = View.GONE
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val playerTopBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 16)
        }
        val backBtn = TextView(this).apply {
            text = "⌄  К СПИСКУ ПЕСЕН"
            textSize = 13f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(btnInactive, 18)
            setPadding(18, 12, 18, 12)
            setOnClickListener { closeFullPlayer() }
        }
        playerTopBar.addView(backBtn)
        playerScreen.addView(playerTopBar, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT))

        cover = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = rounded(Color.rgb(25, 28, 50), 34)
            setPadding(10, 10, 10, 10)
            setImageDrawable(defaultNote)
        }
        playerScreen.addView(cover, LinearLayout.LayoutParams(560, 560).apply {
            setMargins(0, 20, 0, 28)
        })

        songTitle = TextView(this).apply {
            text = "Выбери песню"
            textSize = 23f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 2
        }
        playerScreen.addView(songTitle)

        songArtist = TextView(this).apply {
            text = "SQWAZER MUSIC"
            textSize = 15f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(0, 6, 0, 22)
        }
        playerScreen.addView(songArtist)

        val progressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 8, 0, 20)
        }
        currentTimeText = TextView(this).apply { text = "0:00"; textSize = 13f; setTextColor(Color.LTGRAY) }
        seekBar = SeekBar(this).apply {
            progressDrawable?.setColorFilter(purpleActive, PorterDuff.Mode.SRC_IN)
            thumb?.setColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
        }
        totalTimeText = TextView(this).apply { text = "0:00"; textSize = 13f; setTextColor(Color.LTGRAY) }

        progressRow.addView(currentTimeText)
        progressRow.addView(seekBar, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(10, 0, 10, 0)
        })
        progressRow.addView(totalTimeText)
        playerScreen.addView(progressRow, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT))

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

        shuffleButton = makeControlBtn("🔀", btnInactive).apply {
            setOnClickListener {
                isShuffle = !isShuffle
                background = rounded(if (isShuffle) purpleActive else btnInactive, 22)
            }
        }
        val prevBtn = makeControlBtn("⏮", purpleActive).apply { setOnClickListener { playPrevious() } }
        playButton = makeControlBtn("▶", purpleActive).apply {
            textSize = 20f
            setOnClickListener { togglePlayPause() }
        }
        val nextBtn = makeControlBtn("⏭", purpleActive).apply { setOnClickListener { playNext() } }
        repeatButton = makeControlBtn("🔁", btnInactive).apply {
            setOnClickListener {
                repeatMode = (repeatMode + 1) % 3
                when (repeatMode) {
                    0 -> { text = "🔁"; background = rounded(btnInactive, 22) }
                    1 -> { text = "🔁"; background = rounded(purpleActive, 22) }
                    2 -> { text = "🔂"; background = rounded(purpleActive, 22) }
                }
            }
        }

        controls.addView(shuffleButton)
        controls.addView(prevBtn)
        controls.addView(playButton)
        controls.addView(nextBtn)
        controls.addView(repeatButton)
        playerScreen.addView(controls, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT))

        rootContainer.addView(listScreen, FrameLayout.LayoutParams(-1, -1))
        rootContainer.addView(playerScreen, FrameLayout.LayoutParams(-1, -1))

        setContentView(rootContainer)
        handler.post(updateProgressTask)
        checkPermissionsAndLoad()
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
        if (playerScreen.visibility == View.VISIBLE) {
            closeFullPlayer()
        } else {
            super.onBackPressed()
        }
    }

    private fun togglePlayPause() {
        player?.let {
            if (it.isPlaying) {
                it.pause()
            } else if (songs.isNotEmpty()) {
                if (it.playbackState == Player.STATE_IDLE) {
                    playSong(currentSong, openPlayer = false)
                } else {
                    it.play()
                }
            }
        }
    }

    private fun playPrevious() {
        if (songs.isEmpty()) return
        currentSong = if (isShuffle) {
            songs.indices.random()
        } else {
            (currentSong - 1 + songs.size) % songs.size
        }
        playSong(currentSong, openPlayer = false)
    }

    private fun playNext(auto: Boolean = false) {
        if (songs.isEmpty()) return
        if (auto && repeatMode == 0 && !isShuffle && currentSong == songs.size - 1) {
            player?.pause()
            player?.seekTo(0)
            return
        }
        currentSong = if (isShuffle) {
            songs.indices.random()
        } else {
            (currentSong + 1) % songs.size
        }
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

    private fun makeControlBtn(textValue: String, bgColor: Int) = TextView(this).apply {
        text = textValue
        textSize = 16f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD
        background = rounded(bgColor, 22)
        setPadding(6, 18, 6, 18)
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(5, 6, 5, 6)
        }
    }

    private fun createNoteBitmap(): Bitmap {
        val size = 200
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(65, 55, 125)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), 32f, 32f, paint)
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

        if (needed.isEmpty()) {
            loadMusic()
        } else {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), 100)
        }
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
            list.removeAllViews()
            songs.clear()
            songNames.clear()
            songArtists.clear()
            songCovers.clear()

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
                    val songUri = ContentUris.withAppendedId(uri, id)

                    songs.add(MediaItem.fromUri(songUri))
                    songNames.add(name)
                    songArtists.add(artist)
                    songCovers.add(songUri)

                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(14, 12, 16, 12)
                        background = rounded(Color.rgb(38, 42, 72), 18)
                    }

                    val thumb = ImageView(this).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageDrawable(defaultNote)
                    }
                    row.addView(thumb, LinearLayout.LayoutParams(68, 68).apply { setMargins(0, 0, 14, 0) })

                    val textView = TextView(this).apply {
                        text = "$name\n$artist"
                        textSize = 14f
                        setTextColor(Color.WHITE)
                        maxLines = 2
                    }
                    row.addView(textView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

                    list.addView(row, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        setMargins(0, 5, 0, 5)
                    })

                    Thread {
                        try {
                            val bmp = loadSongBitmap(songUri, 120)
                            if (bmp != null) runOnUiThread { thumb.setImageBitmap(bmp) }
                        } catch (_: Exception) {}
                    }.start()

                    val index = songs.size - 1
                    row.setOnClickListener {
                        currentSong = index
                        playSong(index, openPlayer = true)
                    }
                }
            }
        } catch (_: Exception) {}
    }

    private fun loadSongBitmap(songUri: Uri, reqSize: Int): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                contentResolver.loadThumbnail(songUri, Size(reqSize, reqSize), null)
            } else {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(this, songUri)
                val art = retriever.embeddedPicture
                retriever.release()
                if (art != null) BitmapFactory.decodeByteArray(art, 0, art.size) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun playSong(index: Int, openPlayer: Boolean) {
        if (index !in songs.indices) return
        try {
            currentSong = index
            player?.setMediaItem(songs[index])
            player?.prepare()
            player?.play()

            val title = songNames[index]
            val artist = songArtists[index]

            songTitle.text = title
            songArtist.text = artist
            miniTitle.text = title
            miniArtist.text = artist
            miniPlayer.visibility = View.VISIBLE

            seekBar.progress = 0
            currentTimeText.text = "0:00"

            val bmp = songCovers.getOrNull(index)?.let { loadSongBitmap(it, 560) }
            currentBitmap = bmp ?: defaultNoteBitmap

            if (bmp != null) {
                cover.setImageBitmap(bmp)
                miniCover.setImageBitmap(bmp)
            } else {
                cover.setImageDrawable(defaultNote)
                miniCover.setImageDrawable(defaultNote)
            }

            if (openPlayer) openFullPlayer()
            updateNotification()
        } catch (_: Exception) {}
    }

    private fun setupMediaAndNotifications() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "Воспроизведение музыки", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }

        mediaSession = MediaSession(this, "SqwazerMusicSession").apply {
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
        if (songs.isEmpty()) return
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
                .setContentTitle(songNames.getOrNull(currentSong) ?: "SQWAZER MUSIC")
                .setContentText(songArtists.getOrNull(currentSong) ?: "")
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
        mediaSession?.release()
        player?.release()
        player = null
        super.onDestroy()
    }
}
