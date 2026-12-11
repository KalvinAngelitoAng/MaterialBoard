package com.materialarchive.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.materialarchive.data.AppSettings
import com.materialforu.design.tokens.Level

// materialArchive's settings → the shared Compose theme in :design:compose (colors, type, shapes and springs all come
// from :design:tokens).

@Composable
fun isDarkTheme(settings: AppSettings): Boolean = isDarkTheme(settings.themeMode)

fun MotionPrefs.Companion.from(settings: AppSettings) = MotionPrefs(
    speed = settings.motionSpeed / 100f,
    bounce = settings.motionBounce / 100f,
    haptics = settings.haptics,
    level = Level.of(settings.motionLevel),
)

@Composable
fun ArchiveTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = isDarkTheme(settings)
    val scheme = rememberColorScheme(settings.palette, settings.customHue, dark, settings.amoled)
    val motion = remember(settings.motionSpeed, settings.motionBounce, settings.haptics, settings.motionLevel) {
        MotionPrefs.from(settings)
    }
    MaterialForUTheme(scheme, motion, content)
}
