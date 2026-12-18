package app.lampo.training

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.lampo.LampoApplication
import app.lampo.data.ReaderSettings
import app.lampo.data.ReadingMode
import app.lampo.data.TestResult
import app.lampo.reader.BookText
import app.lampo.reader.RsvpEngine
import app.lampo.reader.Tokenizer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface TestPhase {
    data object Choose : TestPhase
    data class Countdown(val seconds: Int) : TestPhase
    data object Reading : TestPhase
    data class Questions(val current: Int, val answers: List<Int>) : TestPhase
    data class Result(val result: TestResult) : TestPhase
}

/** Test di lettura: testo in RSVP alla velocità scelta, poi domande di comprensione. */
class TrainingViewModel(app: Application) : AndroidViewModel(app) {
    private val lampo = app as LampoApplication

    private val _phase = MutableStateFlow<TestPhase>(TestPhase.Choose)
    val phase: StateFlow<TestPhase> = _phase.asStateFlow()

    private val _sample = MutableStateFlow<SampleText?>(null)
    val sample: StateFlow<SampleText?> = _sample.asStateFlow()

    private val testSettings = MutableStateFlow(
        lampo.settings.settings.value.copy(readingMode = ReadingMode.WORD, trainingMode = false, rampUp = true)
    )
    val wpm: StateFlow<ReaderSettings> = testSettings.asStateFlow()

    private val engine = RsvpEngine(viewModelScope, testSettings, maxWpm = { lampo.maxWpm() })
    val index = engine.index
    val playing = engine.playing

    var text: BookText? = null
        private set

    fun setWpm(wpm: Int) {
        testSettings.value = testSettings.value.copy(wpm = wpm.coerceIn(ReaderSettings.MIN_WPM, lampo.maxWpm()))
    }

    fun start(sample: SampleText) {
        _sample.value = sample
        val t = Tokenizer.tokenize(sample.body.lines().asSequence())
        text = t
        engine.load(t, 0)
        engine.onFinished = {
            _phase.value = TestPhase.Questions(0, emptyList())
        }
        viewModelScope.launch {
            for (s in 3 downTo 1) {
                _phase.value = TestPhase.Countdown(s)
                delay(800)
            }
            _phase.value = TestPhase.Reading
            engine.play()
        }
    }

    fun answer(option: Int) {
        val q = _phase.value as? TestPhase.Questions ?: return
        val sample = _sample.value ?: return
        val answers = q.answers + option
        if (answers.size < sample.questions.size) {
            _phase.value = TestPhase.Questions(answers.size, answers)
        } else {
            val correct = answers.indices.count { answers[it] == sample.questions[it].correct }
            val result = TestResult(
                epochDay = lampo.stats.today(),
                at = System.currentTimeMillis(),
                textId = sample.id,
                wpm = testSettings.value.wpm,
                correct = correct,
                total = sample.questions.size,
            )
            lampo.stats.recordTest(result)
            val (w, ms) = engine.drainReading()
            lampo.stats.recordReading(w, ms)
            _phase.value = TestPhase.Result(result)
        }
    }

    /** Usa la velocità del test come velocità di lettura abituale. */
    fun adoptSpeed(wpm: Int) = lampo.settings.update { it.copy(wpm = wpm.coerceAtMost(lampo.maxWpm())) }

    fun reset() {
        engine.pause()
        _phase.value = TestPhase.Choose
    }
}
