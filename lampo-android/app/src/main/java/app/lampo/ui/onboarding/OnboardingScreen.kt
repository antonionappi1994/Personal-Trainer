package app.lampo.ui.onboarding

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.lampo.R
import app.lampo.reader.Rsvp
import app.lampo.ui.components.BoltMark
import app.lampo.ui.components.WordDisplay
import app.lampo.ui.theme.LampoTheme
import app.lampo.ui.theme.readerFontFamily
import app.lampo.data.ReaderFont
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class Page(val title: Int, val body: Int, val demo: Int?)

/** Tre schermate introduttive con una dimostrazione dal vivo della lettura. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val pages = listOf(
        Page(R.string.onb1_title, R.string.onb1_body, R.string.onb1_demo),
        Page(R.string.onb2_title, R.string.onb2_body, R.string.onb2_demo),
        Page(R.string.onb3_title, R.string.onb3_body, null),
    )
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDone) { Text(stringResource(R.string.skip)) }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { i ->
            val p = pages[i]
            Column(
                Modifier.fillMaxSize().padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    if (p.demo != null) Demo(stringResource(p.demo), active = pager.currentPage == i)
                    else BoltMark(size = 140.dp)
                }
                Spacer(Modifier.height(32.dp))
                Text(
                    stringResource(p.title),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 520.dp),
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(p.body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 520.dp),
                )
            }
        }
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(pages.size) { i ->
                Box(
                    Modifier
                        .size(if (pager.currentPage == i) 22.dp else 8.dp, 8.dp)
                        .background(
                            if (pager.currentPage == i) LampoTheme.colors.pivot else MaterialTheme.colorScheme.outlineVariant,
                            CircleShape,
                        )
                )
            }
        }
        val last = pager.currentPage == pages.lastIndex
        Button(
            onClick = { if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 16.dp).fillMaxWidth().widthIn(max = 520.dp).height(56.dp),
        ) {
            Text(stringResource(if (last) R.string.onb_start else R.string.next), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Mostra la frase una parola alla volta, in loop. */
@Composable
private fun Demo(sentence: String, active: Boolean) {
    val words = remember(sentence) { sentence.split(' ').filter { it.isNotBlank() } }
    var i by remember { mutableIntStateOf(0) }
    LaunchedEffect(active, words) {
        if (!active) return@LaunchedEffect
        while (true) {
            for (k in words.indices) {
                i = k
                delay(Rsvp.durationMs(words[k], paragraphEnd = false, wpm = 260, punctuationPause = true, rampStep = Int.MAX_VALUE))
            }
            delay(900)
        }
    }
    WordDisplay(
        text = words.getOrElse(i) { "" },
        fontSizeSp = 40,
        fontFamily = readerFontFamily(ReaderFont.LITERATA),
        highlight = true,
        playing = true,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = sentence },
    )
}
