package com.sqwazer.music

import android.content.*
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.IBinder
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {
    private var service by mutableStateOf<MusicService?>(null)
    private var bound = false
    private var pendingFiles: List<Uri> = emptyList()
    private val request = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        service?.library?.refresh()
        if (!ok) Toast.makeText(this, "Можно выбрать отдельные аудиофайлы", Toast.LENGTH_LONG).show()
    }
    private val picker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files ->
        val s = service
        if (s == null) pendingFiles = files else s.library.importFiles(files)
    }
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val s = (binder as MusicService.Local).instance
            service = s
            s.library.refresh()
            s.library.importFiles(pendingFiles)
            pendingFiles = emptyList()
        }
        override fun onServiceDisconnected(name: ComponentName?) { service = null }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        bound = bindService(Intent(this, MusicService::class.java).setAction(MusicService.LOCAL_BIND),
            connection, Context.BIND_AUTO_CREATE)
        setContent {
            val engine = service
            if (engine == null) {
                Box(Modifier.fillMaxSize().background(Ink), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors[0])
                }
            } else SqMusic(engine, { request.launch(audioPermission) }, { picker.launch(arrayOf("audio/*")) })
        }
    }

    override fun onResume() {
        super.onResume()
        service?.library?.let { if (it.granted != audioAllowed()) it.refresh() }
    }

    override fun onDestroy() {
        if (bound) unbindService(connection)
        bound = false
        service = null
        super.onDestroy()
    }
}
