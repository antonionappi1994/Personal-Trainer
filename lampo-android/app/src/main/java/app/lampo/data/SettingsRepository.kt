package app.lampo.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<ReaderSettings> = _settings.asStateFlow()

    fun update(transform: (ReaderSettings) -> ReaderSettings) {
        _settings.update(transform)
        save(_settings.value)
    }

    /** Applica i limiti della versione gratuita (es. dopo un rimborso). */
    fun clampToFree() = update {
        it.copy(
            wpm = it.wpm.coerceAtMost(ReaderSettings.FREE_MAX_WPM),
            theme = if (it.theme.pro) ReaderTheme.AUTO else it.theme,
            font = if (it.font.pro) ReaderFont.LITERATA else it.font,
            readingMode = if (it.readingMode.pro) ReadingMode.WORD else it.readingMode,
            scrollWpm = it.scrollWpm.coerceAtMost(ReaderSettings.FREE_MAX_WPM),
            trainingMode = false,
        )
    }

    private inline fun <reified E : Enum<E>> enumOf(key: String, default: E): E =
        prefs.getString(key, null)?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default

    private fun load(): ReaderSettings {
        val d = ReaderSettings()
        return ReaderSettings(
            wpm = prefs.getInt("wpm", d.wpm),
            fontSizeSp = prefs.getInt("fontSize", d.fontSizeSp),
            punctuationPause = prefs.getBoolean("punctuationPause", d.punctuationPause),
            highlightOrp = prefs.getBoolean("highlightOrp", d.highlightOrp),
            rampUp = prefs.getBoolean("rampUp", d.rampUp),
            lengthWeighting = prefs.getBoolean("lengthWeighting", d.lengthWeighting),
            chapterScope = prefs.getBoolean("chapterScope", d.chapterScope),
            theme = enumOf("readerTheme", d.theme),
            font = enumOf("font", d.font),
            // Prima dell'introduzione delle modalità, "chunk" > 1 significava lettura a gruppi.
            readingMode = enumOf("readingMode", if (prefs.getInt("chunk", 1) > 1) ReadingMode.CHUNK else d.readingMode),
            chunkSize = prefs.getInt("chunk", d.chunkSize).coerceIn(2, ReaderSettings.MAX_CHUNK),
            contextWords = prefs.getInt("contextWords", d.contextWords).coerceIn(1, 2),
            scrollWpm = prefs.getInt("scrollWpm", d.scrollWpm),
            volumeKeys = enumOf("volumeKeys", d.volumeKeys),
            trainingMode = prefs.getBoolean("training", d.trainingMode),
            trainingTargetWpm = prefs.getInt("trainingTarget", d.trainingTargetWpm),
            dailyGoalMinutes = prefs.getInt("dailyGoal", d.dailyGoalMinutes),
            onboardingDone = prefs.getBoolean("onboardingDone", d.onboardingDone),
            librarySort = enumOf("librarySort", d.librarySort),
        )
    }

    private fun save(s: ReaderSettings) {
        prefs.edit()
            .putInt("wpm", s.wpm)
            .putInt("fontSize", s.fontSizeSp)
            .putBoolean("punctuationPause", s.punctuationPause)
            .putBoolean("highlightOrp", s.highlightOrp)
            .putBoolean("rampUp", s.rampUp)
            .putBoolean("lengthWeighting", s.lengthWeighting)
            .putBoolean("chapterScope", s.chapterScope)
            .putString("readerTheme", s.theme.name)
            .putString("font", s.font.name)
            .putInt("chunk", s.chunkSize)
            .putString("readingMode", s.readingMode.name)
            .putInt("contextWords", s.contextWords)
            .putInt("scrollWpm", s.scrollWpm)
            .putString("volumeKeys", s.volumeKeys.name)
            .putBoolean("training", s.trainingMode)
            .putInt("trainingTarget", s.trainingTargetWpm)
            .putInt("dailyGoal", s.dailyGoalMinutes)
            .putBoolean("onboardingDone", s.onboardingDone)
            .putString("librarySort", s.librarySort.name)
            .apply()
    }
}
