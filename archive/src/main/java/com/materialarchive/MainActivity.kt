package com.materialarchive

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.materialarchive.ui.AppRoot
import com.materialarchive.ui.theme.ArchiveTheme
import com.materialarchive.ui.theme.isDarkTheme
import com.materialarchive.ui.workIdFromText

class MainActivity : ComponentActivity() {

    /** ID karya dari tautan masuk yang belum dibuka. */
    private val pendingWork = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)

        val app = application as ArchiveApp
        setContent {
            val settings by app.settings.state.collectAsStateWithLifecycle()
            val dark = isDarkTheme(settings)
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark },
                )
                onDispose { }
            }
            ArchiveTheme(settings) {
                AppRoot(
                    pendingWorkId = pendingWork.value,
                    onPendingConsumed = { pendingWork.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        val id = when (intent.action) {
            Intent.ACTION_VIEW -> workIdFromText(intent.dataString)
            Intent.ACTION_SEND -> workIdFromText(intent.getStringExtra(Intent.EXTRA_TEXT))
            else -> null
        }
        if (id != null) pendingWork.value = id
    }

    private companion object {
        val LIGHT_SCRIM = Color.argb(0xE6, 0xFF, 0xFF, 0xFF)
        val DARK_SCRIM = Color.argb(0x80, 0x1B, 0x1B, 0x1B)
    }
}
