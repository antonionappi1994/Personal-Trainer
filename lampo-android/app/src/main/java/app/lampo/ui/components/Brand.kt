package app.lampo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lampo.R
import app.lampo.parser.PAGE_TITLE_PREFIX
import app.lampo.parser.ParseError
import app.lampo.ui.theme.Brand
import app.lampo.ui.theme.DisplayFamily

/** Il fulmine di Lampo, nelle proporzioni dell'icona (viewport 108). */
fun boltPath(size: Float, offset: Offset = Offset.Zero): Path {
    val s = size / 108f
    fun p(x: Float, y: Float) = Offset(offset.x + x * s, offset.y + y * s)
    return Path().apply {
        val pts = listOf(p(57.5f, 28f), p(40f, 56.5f), p(52.5f, 56.5f), p(46.5f, 80f), p(68.5f, 49f), p(56.5f, 49f), p(63.5f, 28f))
        moveTo(pts[0].x, pts[0].y)
        pts.drop(1).forEach { lineTo(it.x, it.y) }
        close()
    }
}

/** Marchio: guide di lettura attraversate dal fulmine. */
@Composable
fun BoltMark(modifier: Modifier = Modifier, size: Dp = 40.dp, bolt: Color = Brand.Voltage, guides: Color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.35f)) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val s = w / 108f
        drawRect(guides, topLeft = Offset(27 * s, 40.5f * s), size = androidx.compose.ui.geometry.Size(54 * s, 3 * s))
        drawRect(guides, topLeft = Offset(27 * s, 64.5f * s), size = androidx.compose.ui.geometry.Size(54 * s, 3 * s))
        drawPath(boltPath(w), bolt)
    }
}

@Composable
fun Wordmark(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        BoltMark(size = 36.dp, bolt = app.lampo.ui.theme.LampoTheme.colors.pivot)
        Text(
            "lampo",
            fontFamily = DisplayFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            letterSpacing = (-1).sp,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
fun ProBadge(modifier: Modifier = Modifier) {
    Box(
        modifier
            .background(Brand.Voltage, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    ) {
        Text("PRO", color = Brand.Ink, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, fontFamily = DisplayFamily)
    }
}

/** Titolo di capitolo nella lingua dell'utente (pagine PDF e sezioni senza nome). */
@Composable
fun chapterLabel(title: String, position: Int): String = when {
    title.startsWith(PAGE_TITLE_PREFIX) -> stringResource(R.string.page_n, title.drop(PAGE_TITLE_PREFIX.length).toIntOrNull() ?: position + 1)
    title.isBlank() -> stringResource(R.string.section_n, position + 1)
    else -> title
}

@Composable
fun parseErrorMessage(error: ParseError): String = stringResource(
    when (error) {
        ParseError.CORRUPT -> R.string.error_corrupt
        ParseError.DRM_PROTECTED -> R.string.error_drm
        ParseError.PASSWORD_PROTECTED -> R.string.error_password
        ParseError.NO_TEXT -> R.string.error_no_text
        ParseError.SCANNED_PDF -> R.string.error_scanned
        ParseError.UNSUPPORTED_FORMAT -> R.string.error_unsupported
        ParseError.READ_FAILED -> R.string.error_read
        ParseError.NETWORK -> R.string.error_network
        ParseError.TOO_LARGE -> R.string.error_too_large
    }
)

@Composable
fun HSpace(w: Dp) = Spacer(Modifier.width(w))
