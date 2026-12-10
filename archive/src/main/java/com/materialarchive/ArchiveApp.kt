package com.materialarchive

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.materialarchive.data.Ao3Client
import com.materialarchive.data.LibraryRepository
import com.materialarchive.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Wadah objek global (tanpa Hilt/Koin). */
class ArchiveApp : Application() {

    /** Scope seumur aplikasi untuk penulisan data yang tidak boleh terputus saat layar ditutup. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var client: Ao3Client
        private set
    lateinit var library: LibraryRepository
        private set
    lateinit var settings: SettingsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        client = Ao3Client(this)
        library = LibraryRepository(this, appScope)
        settings = SettingsRepository(this, appScope)
        if (client.hasSession) {
            appScope.launch { runCatching { client.checkSession() } }
        }
    }
}

/** Akses wadah objek dari composable. */
@Composable
fun app(): ArchiveApp = LocalContext.current.applicationContext as ArchiveApp
