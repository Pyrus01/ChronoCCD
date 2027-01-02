package com.chronoccd.studio

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.chronoccd.studio.ui.ChronoCCDAppRoot
import com.chronoccd.studio.ui.SharedImageEvent

class MainActivity : ComponentActivity() {
    private var sharedImageSeq = 0L
    private var sharedImageEvent by mutableStateOf<SharedImageEvent?>(null)
    private var volumeShutterActive = false
    private var volumeShutterSeq by mutableLongStateOf(0L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractSharedImageUri(intent)?.let { uri ->
            sharedImageEvent = SharedImageEvent(uri = uri, seq = ++sharedImageSeq)
        }

        setContent {
            ChronoCCDAppRoot(
                sharedImageEvent = sharedImageEvent,
                onSharedImageConsumed = { sharedImageEvent = null },
                volumeShutterSeq = volumeShutterSeq,
                onVolumeShutterActiveChanged = { volumeShutterActive = it }
            )
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (volumeShutterActive &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            if (event?.repeatCount == 0) {
                volumeShutterSeq += 1L
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (volumeShutterActive &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSharedImageUri(intent)?.let { uri ->
            sharedImageEvent = SharedImageEvent(uri = uri, seq = ++sharedImageSeq)
        }
    }

    private fun extractSharedImageUri(intent: Intent?): Uri? {
        if (intent?.action != Intent.ACTION_SEND || intent.type?.startsWith("image/") != true) {
            return null
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
    }
}
