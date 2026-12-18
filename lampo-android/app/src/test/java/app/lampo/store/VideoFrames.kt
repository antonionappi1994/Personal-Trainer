package app.lampo.store

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.test.hasContentDescription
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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** Fotogrammi (20 al secondo) del video dimostrativo: libreria → lettura lampo → pagina. */
abstract class VideoFrames(private val lang: String) {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<LampoApplication>()
    private val outDir by lazy { File("build/store/video/$lang").apply { deleteRecursively(); mkdirs() } }
    private var frame = 0

    private fun capture() {
        val root: View = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        File(outDir, "f%04d.jpg".format(frame++)).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    }

    /** Fa scorrere il tempo registrando un fotogramma ogni 50 ms. */
    private fun record(ms: Long) {
        var t = 0L
        while (t < ms) {
            repeat(3) {
                ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS)
                compose.mainClock.advanceTimeBy(16)
            }
            ShadowLooper.idleMainLooper(2, TimeUnit.MILLISECONDS)
            compose.mainClock.advanceTimeBy(2)
            capture()
            t += 50
        }
    }

    private fun click(id: Int) = compose.onAllNodes(hasContentDescription(app.getString(id))).onFirst().performClick()

    @Test
    fun frames() {
        assumeTrue(System.getProperty("lampo.store") == "true")
        app.pro.setProForTesting(true)
        app.settings.update { it.copy(onboardingDone = true, wpm = 300, fontSizeSp = 50, theme = ReaderTheme.NIGHT, dailyGoalMinutes = 20) }
        StoreContent.seed(app, lang)
        compose.onAllNodes(androidx.compose.ui.test.hasText(app.getString(R.string.skip))).onFirst().performClick()
        compose.waitForIdle()
        frame = 0
        outDir.listFiles()?.forEach { it.delete() }
        record(1_600)

        click(R.string.resume)
        record(1_200)
        click(R.string.play)
        record(5_000)
        click(R.string.faster)
        click(R.string.faster)
        click(R.string.faster)
        click(R.string.faster)
        record(5_000)
        click(R.string.pause)
        record(1_800)
        app.settings.update { it.copy(theme = ReaderTheme.SEPIA) }
        app.settings.update { it.copy(readingMode = ReadingMode.PAGE) }
        record(2_200)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "it-rIT-w360dp-h640dp-port-xxhdpi")
class VideoFramesIt : VideoFrames("it")

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h640dp-port-xxhdpi")
class VideoFramesEn : VideoFrames("en")
