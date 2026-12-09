package app.lampo

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Con il tema scuro di sistema il titolo dell'onboarding deve essere chiaro, non nero. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-night-xhdpi")
class OnboardingNightTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun titleIsReadableOnDarkBackground() {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val root = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(root))
        val bg = androidx.compose.ui.graphics.Color(root.getPixel(4, root.height / 2))
        assertTrue("sfondo scuro atteso", bg.luminance() < 0.2f)
        val r = compose.onNodeWithText("One word at a time").fetchSemanticsNode().boundsInWindow
        // Il pixel più chiaro del titolo deve contrastare con lo sfondo.
        var maxLum = 0f
        for (y in r.top.toInt() until r.bottom.toInt() step 2) for (x in r.left.toInt() until r.right.toInt() step 2) {
            maxLum = maxOf(maxLum, androidx.compose.ui.graphics.Color(root.getPixel(x, y)).luminance())
        }
        assertTrue("titolo troppo scuro: $maxLum", maxLum > 0.6f)
    }
}
