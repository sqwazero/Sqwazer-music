package com.sqwazer.music

import android.Manifest
import android.app.Activity
import android.content.ContentUris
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
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Size
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer

class MainActivity : Activity() {

    private var player: ExoPlayer? = null
    private lateinit var list: LinearLayout
    private lateinit var songTitle: TextView
    private lateinit var songArtist: TextView
    private lateinit var cover: ImageView
    private lateinit var playButton: TextView
    private lateinit var defaultNote: BitmapDrawable

    private lateinit var seekBar: SeekBar
    private lateinit var currentTimeText: TextView
    private lateinit var totalTimeText: TextView
    private var isSeeking = false
    private val handler = Handler(Looper.getMainLooper())

    private val songs = mutableListOf<MediaItem>()
    private val songNames = mutableListOf<String>()
    private val songCovers = mutableListOf<Uri?>()
    private val songArtists = mutableListOf<String>()
    private var currentSong = 0

    private val bg = Color.rgb(12, 16, 34)
    private val white = Color.WHITE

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
        player = ExoPlayer.Builder(this).build()
        defaultNote = createNoteDrawable()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 30, 22, 18)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(bg, Color.rgb(35, 25, 75), bg)
            )
        }

        val header = TextView(this).apply {
            text = "SQWAZER MUSIC"
            textSize = 25f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        root.addView(header)

        val subtitle = TextView(this).apply {
            text = "YOUR MUSIC. YOUR WORLD."
            textSize = 11f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }
        root.addView(subtitle)

        cover = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = rounded(Color.rgb(25, 28, 50), 30)
            setPadding(8, 8, 8, 8)
            setImageDrawable(defaultNote)
        }
        val coverParams = LinearLayout.LayoutParams(460, 460).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setMargins(0, 16, 0, 16)
        }
        root.addView(cover, coverParams)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 16, 18, 16)
            background = rounded(Color.rgb(40, 43, 76), 24)
        }

        songTitle = TextView(this).apply {
            text = "Выбери песню"
            textSize = 20f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
        }
        card.addView(songTitle)

        songArtist = TextView(this).apply {
            text = "SQWAZER MUSIC"
            textSize = 13f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            maxLines = 1
        }
        card.addView(songArtist)

        val progressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 10, 0, 4)
        }

        currentTimeText = TextView(this).apply {
            text = "0:00"
            textSize = 12f
            setTextColor(Color.LTGRAY)
        }

        seekBar = SeekBar(this).apply {
            progressDrawable?.setColorFilter(Color.rgb(139, 92, 246), PorterDuff.Mode.SRC_IN)
            thumb?.setColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
        }

        totalTimeText = TextView(this).apply {
            text = "0:00"
            textSize = 12f
            setTextColor(Color.LTGRAY)
        }

        progressRow.addView(currentTimeText)
        progressRow.addView(seekBar, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(8, 0, 8, 0)
        })
        progressRow.addView(totalTimeText)
        card.addView(progressRow)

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
        val previous = makeButton("⏮")
        playButton = makeButton("▶")
        val next = makeButton("⏭")
        controls.addView(previous)
        controls.addView(playButton)
        controls.addView(next)
        card.addView(controls)

        previous.setOnClickListener {
            if (songs.isNotEmpty()) {
                currentSong = (currentSong - 1 + songs.size) % songs.size
                playSong(currentSong)
            }
        }
        next.setOnClickListener {
            if (songs.isNotEmpty()) {
                currentSong = (currentSong + 1) % songs.size
                playSong(currentSong)
            }
        }
        playButton.setOnClickListener {
            player?.let {
                if (it.isPlaying) {
                    it.pause()
                    playButton.text = "▶"
                } else if (songs.isNotEmpty()) {
                    it.play()
                    playButton.text = "Ⅱ"
                }
            }
        }

        val scan = makeButton("СКАНИРОВАТЬ МУЗЫКУ")
        scan.textSize = 14f
        scan.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 46
        ).apply { setMargins(0, 8, 0, 2) }
        card.addView(scan)
        scan.setOnClickListener { checkPermission() }
        root.addView(card)

        val libraryTitle = TextView(this).apply {
            text = "МОЯ МУЗЫКА"
            textSize = 17f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(4, 16, 0, 10)
        }
        root.addView(libraryTitle)

        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this)
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        setContentView(root)
        handler.post(updateProgressTask)
        checkPermission()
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

    private fun makeButton(textValue: String) = TextView(this).apply {
        text = textValue
        textSize = 15f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD
        background = rounded(Color.rgb(115, 75, 220), 22)
        setPadding(8, 4, 8, 4)
        layoutParams = LinearLayout.LayoutParams(0, 46, 1f).apply { setMargins(4, 6, 4, 6) }
    }

    private fun createNoteDrawable(): BitmapDrawable {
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
        return BitmapDrawable(resources, bmp)
    }

    private fun checkPermission() {
        val perm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE
        if (ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED) {
            loadMusic()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(perm), 100)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            loadMusic()
        } else {
            songTitle.text = "Нет доступа к музыке"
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

            val projection = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST)
            val cursor = contentResolver.query(uri, projection, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, "${MediaStore.Audio.Media.TITLE} ASC")

            cursor?.use {
                val idCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)

                while (it.moveToNext()) {
                    val id = it.getLong(idCol)
                    val name = it.getString(titleCol) ?: "Без названия"
                    val artist = it.getString(artistCol) ?: "Неизвестный артист"
                    val songUri = ContentUris.withAppendedId(uri, id)

                    songs.add(MediaItem.fromUri(songUri))
                    songNames.add(name)
                    songArtists.add(artist)
                    songCovers.add(songUri)

                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(12, 8, 16, 8)
                        background = rounded(Color.rgb(38, 42, 72), 18)
                    }

                    val thumb = ImageView(this).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageDrawable(defaultNote)
                    }
                    val thumbParams = LinearLayout.LayoutParams(54, 54).apply {
                        setMargins(0, 0, 14, 0)
                    }
                    row.addView(thumb, thumbParams)

                    val textView = TextView(this).apply {
                        text = "$name\n$artist"
                        textSize = 14f
                        setTextColor(Color.WHITE)
                        maxLines = 2
                    }
                    row.addView(textView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

                    list.addView(row, LinearLayout.LayoutParams(-1, 74).apply { setMargins(0, 4, 0, 4) })

                    Thread {
                        try {
                            val bmp = if (Build.VERSION.SDK_INT >= 29) {
                                contentResolver.loadThumbnail(songUri, Size(120, 120), null)
                            } else {
                                val retriever = MediaMetadataRetriever()
                                retriever.setDataSource(this, songUri)
                                val art = retriever.embeddedPicture
                                retriever.release()
                                if (art != null) BitmapFactory.decodeByteArray(art, 0, art.size) else null
                            }
                            if (bmp != null) {
                                runOnUiThread { thumb.setImageBitmap(bmp) }
                            }
                        } catch (_: Exception) {}
                    }.start()

                    val index = songs.size - 1
                    row.setOnClickListener {
                        currentSong = index
                        playSong(index)
                    }
                }
            }
            if (songs.isEmpty()) songTitle.text = "Музыка не найдена"
        } catch (e: Exception) {
            songTitle.text = "Ошибка сканирования"
        }
    }

    private fun playSong(index: Int) {
        if (index !in songs.indices) return
        try {
            currentSong = index
            player?.setMediaItem(songs[index])
            player?.prepare()
            player?.play()

            songTitle.text = songNames[index]
            songArtist.text = songArtists[index]
            playButton.text = "Ⅱ"
            seekBar.progress = 0
            currentTimeText.text = "0:00"
            cover.setImageDrawable(defaultNote)

            songCovers.getOrNull(index)?.let { songUri ->
                try {
                    if (Build.VERSION.SDK_INT >= 29) {
                        cover.setImageBitmap(contentResolver.loadThumbnail(songUri, Size(520, 520), null))
                    } else {
                        val retriever = MediaMetadataRetriever()
                        retriever.setDataSource(this, songUri)
                        retriever.embeddedPicture?.let { art ->
                            cover.setImageBitmap(BitmapFactory.decodeByteArray(art, 0, art.size))
                        }
                        retriever.release()
                    }
                } catch (_: Exception) {
                    cover.setImageDrawable(defaultNote)
                }
            }
        } catch (e: Exception) {
            songTitle.text = "Ошибка воспроизведения"
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(updateProgressTask)
        player?.release()
        player = null
        super.onDestroy()
    }
}
