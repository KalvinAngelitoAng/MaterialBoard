package com.materialarchive.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Vibration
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
        item(key = "title") { PageTitle("Setelan") }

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
                        icon = Icons.Rounded.Person,
                        iconTint = MaterialTheme.colorScheme.primary,
                    )
                    GroupRow(
                        title = if (loggingOut) "Sedang keluar…" else "Keluar",
                        index = 1,
                        count = 2,
                        icon = Icons.AutoMirrored.Rounded.Logout,
                        onClick = if (loggingOut) null else ({ confirmLogout = true }),
                    )
                } else {
                    GroupRow(
                        title = "Masuk ke AO3",
                        index = 0,
                        count = 1,
                        subtitle = "Kata sandi tidak disimpan; hanya cookie sesi di ponsel ini.",
                        icon = Icons.AutoMirrored.Rounded.Login,
                        iconTint = MaterialTheme.colorScheme.primary,
                        onClick = onLogin,
                    )
                }
            }
        }

        // ---------- Tampilan ----------
        item(key = "lookLabel") { SectionLabel("Tampilan") }
        item(key = "theme") {
            Column(Modifier.padding(horizontal = 16.dp)) {
                ConnectedButtonGroup(
                    options = listOf("Sistem", "Terang", "Gelap"),
                    selected = settings.themeMode,
                    onSelect = { repo.setThemeMode(it) },
                )
            }
        }
        item(key = "palettes") {
            val defs = Palettes.all.filter { it.id != "dynamic" || Palettes.dynamicAvailable }
            FlowRow(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                defs.forEach { def ->
                    val (p, s, t) = remember(def.id, settings.customHue) { Palettes.swatch(context, def, settings.customHue) }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(72.dp)) {
                        PaletteSwatch(
                            primary = p,
                            secondary = s,
                            tertiary = t,
                            selected = settings.palette == def.id,
                            label = def.name,
                            onClick = { repo.setPalette(def.id) },
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = def.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                        )
                    }
                }
            }
        }
        if (settings.palette == "custom") {
            item(key = "hue") {
                var hue by remember(settings.customHue) { mutableFloatStateOf(settings.customHue) }
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text(
                        "Rona kustom · ${hue.roundToInt()}°",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    ExpressiveSlider(
                        value = hue,
                        onValueChange = { hue = it },
                        valueRange = 0f..360f,
                        step = 5f,
                        onValueChangeFinished = { repo.setCustomHue(hue) },
                    )
                }
            }
        }
        item(key = "amoled") {
            Group(Modifier.padding(top = 8.dp)) {
                SwitchRow(
                    title = "Hitam pekat",
                    checked = settings.amoled,
                    index = 0,
                    count = 1,
                    subtitle = "Latar hitam murni di mode gelap (layar AMOLED)",
                    icon = Icons.Rounded.Contrast,
                    onCheckedChange = { repo.setAmoled(it) },
                )
            }
        }

        // ---------- Gerak ----------
        item(key = "motionLabel") { SectionLabel("Gerak & sentuhan") }
        item(key = "motionLevel") {
            Column(Modifier.padding(horizontal = 16.dp)) {
                ConnectedButtonGroup(
                    options = Level.entries.map { it.label },
                    selected = settings.motionLevel,
                    onSelect = { repo.setMotionLevel(it) },
                )
                Text(
                    "Tenang: tanpa pantulan. Mati: untuk yang sensitif gerak.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp),
                )
            }
        }
        if (settings.motionLevel != Level.Off.ordinal) item(key = "motion") {
            var speed by remember(settings.motionSpeed) { mutableFloatStateOf(settings.motionSpeed.toFloat()) }
            var bounce by remember(settings.motionBounce) { mutableFloatStateOf(settings.motionBounce.toFloat()) }
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text(
                    "Kecepatan animasi · ${speed.roundToInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                ExpressiveSlider(
                    value = speed,
                    onValueChange = { speed = it },
                    valueRange = SpringKind.SPEED_MIN.toFloat()..SpringKind.SPEED_MAX.toFloat(),
                    step = 10f,
                    onValueChangeFinished = { repo.setMotionSpeed(speed.roundToInt()) },
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Pantulan · ${bounce.roundToInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                ExpressiveSlider(
                    value = bounce,
                    onValueChange = { bounce = it },
                    valueRange = SpringKind.BOUNCE_MIN.toFloat()..SpringKind.BOUNCE_MAX.toFloat(),
                    step = 5f,
                    onValueChangeFinished = { repo.setMotionBounce(bounce.roundToInt()) },
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Ketuk untuk mencoba pegas",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                SpringPreview()
                Spacer(Modifier.height(12.dp))
            }
        }
        item(key = "haptics") {
            Group {
                SwitchRow(
                    title = "Getaran",
                    checked = settings.haptics,
                    index = 0,
                    count = 1,
                    subtitle = "Getaran ringan saat memilih dan menekan",
                    icon = Icons.Rounded.Vibration,
                    onCheckedChange = { repo.setHaptics(it) },
                )
            }
        }

        // ---------- Membaca ----------
        item(key = "readLabel") { SectionLabel("Membaca") }
        item(key = "reading") { ReadingControls(settings, repo) }

        // ---------- Data ----------
        item(key = "dataLabel") { SectionLabel("Data") }
        item(key = "data") {
            Group {
                GroupRow(
                    title = "Hapus riwayat baca",
                    index = 0,
                    count = 2,
                    subtitle = "Karya tersimpan tidak ikut terhapus",
                    icon = Icons.Rounded.DeleteSweep,
                    onClick = { confirmClear = true },
                )
                GroupRow(
                    title = "Kosongkan cache halaman",
                    index = 1,
                    count = 2,
                    subtitle = "Halaman AO3 akan diambil ulang saat dibuka",
                    icon = Icons.Rounded.Refresh,
                    onClick = {
                        a.client.clearCache()
                        Toast.makeText(context, "Cache dikosongkan", Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }

        // ---------- Tentang ----------
        item(key = "aboutLabel") { SectionLabel("Tentang") }
        item(key = "about") {
            Group {
                GroupRow(
                    title = "materialArchive ${BuildConfig.VERSION_NAME}",
                    index = 0,
                    count = 2,
                    subtitle = "Aplikasi tidak resmi untuk membaca Archive of Our Own. " +
                        "Tidak berafiliasi dengan AO3 atau Organization for Transformative Works.",
                    subtitleMaxLines = 4,
                    icon = Icons.Rounded.Info,
                )
                GroupRow(
                    title = "Lisensi pihak ketiga",
                    index = 1,
                    count = 2,
                    subtitle = "Google Sans Flex (OFL 1.1), AndroidX, OkHttp, Jsoup",
                    icon = Icons.Rounded.Gavel,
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
