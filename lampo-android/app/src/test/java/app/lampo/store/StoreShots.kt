package app.lampo.store

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.KeyEvent
import android.view.View
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.lampo.LampoApplication
import app.lampo.MainActivity
import app.lampo.R
import app.lampo.data.ReaderTheme
import app.lampo.data.ReadingMode
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Genera gli screenshot per Google Play guidando l'app vera.
 * Si attiva solo con `./gradlew testDebugUnitTest -Pstore --tests 'app.lampo.store.*'`.
 */
abstract class StoreShots(private val lang: String) {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<LampoApplication>()
    private val outDir by lazy { File("build/store/raw/$lang").apply { mkdirs() } }

    private fun str(id: Int) = app.getString(id)

    private fun windows(): List<View> {
        val wmg = Class.forName("android.view.WindowManagerGlobal")
        val instance = wmg.getMethod("getInstance").invoke(null)
        @Suppress("UNCHECKED_CAST")
        return (wmg.getDeclaredField("mViews").apply { isAccessible = true }.get(instance) as List<View>)
    }

    /** Disegna tutte le finestre (activity + eventuali fogli/dialog) una sopra l'altra. */
    fun shot(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        windows().filter { it.isAttachedToWindow && it.width > 0 }.forEach { v ->
            val loc = IntArray(2).also { v.getLocationOnScreen(it) }
            canvas.save()
            canvas.translate(loc[0].toFloat(), loc[1].toFloat())
            v.draw(canvas)
            canvas.restore()
        }
        File(outDir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    fun advance(ms: Long) {
        val step = 16L
        var t = 0L
        while (t < ms) {
            ShadowLooper.idleMainLooper(step, TimeUnit.MILLISECONDS)
            compose.mainClock.advanceTimeBy(step)
            t += step
        }
    }

    fun click(desc: String) = compose.onAllNodes(hasContentDescription(desc)).onFirst().performClick()
    fun clickText(text: String) = compose.onAllNodes(hasText(text)).onFirst().performClick()

    fun pressBackOnTopWindow() {
        val top = windows().last()
        top.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
        top.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
        advance(600)
    }

    private fun mode(m: ReadingMode) {
        app.settings.update { it.copy(readingMode = m) }
        advance(500)
    }

    private fun theme(t: ReaderTheme) {
        app.settings.update { it.copy(theme = t) }
        advance(400)
    }

    @Test
    fun capture() {
        assumeTrue(System.getProperty("lampo.store") == "true")
        app.pro.setProForTesting(true)

        // Introduzione con la dimostrazione in corso.
        advance(1_400)
        shot("01-onboarding")
        clickText(str(R.string.skip))
        advance(600)

        StoreContent.seed(app, lang)
        app.settings.update { it.copy(wpm = 400, fontSizeSp = 48, dailyGoalMinutes = 20) }
        app.stats.recordReading(0, 0)
        advance(800)
        shot("03-library")
        compose.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp(startY = bottom * 0.75f, endY = bottom * 0.45f, durationMillis = 900) }
        advance(1_200)
        shot("03b-shelf")
        compose.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeDown(startY = bottom * 0.2f, endY = bottom * 0.9f) }
        advance(1_200)

        // Lettore in modalità lampo, tema Notte.
        theme(ReaderTheme.NIGHT)
        click(str(R.string.resume))
        advance(1_000)
        click(str(R.string.play))
        advance(60)
        shot("02-reader-flash")
        advance(3_000)
        click(str(R.string.pause))
        advance(700)
        shot("05-reader-paused")

        // Impostazioni rapide (caratteri, temi).
        click(str(R.string.reading_settings))
        advance(800)
        shot("06-reader-settings")
        pressBackOnTopWindow()

        // Lettura normale sulla stessa posizione, tema Seppia.
        theme(ReaderTheme.SEPIA)
        click(str(R.string.reading_mode_choose))
        advance(900)
        shot("10-mode-sheet")
        clickText(str(R.string.mode_page))
        advance(900)
        shot("04-page-mode")
        // Torna indietro nel testo per vedere lo scorrimento automatico.
        repeat(3) {
            compose.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeDown(startY = bottom * 0.2f, endY = bottom * 0.9f) }
            advance(600)
        }
        shot("11a-before-autoscroll")
        // Lo scorrimento automatico non finisce mai di animare: il tempo avanza solo a mano.
        compose.mainClock.autoAdvance = false
        click(str(R.string.auto_scroll_start))
        advance(4_000)
        shot("11-page-autoscroll")
        click(str(R.string.auto_scroll_stop))
        advance(300)
        compose.mainClock.autoAdvance = true

        // Le altre modalità, per la verifica visiva.
        theme(ReaderTheme.NIGHT)
        mode(ReadingMode.CONTEXT)
        click(str(R.string.play))
        advance(1_500)
        shot("12-context")
        click(str(R.string.pause))
        mode(ReadingMode.CHUNK)
        click(str(R.string.play))
        advance(1_500)
        shot("13-chunk")
        click(str(R.string.pause))
        theme(ReaderTheme.SEPIA)
        mode(ReadingMode.GUIDED)
        click(str(R.string.play))
        advance(4_000)
        shot("14-guided")
        click(str(R.string.pause))
        mode(ReadingMode.WORD)
        advance(300)
        click(str(R.string.back))
        advance(600)

        theme(ReaderTheme.PAPER)
        clickText(str(R.string.tab_progress))
        advance(800)
        shot("07-progress")

        clickText(str(R.string.tab_settings))
        advance(600)
        shot("09-settings")

        app.pro.setProForTesting(false)
        advance(300)
        clickText(str(R.string.pro_get))
        advance(800)
        shot("08-pro")
    }
}
