package app.lampo

import android.app.Application
import app.lampo.billing.ProManager
import app.lampo.data.BackupManager
import app.lampo.data.BookRepository
import app.lampo.data.ReaderSettings
import app.lampo.data.SettingsRepository
import app.lampo.data.StatsRepository
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class LampoApplication : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val books: BookRepository by lazy { BookRepository(this) }
    val settings: SettingsRepository by lazy { SettingsRepository(this) }
    val stats: StatsRepository by lazy { StatsRepository(this) }
    val backup: BackupManager by lazy { BackupManager(this, books, stats) }
    val pro: ProManager by lazy {
        ProManager(this, appScope).also { it.onRevoked = { settings.clampToFree() } }
    }

    /** Velocità massima consentita in base a Pro. */
    fun maxWpm(): Int = if (pro.isPro.value) ReaderSettings.MAX_WPM else ReaderSettings.FREE_MAX_WPM

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
    }
}
