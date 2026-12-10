package com.sqwazer.music

import android.app.Activity
import android.os.Bundle
import android.Manifest
import android.content.pm.PackageManager
import android.provider.MediaStore
import android.widget.*
import android.view.Gravity
import android.graphics.Color
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.MediaItem

class MainActivity : Activity() {

    private var player: ExoPlayer? = null
    private lateinit var list: LinearLayout
    private val songs = mutableListOf<MediaItem>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.rgb(12, 15, 30)
        window.navigationBarColor = Color.rgb(12, 15, 30)

        player = ExoPlayer.Builder(this).build()

        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setPadding(24, 35, 24, 24)
        layout.setBackgroundColor(Color.rgb(12, 15, 30))

        val title = TextView(this)
        title.text = "SQWAZER MUSIC"
        title.textSize = 28f
        title.setTextColor(Color.WHITE)
        title.gravity = Gravity.CENTER
        layout.addView(title)

        val subtitle = TextView(this)
        subtitle.text = "Твоя музыка. Твой мир."
        subtitle.setTextColor(Color.LTGRAY)
        subtitle.gravity = Gravity.CENTER
        layout.addView(subtitle)

        val scan = Button(this)
        scan.text = "СКАНИРОВАТЬ МУЗЫКУ"
        layout.addView(scan)

        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL

        val scroll = ScrollView(this)
        scroll.addView(list)
        layout.addView(
            scroll,
            LinearLayout.LayoutParams(
                -1, 0, 1f
            )
        )

        val controls = Button(this)
        controls.text = "▶ / ПАУЗА"
        layout.addView(controls)

        controls.setOnClickListener {
            player?.let {
                if (it.isPlaying) it.pause()
                else it.play()
            }
        }

        scan.setOnClickListener {
            checkPermission()
        }

        setContentView(layout)
        checkPermission()
    }

    private fun checkPermission() {
        val permission = if (android.os.Build.VERSION.SDK_INT >= 33)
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
        list.removeAllViews()
        songs.clear()

        val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST
        )

        val cursor = contentResolver.query(
            uri, projection,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            MediaStore.Audio.Media.TITLE + " ASC"
        )

        cursor?.use {
            while (it.moveToNext()) {
                val id = it.getLong(0)
                val name = it.getString(1) ?: "Без названия"
                val artist = it.getString(2) ?: "Неизвестный артист"

                val songUri = android.content.ContentUris.withAppendedId(
                    uri, id
                )

                val item = MediaItem.fromUri(songUri)
                songs.add(item)

                val button = Button(this)
                button.text = "$name\n$artist"
                list.addView(button)

                button.setOnClickListener {
                    player?.setMediaItem(item)
                    player?.prepare()
                    player?.play()
                }
            }
        }
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }
}
