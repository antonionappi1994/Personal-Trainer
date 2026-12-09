package app.lampo.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import app.lampo.R
import app.lampo.data.ReaderFont
import app.lampo.data.ReaderTheme

// ---- Palette del marchio ----
object Brand {
    val Ink = Color(0xFF12131B)
    val Voltage = Color(0xFFFFD23F)
    val Paper = Color(0xFFF5EFE3)
    val Vermilion = Color(0xFFE4572E)

    /** Colori delle copertine generate. */
    val CoverPalette = listOf(
        Color(0xFF1F2A44), Color(0xFFB5452B), Color(0xFF55633A), Color(0xFF6B2F4E),
        Color(0xFF1F5E5B), Color(0xFFC78A1E), Color(0xFF8E3B24), Color(0xFF3D4A5C),
        Color(0xFF2E2440), Color(0xFF7A5C2E),
    )
}

/** Colori in più rispetto a Material: punto di fissazione, guide, bagliore. */
@Immutable
data class LampoColors(
    val pivot: Color,
    val guide: Color,
    val glow: Color,
    val accent: Color,
    val onAccent: Color,
    val isDark: Boolean,
)

val LocalLampoColors = staticCompositionLocalOf {
    LampoColors(Brand.Vermilion, Color.Gray, Color.Transparent, Brand.Voltage, Brand.Ink, false)
}

private fun scheme(theme: ReaderTheme): Pair<ColorScheme, LampoColors> = when (theme) {
    ReaderTheme.PAPER, ReaderTheme.AUTO -> lightColorScheme(
        primary = Color(0xFF1D1B16), onPrimary = Brand.Voltage,
        primaryContainer = Color(0xFFFFE9A8), onPrimaryContainer = Color(0xFF2B2100),
        secondary = Color(0xFF8A5A00), onSecondary = Color.White,
        secondaryContainer = Color(0xFFEFE4CC), onSecondaryContainer = Color(0xFF2A2315),
        tertiary = Brand.Vermilion,
        background = Color(0xFFF5EFE3), onBackground = Color(0xFF1D1B16),
        surface = Color(0xFFF5EFE3), onSurface = Color(0xFF1D1B16),
        surfaceVariant = Color(0xFFE9E0CE), onSurfaceVariant = Color(0xFF5E574A),
        surfaceContainerLowest = Color(0xFFFFFCF5), surfaceContainerLow = Color(0xFFF9F4EA),
        surfaceContainer = Color(0xFFF0E9DB), surfaceContainerHigh = Color(0xFFEAE2D2), surfaceContainerHighest = Color(0xFFE3DAC8),
        outline = Color(0xFFB9AE99), outlineVariant = Color(0xFFDCD2BF),
    ) to LampoColors(Brand.Vermilion, Color(0xFFCFC4AE), Color(0x00000000), Color(0xFF1D1B16), Brand.Voltage, false)

    ReaderTheme.SEPIA -> lightColorScheme(
        primary = Color(0xFF3B2F22), onPrimary = Color(0xFFFFD98A),
        primaryContainer = Color(0xFFF3D9A4), onPrimaryContainer = Color(0xFF2C1F0E),
        secondary = Color(0xFF8A4B1E), onSecondary = Color.White,
        secondaryContainer = Color(0xFFE2CFAE), onSecondaryContainer = Color(0xFF2E2416),
        tertiary = Color(0xFFB5451B),
        background = Color(0xFFEADBC0), onBackground = Color(0xFF3B2F22),
        surface = Color(0xFFEADBC0), onSurface = Color(0xFF3B2F22),
        surfaceVariant = Color(0xFFDDCBAA), onSurfaceVariant = Color(0xFF65533D),
        surfaceContainerLowest = Color(0xFFF6EBD7), surfaceContainerLow = Color(0xFFF0E3CB),
        surfaceContainer = Color(0xFFE5D4B6), surfaceContainerHigh = Color(0xFFDFCCAC), surfaceContainerHighest = Color(0xFFD8C4A2),
        outline = Color(0xFFAD9877), outlineVariant = Color(0xFFCDB894),
    ) to LampoColors(Color(0xFFB5451B), Color(0xFFC6B08B), Color(0x00000000), Color(0xFF3B2F22), Color(0xFFFFD98A), false)

    ReaderTheme.NIGHT -> darkColorScheme(
        primary = Brand.Voltage, onPrimary = Brand.Ink,
        primaryContainer = Color(0xFF3A3317), onPrimaryContainer = Color(0xFFFFE9A8),
        secondary = Color(0xFFFFB86B), onSecondary = Brand.Ink,
        secondaryContainer = Color(0xFF2A2D3B), onSecondaryContainer = Color(0xFFE6E1F0),
        tertiary = Color(0xFFFF7A59),
        background = Brand.Ink, onBackground = Color(0xFFECE6DA),
        surface = Brand.Ink, onSurface = Color(0xFFECE6DA),
        surfaceVariant = Color(0xFF242734), onSurfaceVariant = Color(0xFFA7A2B5),
        surfaceContainerLowest = Color(0xFF0C0D13), surfaceContainerLow = Color(0xFF16171F),
        surfaceContainer = Color(0xFF1B1D27), surfaceContainerHigh = Color(0xFF22242F), surfaceContainerHighest = Color(0xFF2A2C38),
        outline = Color(0xFF5A5D6E), outlineVariant = Color(0xFF34374A),
    ) to LampoColors(Brand.Voltage, Color(0xFF34374A), Color(0x33FFD23F), Brand.Voltage, Brand.Ink, true)

    ReaderTheme.ABYSS -> darkColorScheme(
        primary = Color(0xFFFFC21A), onPrimary = Color.Black,
        primaryContainer = Color(0xFF2B2205), onPrimaryContainer = Color(0xFFFFE08A),
        secondary = Color(0xFFFFA65C), onSecondary = Color.Black,
        secondaryContainer = Color(0xFF17171C), onSecondaryContainer = Color(0xFFD9D4C8),
        tertiary = Color(0xFFFF6A45),
        background = Color.Black, onBackground = Color(0xFFD9D4C8),
        surface = Color.Black, onSurface = Color(0xFFD9D4C8),
        surfaceVariant = Color(0xFF15151A), onSurfaceVariant = Color(0xFF8E8A9A),
        surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF08080B),
        surfaceContainer = Color(0xFF0E0E12), surfaceContainerHigh = Color(0xFF141419), surfaceContainerHighest = Color(0xFF1B1B21),
        outline = Color(0xFF4A4A55), outlineVariant = Color(0xFF23232B),
    ) to LampoColors(Color(0xFFFFC21A), Color(0xFF26262E), Color(0x22FFC21A), Color(0xFFFFC21A), Color.Black, true)
}

