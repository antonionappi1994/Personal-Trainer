package app.lampo

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.lampo.data.ReaderSettings
import app.lampo.data.ReadingMode
import app.lampo.data.SettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReadingModeTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun frameWordsDependOnMode() {
        assertEquals(1, ReaderSettings(readingMode = ReadingMode.WORD, chunkSize = 3).frameWords)
        assertEquals(1, ReaderSettings(readingMode = ReadingMode.CONTEXT, chunkSize = 3).frameWords)
        assertEquals(1, ReaderSettings(readingMode = ReadingMode.GUIDED, chunkSize = 3).frameWords)
        assertEquals(3, ReaderSettings(readingMode = ReadingMode.CHUNK, chunkSize = 3).frameWords)
        assertEquals(2, ReaderSettings(readingMode = ReadingMode.CHUNK, chunkSize = 1).frameWords)
    }

    @Test
    fun oldChunkSettingBecomesChunkMode() {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putInt("chunk", 3).commit()
        val s = SettingsRepository(context).settings.value
        assertEquals(ReadingMode.CHUNK, s.readingMode)
        assertEquals(3, s.chunkSize)
    }

    @Test
    fun freeTierDropsProModes() {
        val repo = SettingsRepository(context)
        repo.update { it.copy(readingMode = ReadingMode.GUIDED, scrollWpm = 900) }
        repo.clampToFree()
        assertEquals(ReadingMode.WORD, repo.settings.value.readingMode)
        assertEquals(ReaderSettings.FREE_MAX_WPM, repo.settings.value.scrollWpm)
        repo.update { it.copy(readingMode = ReadingMode.CONTEXT) }
        repo.clampToFree()
        assertEquals(ReadingMode.CONTEXT, repo.settings.value.readingMode)
        // Le scelte persistono.
        assertEquals(ReadingMode.CONTEXT, SettingsRepository(context).settings.value.readingMode)
    }
}
