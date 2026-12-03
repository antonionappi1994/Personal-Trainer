package app.lampo.ui.progress

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.lampo.LampoApplication
import app.lampo.R
import app.lampo.data.ReaderSettings
import app.lampo.training.SampleTexts
import app.lampo.training.TestPhase
import app.lampo.training.TrainingViewModel
import app.lampo.ui.components.WordDisplay
import app.lampo.ui.theme.DisplayFamily
import app.lampo.ui.theme.LampoTheme
import app.lampo.ui.theme.readerFontFamily
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TestScreen(onBack: () -> Unit, vm: TrainingViewModel = viewModel()) {
    val app = LocalContext.current.applicationContext as LampoApplication
    val phase by vm.phase.collectAsStateWithLifecycle()
    val settings by vm.wpm.collectAsStateWithLifecycle()
    val sample by vm.sample.collectAsStateWithLifecycle()
    val index by vm.index.collectAsStateWithLifecycle()
    val playing by vm.playing.collectAsStateWithLifecycle()
    val isPro by app.pro.isPro.collectAsStateWithLifecycle()
    val lang = LocalConfiguration.current.locales[0].language
    val view = LocalView.current
    DisposableEffect(playing) {
        view.keepScreenOn = playing
        onDispose { view.keepScreenOn = false }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.test_title)) },
                navigationIcon = {
                    IconButton(onClick = { vm.reset(); onBack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)) {
            AnimatedContent(phase::class, label = "phase") { _ ->
                when (val p = phase) {
                    TestPhase.Choose -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        Text(stringResource(R.string.test_intro), style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(20.dp))
                        Text(stringResource(R.string.wpm_value, settings.wpm), style = MaterialTheme.typography.headlineSmall)
                        val max = if (isPro) ReaderSettings.MAX_WPM else ReaderSettings.FREE_MAX_WPM
                        Slider(
                            value = settings.wpm.toFloat().coerceAtMost(max.toFloat()),
                            onValueChange = { vm.setWpm((it / 25).roundToInt() * 25) },
                            valueRange = ReaderSettings.MIN_WPM.toFloat()..max.toFloat(),
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(stringResource(R.string.choose_text), style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        SampleTexts.forLanguage(lang).forEach { s ->
                            Surface(
                                onClick = { vm.start(s) },
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            ) {
                                Column(Modifier.padding(16.dp)) {
                                    Text(s.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        stringResource(R.string.test_text_meta, s.wordCount, s.questions.size),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    is TestPhase.Countdown -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(p.seconds.toString(), fontFamily = DisplayFamily, fontSize = 120.sp, color = LampoTheme.colors.pivot)
                    }

                    TestPhase.Reading -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                        val text = vm.text
                        if (text != null) {
                            WordDisplay(
                                text = text.words[index.coerceIn(0, text.size - 1)],
                                fontSizeSp = settings.fontSizeSp,
                                fontFamily = readerFontFamily(settings.font),
                                highlight = settings.highlightOrp,
                                playing = true,
                            )
                            Spacer(Modifier.height(40.dp))
                            LinearProgressIndicator(progress = { index / (text.size - 1).coerceAtLeast(1).toFloat() }, modifier = Modifier.fillMaxWidth())
                        }
                    }

                    is TestPhase.Questions -> {
                        val q = sample?.questions?.getOrNull(p.current)
                        if (q != null) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            Text(
                                stringResource(R.string.question_n, p.current + 1, sample!!.questions.size),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(q.text, style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(20.dp))
                            q.options.forEachIndexed { i, o ->
                                OutlinedButton(
                                    onClick = { vm.answer(i) },
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp).height(56.dp),
                                ) { Text(o, style = MaterialTheme.typography.bodyLarge) }
                            }
                        }
                    }

                    is TestPhase.Result -> Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val r = p.result
                        Spacer(Modifier.height(24.dp))
                        Text(stringResource(R.string.effective_speed), style = MaterialTheme.typography.labelLarge)
                        Text(r.effectiveWpm.toString(), fontFamily = DisplayFamily, fontSize = 96.sp, color = LampoTheme.colors.pivot)
                        Text(stringResource(R.string.wpm_unit), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(20.dp))
                        Text(
                            stringResource(R.string.test_result_detail, r.wpm, r.correct, r.total, r.comprehension),
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(
                                when {
                                    r.comprehension == 100 -> R.string.test_advice_faster
                                    r.comprehension >= 60 -> R.string.test_advice_good
                                    else -> R.string.test_advice_slower
                                }
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(24.dp))
                        if (r.comprehension >= 60) {
                            Button(onClick = { vm.adoptSpeed(r.wpm); vm.reset(); onBack() }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.adopt_speed, r.wpm))
                            }
                        }
                        Row {
                            TextButton(onClick = vm::reset) { Text(stringResource(R.string.test_again)) }
                            TextButton(onClick = { vm.reset(); onBack() }) { Text(stringResource(R.string.done)) }
                        }
                    }
                }
            }
        }
    }
}
