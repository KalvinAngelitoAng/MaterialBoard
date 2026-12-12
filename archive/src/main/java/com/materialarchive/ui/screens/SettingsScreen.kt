package com.materialarchive.ui.screens

import com.materialforu.design.tokens.Symbols
import com.materialarchive.ui.theme.vector
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.materialarchive.BuildConfig
import com.materialarchive.app
import com.materialarchive.ui.TabBarClearance
import com.materialarchive.ui.components.AmoledRow
import com.materialarchive.ui.components.HapticsRow
import com.materialarchive.ui.components.LevelRow
import com.materialarchive.ui.components.ModeRow
import com.materialarchive.ui.components.MotionSliders
import com.materialarchive.ui.components.PaletteGrid
import com.materialarchive.ui.components.SliderRow
import com.materialarchive.ui.components.SpringPreviewRow
import com.materialforu.design.tokens.SettingsText
import com.materialforu.design.tokens.Shapes
import com.materialarchive.ui.components.ConnectedButtonGroup
import com.materialarchive.ui.components.ExpressiveSlider
import com.materialarchive.ui.components.Group
import com.materialarchive.ui.components.GroupRow
import com.materialarchive.ui.components.PageTitle
import com.materialarchive.ui.components.PaletteSwatch
import com.materialarchive.ui.components.SectionLabel
import com.materialarchive.ui.components.SpringPreview
import com.materialarchive.ui.components.SwitchRow
import com.materialarchive.ui.theme.Palettes
import com.materialforu.design.tokens.Level
import com.materialforu.design.tokens.SpringKind
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(onLogin: () -> Unit) {
    val a = app()
    val settings by a.settings.state.collectAsStateWithLifecycle()
    val user by a.client.user.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val insets = WindowInsets.systemBars.asPaddingValues()
    val repo = a.settings

    var confirmLogout by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var showLicense by remember { mutableStateOf(false) }
    var loggingOut by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = insets.calculateTopPadding(),
            bottom = insets.calculateBottomPadding() + TabBarClearance,
        ),
    ) {
        // Same skeleton as materialBoard and materialVault (design/SETTINGS.md): the app's own sections first, then
        // Tampilan, Gerak & sentuhan, Privasi, Tentang.
        item(key = "title") { PageTitle(SettingsText.TITLE) }

        // ---------- Akun ----------
        item(key = "accountLabel") { SectionLabel("Akun AO3") }
        item(key = "account") {
            Group {
                val name = user
                if (name != null) {
                    GroupRow(
                        title = name,
                        index = 0,
                        count = 2,
                        subtitle = "Masuk ke AO3 · karya khusus anggota bisa dibaca",
                        icon = Symbols.Person.vector,
                        iconTint = MaterialTheme.colorScheme.primary,
                    )
                    GroupRow(
                        title = if (loggingOut) "Sedang keluar…" else "Keluar",
                        index = 1,
                        count = 2,
                        icon = Symbols.Logout.vector,
                        onClick = if (loggingOut) null else ({ confirmLogout = true }),
                    )
                } else {
                    GroupRow(
                        title = "Masuk ke AO3",
                        index = 0,
                        count = 1,
                        subtitle = "Kata sandi tidak disimpan; hanya cookie sesi di ponsel ini.",
                        icon = Symbols.Login.vector,
                        iconTint = MaterialTheme.colorScheme.primary,
                        onClick = onLogin,
                    )
                }
            }
        }

        // ---------- Membaca ----------
        item(key = "readLabel") { SectionLabel("Membaca") }
        item(key = "reading") { ReadingControls(settings, repo) }

        // ---------- Tampilan ----------
        item(key = "lookLabel") { SectionLabel(SettingsText.LOOK) }
        item(key = "palettes") { PaletteGrid(settings.palette, settings.customHue) { repo.setPalette(it) } }
        if (settings.palette == "custom") {
            item(key = "hue") {
                Group {
                    SliderRow("Rona kustom", settings.customHue.roundToInt(), "°", 0..360, index = 0, count = 1, step = 5) {
                        repo.setCustomHue(it.toFloat())
                    }
                }
                Spacer(Modifier.height(Shapes.ROW_GROUP_GAP.dp))
            }
        }
        item(key = "look") {
            Group {
                ModeRow(settings.themeMode, index = 0, count = 2) { repo.setThemeMode(it) }
                AmoledRow(settings.amoled, index = 1, count = 2) { repo.setAmoled(it) }
            }
        }

        // ---------- Gerak & sentuhan ----------
        item(key = "motionLabel") { SectionLabel(SettingsText.MOTION) }
        item(key = "motion") {
            val on = settings.motionLevel != Level.Off.ordinal
            val count = if (on) 5 else 2
            Group {
                LevelRow(settings.motionLevel, index = 0, count = count) { repo.setMotionLevel(it) }
                if (on) {
                    MotionSliders(
                        speed = settings.motionSpeed,
                        bounce = settings.motionBounce,
                        index = 1,
                        count = count,
                        onSpeed = { repo.setMotionSpeed(it) },
                        onBounce = { repo.setMotionBounce(it) },
                    )
                    SpringPreviewRow(index = 3, count = count)
                }
                HapticsRow(settings.haptics, index = count - 1, count = count) { repo.setHaptics(it) }
            }
        }

        // ---------- Privasi ----------
        item(key = "privacyLabel") { SectionLabel(SettingsText.PRIVACY) }
        item(key = "privacy") {
            Group {
                GroupRow(
                    title = "Hapus riwayat baca",
                    index = 0,
                    count = 2,
                    subtitle = "Karya tersimpan tidak ikut terhapus",
                    icon = Symbols.DeleteSweep.vector,
                    onClick = { confirmClear = true },
                )
                GroupRow(
                    title = "Kosongkan cache halaman",
                    index = 1,
                    count = 2,
                    subtitle = "Halaman AO3 akan diambil ulang saat dibuka",
                    icon = Symbols.Refresh.vector,
                    onClick = {
                        a.client.clearCache()
                        Toast.makeText(context, "Cache dikosongkan", Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }

        // ---------- Tentang ----------
        item(key = "aboutLabel") { SectionLabel(SettingsText.ABOUT) }
        item(key = "about") {
            Group {
                GroupRow(
                    title = "materialArchive ${BuildConfig.VERSION_NAME}",
                    index = 0,
                    count = 2,
                    subtitle = "Aplikasi tidak resmi untuk membaca Archive of Our Own. " +
                        "Tidak berafiliasi dengan AO3 atau Organization for Transformative Works.",
                    subtitleMaxLines = 4,
                    icon = Symbols.Info.vector,
                )
                GroupRow(
                    title = SettingsText.LICENSES,
                    index = 1,
                    count = 2,
                    subtitle = "Google Sans Flex (OFL 1.1), AndroidX, OkHttp, Jsoup",
                    icon = Symbols.Gavel.vector,
                    onClick = { showLicense = true },
                )
            }
        }
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Keluar dari AO3?") },
            text = { Text("Cookie sesi di ponsel ini akan dihapus. Riwayat dan simpanan tetap ada.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    loggingOut = true
                    scope.launch {
                        try {
                            a.client.logout()
                        } finally {
                            loggingOut = false
                        }
                    }
                }) { Text("Keluar") }
            },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Batal") } },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Hapus riwayat baca?") },
            text = { Text("Posisi baca semua karya akan hilang. Tindakan ini tidak bisa dibatalkan.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    a.library.clearHistory()
                }) { Text("Hapus") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Batal") } },
        )
    }

    if (showLicense) {
        val text = remember {
            runCatching {
                context.assets.open("licenses/GoogleSansFlex-OFL.txt").bufferedReader().use { it.readText() }
            }.getOrDefault("Lisensi tidak bisa dibaca.")
        }
        AlertDialog(
            onDismissRequest = { showLicense = false },
            title = { Text("Lisensi") },
            text = {
                Column(
                    Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        "AndroidX, Jetpack Compose, Material3, OkHttp: Apache License 2.0.\nJsoup: MIT License.\n\nGoogle Sans Flex:\n",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(text, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { showLicense = false }) { Text("Tutup") } },
        )
    }
}
