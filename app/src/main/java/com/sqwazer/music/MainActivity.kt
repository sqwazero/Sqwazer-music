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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg

        prefs = getSharedPreferences("sqwazer_prefs", Context.MODE_PRIVATE)
        favoriteUris.addAll(prefs.getStringSet("favorites", emptySet()) ?: emptySet())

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
                intArrayOf(bg, Color.rgb(38, 22, 82), bg)
            )
        }

        // === ЭКРАН 1: СПИСОК МУЗЫКИ ===
        listScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 28, 22, 16)
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 0, 4, 12)
        }

        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleCol.addView(TextView(this).apply {
            text = "SQWAZER MUSIC"
            textSize = 22f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
        })
        titleCol.addView(TextView(this).apply {
            text = "ТВОЯ МЕДИАТЕКА"
            textSize = 11f
            setTextColor(Color.LTGRAY)
        })
        topBar.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val scanBtn = TextView(this).apply {
            text = "↻ СКАН"
            textSize = 12f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(purpleActive, 18)
            setPadding(18, 12, 18, 12)
            setOnClickListener { checkPermissionsAndLoad() }
        }
        topBar.addView(scanBtn)
        listScreen.addView(topBar)

        // Вкладки: ВСЕ ПЕСНИ / ИЗБРАННОЕ
        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, 12)
        }
        filterAllBtn = TextView(this).apply {
            text = "ВСЕ ТРЕКИ"
            textSize = 12f
            setTextColor(white)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(purpleActive, 16)
            setPadding(0, 12, 0, 12)
            setOnClickListener {
                showOnlyFavorites = false
                updateFilterTabs()
                renderSongList()
            }
        }
        filterFavBtn = TextView(this).apply {
            text = "♥ ИЗБРАННОЕ"
            textSize = 12f
            setTextColor(white)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(btnInactive, 16)
            setPadding(0, 12, 0, 12)
            setOnClickListener {
                showOnlyFavorites = true
                updateFilterTabs()
                renderSongList()
            }
        }
        filterRow.addView(filterAllBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(0, 0, 6, 0) })
        filterRow.addView(filterFavBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(6, 0, 0, 0) })
        listScreen.addView(filterRow)

        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this)
        scroll.addView(list)
        listScreen.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        // Мини-плеер снизу
        miniPlayer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(14, 10, 14, 10)
            background = rounded(Color.rgb(42, 46, 88), 22)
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

        // === ЭКРАН 2: СТИЛЬНЫЙ ПОЛНОЭКРАННЫЙ ПЛЕЕР ===
        playerScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            visibility = View.GONE
            gravity = Gravity.CENTER_HORIZONTAL
        }

        // Верхняя панель: Свернуть | Сейчас играет | Эквалайзер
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
            setPadding(16, 12, 16, 12)
            setOnClickListener { closeFullPlayer() }
        }
        val nowPlayingLabel = TextView(this).apply {
            text = "СЕЙЧАС ИГРАЕТ"
            textSize = 11f
            setTextColor(Color.LTGRAY)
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

        // Центральный блок с обложкой (занимает свободное место по вертикали)
        val coverWrapper = FrameLayout(this).apply {
            val coverCard = FrameLayout(this).apply {
                background = GradientDrawable().apply {
                    setColor(Color.rgb(22, 25, 48))
                    cornerRadius = 42f
                    setStroke(2, Color.argb(120, 139, 92, 246))
                }
                setPadding(12, 12, 12, 12)
            }
            cover = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageDrawable(defaultNote)
            }
            coverCard.addView(cover, FrameLayout.LayoutParams(-1, -1))
            addView(coverCard, FrameLayout.LayoutParams(620, 620, Gravity.CENTER))
        }
        playerScreen.addView(coverWrapper, LinearLayout.LayoutParams(-1, 0, 1f))

        // Нижняя «стеклянная» карточка управления
        val glassCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 22, 22, 24)
            background = GradientDrawable().apply {
                setColor(cardGlass)
                cornerRadius = 36f
                setStroke(1, Color.argb(90, 160, 170, 255))
            }
        }

        // Строка с названием трека и кнопкой Избранное
        val infoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 0, 4, 14)
        }
        val songTextCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        songTitle = TextView(this).apply {
            text = "Выбери песню"
            textSize = 21f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
        }
        songArtist = TextView(this).apply {
            text = "SQWAZER MUSIC"
            textSize = 14f
            setTextColor(Color.LTGRAY)
            maxLines = 1
            setPadding(0, 4, 0, 0)
        }
        songTextCol.addView(songTitle)
        songTextCol.addView(songArtist)
        infoRow.addView(songTextCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        favButton = TextView(this).apply {
            text = "♡"
            textSize = 26f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(14, 4, 6, 4)
            setOnClickListener { toggleFavorite() }
        }
        infoRow.addView(favButton)
        glassCard.addView(infoRow)

        // Шкала перемотки
        val progressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 4, 0, 18)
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

        // Кнопки управления с белыми символами и круглой кнопкой Play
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
            textSize = 24f
            setTextColor(white)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(purpleActive)
                setStroke(3, Color.argb(140, 255, 255, 255))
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
        controls.addView(playButton, LinearLayout.LayoutParams(128, 128).apply { setMargins(14, 0, 14, 0) })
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
    private fun updateFilterTabs() {
        filterAllBtn.background = rounded(if (!showOnlyFavorites) purpleActive else btnInactive, 16)
        filterFavBtn.background = rounded(if (showOnlyFavorites) purpleActive else btnInactive, 16)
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

    private fun toggleFavorite() {
        val song = activeSongs.getOrNull(currentSong) ?: return
        val uriStr = song.uri.toString()
        if (favoriteUris.contains(uriStr)) {
            favoriteUris.remove(uriStr)
        } else {
            favoriteUris.add(uriStr)
        }
        prefs.edit().putStringSet("favorites", favoriteUris.toSet()).apply()
        updateFavoriteIcon()
        if (showOnlyFavorites) renderSongList()
    }

    private fun updateFavoriteIcon() {
        val song = activeSongs.getOrNull(currentSong)
        val isFav = song != null && favoriteUris.contains(song.uri.toString())
        favButton.text = if (isFav) "♥" else "♡"
        favButton.setTextColor(if (isFav) Color.rgb(255, 95, 135) else Color.LTGRAY)
    }

    private fun initEqualizer(sessionId: Int) {
        if (sessionId == 0) return
        try {
            equalizer?.release()
            equalizer = Equalizer(0, sessionId).apply { enabled = true }
        } catch (_: Exception) {}
    }

    private fun showEqualizerDialog() {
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
                .setTitle("🎛 Эквалайзер SQWAZER")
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
            } else if (activeSongs.isNotEmpty()) {
                if (it.playbackState == Player.STATE_IDLE) {
                    playSong(currentSong, openPlayer = false)
                } else {
                    it.play()
                }
            }
        }
    }

    private fun playPrevious() {
        if (activeSongs.isEmpty()) return
        currentSong = if (isShuffle) activeSongs.indices.random()
        else (currentSong - 1 + activeSongs.size) % activeSongs.size
        playSong(currentSong, openPlayer = false)
    }

    private fun playNext(auto: Boolean = false) {
        if (activeSongs.isEmpty()) return
        if (auto && repeatMode == 0 && !isShuffle && currentSong == activeSongs.size - 1) {
            player?.pause()
            player?.seekTo(0)
            return
        }
        currentSong = if (isShuffle) activeSongs.indices.random()
        else (currentSong + 1) % activeSongs.size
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
            allSongs.clear()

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

                    allSongs.add(SongData(songUri, name, artist))
                }
            }
            renderSongList()
        } catch (_: Exception) {}
    }
    private fun renderSongList() {
        list.removeAllViews()
        activeSongs.clear()

        val filtered = if (showOnlyFavorites) {
            allSongs.filter { favoriteUris.contains(it.uri.toString()) }
        } else {
            allSongs
        }
        activeSongs.addAll(filtered)

        if (activeSongs.isEmpty()) {
            val emptyLabel = TextView(this).apply {
                text = if (showOnlyFavorites) "В избранном пока пусто.\nНажми ♡ на экране плеера." else "Музыка не найдена"
                textSize = 14f
                setTextColor(Color.LTGRAY)
                gravity = Gravity.CENTER
                setPadding(20, 60, 20, 20)
            }
            list.addView(emptyLabel)
            return
        }

        activeSongs.forEachIndexed { index, song ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(14, 12, 16, 12)
                background = rounded(Color.rgb(34, 38, 68), 18)
            }

            val thumb = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageDrawable(defaultNote)
            }
            row.addView(thumb, LinearLayout.LayoutParams(68, 68).apply { setMargins(0, 0, 14, 0) })

            val textView = TextView(this).apply {
                text = "${song.title}\n${song.artist}"
                textSize = 14f
                setTextColor(Color.WHITE)
                maxLines = 2
            }
            row.addView(textView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            if (favoriteUris.contains(song.uri.toString())) {
                val heart = TextView(this).apply {
                    text = "♥"
                    textSize = 16f
                    setTextColor(Color.rgb(255, 95, 135))
                    setPadding(8, 0, 4, 0)
                }
                row.addView(heart)
            }

            list.addView(row, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, 5, 0, 5)
            })

            Thread {
                try {
                    val bmp = loadSongBitmap(song.uri, 120)
                    if (bmp != null) runOnUiThread { thumb.setImageBitmap(bmp) }
                } catch (_: Exception) {}
            }.start()

            row.setOnClickListener {
                currentSong = index
                playSong(index, openPlayer = true)
            }
        }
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
        val song = activeSongs.getOrNull(index) ?: return
        try {
            currentSong = index
            player?.setMediaItem(MediaItem.fromUri(song.uri))
            player?.prepare()
            player?.play()

            songTitle.text = song.title
            songArtist.text = song.artist
            miniTitle.text = song.title
            miniArtist.text = song.artist
            miniPlayer.visibility = View.VISIBLE

            seekBar.progress = 0
            currentTimeText.text = "0:00"
            updateFavoriteIcon()

            val bmp = loadSongBitmap(song.uri, 620)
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
