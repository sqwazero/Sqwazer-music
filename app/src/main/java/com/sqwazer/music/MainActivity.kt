package com.sqwazer.music

import android.app.Activity
import android.os.Bundle
import android.Manifest
import android.content.pm.PackageManager
import android.provider.MediaStore
import android.widget.ImageView
import android.graphics.BitmapFactory
import android.widget.*
import android.view.Gravity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.MediaItem

class MainActivity : Activity() {

    private var player: ExoPlayer? = null
    private lateinit var list: LinearLayout
    private lateinit var songTitle: TextView
    private lateinit var songArtist: TextView
    private lateinit var cover: ImageView
    private val songs = mutableListOf<MediaItem>()
    private val songNames = mutableListOf<String>()
    private val songCovers = mutableListOf<android.net.Uri?>()
private val songArtists = mutableListOf<String>()
    private var currentSong = 0

    private val bg = Color.rgb(12, 16, 34)
    private val purple = Color.rgb(139, 92, 246)
    private val white = Color.WHITE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = bg
        window.navigationBarColor = bg

        player = ExoPlayer.Builder(this).build()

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
    setBackgroundColor(Color.rgb(25, 28, 50))
    background = rounded(Color.rgb(25, 28, 50), 30)
    setPadding(8, 8, 8, 8)
}

        val coverParams = LinearLayout.LayoutParams(
            -1, 190
        )
        coverParams.setMargins(0, 25, 0, 20)
        root.addView(cover, coverParams)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 18, 18, 18)
            background = rounded(
                Color.rgb(40, 43, 76), 24
            )
        }

        songTitle = TextView(this).apply {
            text = "Выбери песню"
            textSize = 22f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        card.addView(songTitle)

        songArtist = TextView(this).apply {
            text = "SQWAZER MUSIC"
            textSize = 13f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }
        card.addView(songArtist)

        val controls = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            orientation = LinearLayout.HORIZONTAL
        }

        val previous = makeButton("⏮")
        val play = makeButton("▶")
        val next = makeButton("⏭")

        controls.addView(previous)
        controls.addView(play)
        controls.addView(next)

        card.addView(controls)

        previous.setOnClickListener {
            if (songs.isNotEmpty()) {
                currentSong =
                    (currentSong - 1 + songs.size) % songs.size
                playSong(currentSong)
            }
        }

        next.setOnClickListener {
            if (songs.isNotEmpty()) {
                currentSong = (currentSong + 1) % songs.size
                playSong(currentSong)
            }
        }

        play.setOnClickListener {
            player?.let {
                if (it.isPlaying) {
                    it.pause()
                    play.text = "▶"
                } else {
                    if (songs.isNotEmpty()) {
                        it.play()
                        play.text = "Ⅱ"
                    }
                }
            }
        }

        
val scan = makeButton("СКАНИРОВАТЬ МУЗЫКУ")
scan.textSize = 14f

scan.layoutParams = LinearLayout.LayoutParams(
    LinearLayout.LayoutParams.MATCH_PARENT,
    48
).apply {
    setMargins(0, 12, 0, 4)
}

card.addView(scan)


        scan.setOnClickListener {
            checkPermission()
        }

        root.addView(card)

        val libraryTitle = TextView(this).apply {
            text = "МОЯ МУЗЫКА"
            textSize = 17f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(4, 20, 0, 12)
        }
        root.addView(libraryTitle)

        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val scroll = ScrollView(this)
        scroll.addView(list)
        root.addView(
            scroll,
            LinearLayout.LayoutParams(-1, 0, 1f)
        )

        setContentView(root)
        checkPermission()
    }

    private fun rounded(color: Int, radius: Int) =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
            setStroke(1, Color.rgb(90, 100, 160))
        }

    