// ---- Tipografia ----
val DisplayFamily = FontFamily(
    Font(R.font.lampo_display_semibold, FontWeight.SemiBold),
    Font(R.font.lampo_display_semibold, FontWeight.Medium),
    Font(R.font.lampo_display_bold, FontWeight.Bold),
)
val BodyFamily = FontFamily(
    Font(R.font.lampo_body_regular, FontWeight.Normal),
    Font(R.font.lampo_body_regular, FontWeight.Medium),
    Font(R.font.lampo_body_bold, FontWeight.Bold),
    Font(R.font.lampo_body_bold, FontWeight.SemiBold),
)

fun readerFontFamily(font: ReaderFont): FontFamily = when (font) {
    ReaderFont.LITERATA -> FontFamily(Font(R.font.reader_literata))
    ReaderFont.HYPERLEGIBLE -> FontFamily(Font(R.font.lampo_body_regular), Font(R.font.lampo_body_bold, FontWeight.Bold))
    ReaderFont.DYSLEXIC -> FontFamily(Font(R.font.reader_dyslexic))
    ReaderFont.GROTESK -> FontFamily(Font(R.font.reader_grotesk))
    ReaderFont.MONO -> FontFamily(Font(R.font.reader_mono))
}

private val LampoTypography: Typography = Typography().let { t ->
    fun TextStyle.display(w: FontWeight = FontWeight.Bold, ls: Double = -0.5) =
        copy(fontFamily = DisplayFamily, fontWeight = w, letterSpacing = ls.sp)
    fun TextStyle.body() = copy(fontFamily = BodyFamily)
    t.copy(
        displayLarge = t.displayLarge.display(ls = -1.5),
        displayMedium = t.displayMedium.display(ls = -1.0),
        displaySmall = t.displaySmall.display(),
        headlineLarge = t.headlineLarge.display(),
        headlineMedium = t.headlineMedium.display(),
        headlineSmall = t.headlineSmall.display(FontWeight.SemiBold, -0.3),
        titleLarge = t.titleLarge.display(FontWeight.SemiBold, -0.2),
        titleMedium = t.titleMedium.display(FontWeight.SemiBold, 0.0),
        titleSmall = t.titleSmall.display(FontWeight.SemiBold, 0.0),
        bodyLarge = t.bodyLarge.body(),
        bodyMedium = t.bodyMedium.body(),
        bodySmall = t.bodySmall.body(),
        labelLarge = t.labelLarge.copy(fontFamily = BodyFamily, fontWeight = FontWeight.Bold),
        labelMedium = t.labelMedium.copy(fontFamily = BodyFamily, fontWeight = FontWeight.Bold),
        labelSmall = t.labelSmall.copy(fontFamily = BodyFamily, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
    )
}

private val LampoShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

@Composable
fun resolveTheme(theme: ReaderTheme): ReaderTheme =
    if (theme == ReaderTheme.AUTO) (if (isSystemInDarkTheme()) ReaderTheme.NIGHT else ReaderTheme.PAPER) else theme

@Composable
fun LampoTheme(theme: ReaderTheme, content: @Composable () -> Unit) {
    val resolved = resolveTheme(theme)
    val (colors, extra) = scheme(resolved)
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !extra.isDark
                isAppearanceLightNavigationBars = !extra.isDark
            }
        }
    }
    CompositionLocalProvider(LocalLampoColors provides extra) {
        MaterialTheme(colorScheme = colors, typography = LampoTypography, shapes = LampoShapes) {
            // Colore predefinito del testo che segue il tema anche fuori da Surface/Scaffold
            // (altrimenti Material usa il nero, illeggibile sui temi scuri).
            CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides colors.onBackground, content = content)
        }
    }
}

object LampoTheme {
    val colors: LampoColors
        @Composable get() = LocalLampoColors.current
}