private fun makeButton(textValue: String): TextView {
    return TextView(this).apply {
        text = textValue
        textSize = 15f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD
        background = rounded(
            Color.rgb(115, 75, 220), 22
        )
        setPadding(8, 4, 8, 4)

        val p = LinearLayout.LayoutParams(
            0, 48, 1f
        )
        p.setMargins(4, 8, 4, 8)
        layoutParams = p
    }
}



    private fun checkPermission() {
        val permission =
            if (android.os.Build.VERSION.SDK_INT >= 33)
                Manifest.permission.READ_MEDIA_AUDIO
            else
                Manifest.permission.READ_EXTERNAL_STORAGE

        if (ContextCompat.checkSelfPermission(
                this, permission
            ) == PackageManager.PERMISSION_GRANTED) {
            loadMusic()
        } else {
            ActivityCompat.requestPermissions(
                this, arrayOf(permission), 100
            )
        }
    }

    private fun loadMusic() {
        try {
            list.removeAllViews()
            songs.clear()
            songNames.clear()
            songArtists.clear()
            songCovers.clear()

            val uri = if (android.os.Build.VERSION.SDK_INT >= 29) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }

            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST
            )

            val cursor = contentResolver.query(
                uri,
                projection,
                "${MediaStore.Audio.Media.IS_MUSIC} != 0",
                null,
                MediaStore.Audio.Media.TITLE + " ASC"
            )

            cursor?.use {
                val idCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)

                while (it.moveToNext()) {
                    val id = it.getLong(idCol)
                    val name = it.getString(titleCol) ?: "Без названия"
                    val artist = it.getString(artistCol) ?: "Неизвестный артист"

                    val songUri = android.content.ContentUris.withAppendedId(uri, id)

                    songs.add(MediaItem.fromUri(songUri))
                    songNames.add(name)
                    songArtists.add(artist)
                    songCovers.add(songUri)

                    val button = TextView(this).apply {
                        text = "$name\n$artist"
                        textSize = 15f
                        setTextColor(Color.WHITE)
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(18, 8, 18, 8)
                        background = rounded(
                            Color.rgb(38, 42, 72), 18
                        )
                    }

                    val params = LinearLayout.LayoutParams(-1, 65)
                    params.setMargins(0, 4, 0, 4)
                    list.addView(button, params)

                    val index = songs.size - 1
                    button.setOnClickListener {
                        currentSong = index
                        playSong(index)
                    }
                }
            }

            if (songs.isEmpty()) {
                songTitle.text = "Музыка не найдена"
            }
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
            cover.setImageDrawable(null)

            val songUri = songCovers.getOrNull(index)
            if (songUri != null) {
                try {
                    if (android.os.Build.VERSION.SDK_INT >= 29) {
                        val bitmap = contentResolver.loadThumbnail(
                            songUri,
                            android.util.Size(500, 500),
                            null
                        )
                        cover.setImageBitmap(bitmap)
                    } else {
                        val retriever = android.media.MediaMetadataRetriever()
                        retriever.setDataSource(this, songUri)
                        val art = retriever.embeddedPicture
                        if (art != null) {
                            val bitmap = BitmapFactory.decodeByteArray(art, 0, art.size)
                            cover.setImageBitmap(bitmap)
                        }
                        retriever.release()
                    }
                } catch (e: Exception) {
                    cover.setImageDrawable(null)
                }
            }
        } catch (e: Exception) {
            songTitle.text = "Ошибка воспроизведения"
        }
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }
}
        if (songs.isEmpty()) {
            songTitle.text = "Музыка не найдена"
        }
    }

    private fun playSong(index: Int) {
        if (index !in songs.indices) return

        currentSong = index
        player?.setMediaItem(songs[index])
        player?.prepare()
        player?.play()

        songTitle.text = songNames[index]
songArtist.text = songArtists[index]
        cover.setImageDrawable(null)

try {
    songCovers.getOrNull(index)?.let {
        cover.setImageURI(it)
    }
} catch (e: Exception) {
    cover.setImageDrawable(null)
}
    }
    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }
}
