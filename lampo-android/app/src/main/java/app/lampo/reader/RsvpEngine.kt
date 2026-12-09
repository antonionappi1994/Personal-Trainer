package app.lampo.reader

import app.lampo.data.ReaderSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Motore di presentazione RSVP: mostra una parola (o un gruppo di parole)
 * alla volta, con la durata calcolata da [Rsvp].
 */
class RsvpEngine(
    private val scope: CoroutineScope,
    private val settings: StateFlow<ReaderSettings>,
    /** Velocità massima consentita (dipende da Pro). */
    private val maxWpm: () -> Int = { ReaderSettings.MAX_WPM },
    private val now: () -> Long = { System.currentTimeMillis() },
) {
    private var text: BookText? = null

    private val _index = MutableStateFlow(0)
    val index: StateFlow<Int> = _index.asStateFlow()

    /** Fine (esclusa) del gruppo di parole mostrato. */
    private val _frameEnd = MutableStateFlow(1)
    val frameEnd: StateFlow<Int> = _frameEnd.asStateFlow()

    private val _playing = MutableStateFlow(false)
    val playing: StateFlow<Boolean> = _playing.asStateFlow()

    /** Velocità effettiva (diversa dall'impostazione durante l'allenamento progressivo). */
    private val _effectiveWpm = MutableStateFlow(settings.value.wpm)
    val effectiveWpm: StateFlow<Int> = _effectiveWpm.asStateFlow()

    /** Parole lette e tempo di lettura dall'ultimo [drainReading]. */
    private var pendingWords = 0
    private var pendingMillis = 0L

    var onAdvance: ((index: Int) -> Unit)? = null
    var onFinished: (() -> Unit)? = null
    var onPaused: (() -> Unit)? = null

    private var job: Job? = null
    private var trainingStartedAt = 0L

    fun load(text: BookText, start: Int) {
        pause()
        this.text = text
        setIndex(start.coerceIn(0, (text.size - 1).coerceAtLeast(0)))
    }

    fun toggle() = if (_playing.value) pause() else play()

    fun play() {
        val text = text ?: return
        if (_playing.value || text.size == 0) return
        if (_index.value >= text.size - 1) setIndex(0)
        _playing.value = true
        trainingStartedAt = now()
        job = scope.launch {
            var step = 0
            while (isActive) {
                val s = settings.value
                val i = _index.value
                val chunk = s.chunkSize.coerceIn(1, ReaderSettings.MAX_CHUNK)
                val end = text.chunkEnd(i, chunk)
                _frameEnd.value = end
                val wpm = currentWpm(s)
                _effectiveWpm.value = wpm
                var duration = 0L
                for (k in i until end) {
                    duration += Rsvp.durationMs(
                        word = text.words[k],
                        paragraphEnd = text.isParagraphEnd(k),
                        wpm = wpm,
                        punctuationPause = s.punctuationPause && k == end - 1,
                        rampStep = if (s.rampUp) step else null,
                        lengthWeighting = s.lengthWeighting,
                    )
                }
                // Con più parole per volta l'occhio ne coglie diverse insieme: un po' di sconto.
                if (end - i > 1) duration = (duration * 0.85).toLong()
                val started = now()
                delay(duration)
                pendingMillis += now() - started
                pendingWords += (i until end).count { app.lampo.parser.imageIndex(text.words[it]) == null }
                if (end >= text.size) break
                setIndex(end)
                step++
                onAdvance?.invoke(end)
            }
            _playing.value = false
            if (_index.value >= text.size - 1 || _frameEnd.value >= text.size) onFinished?.invoke()
            onPaused?.invoke()
        }
    }

    fun pause() {
        if (!_playing.value) return
        job?.cancel()
        job = null
        _playing.value = false
        _effectiveWpm.value = settings.value.wpm
        onPaused?.invoke()
    }

    fun seekTo(index: Int) {
        val text = text ?: return
        val wasPlaying = _playing.value
        if (wasPlaying) pause()
        setIndex(index.coerceIn(0, (text.size - 1).coerceAtLeast(0)))
        if (wasPlaying) play()
    }

    /** Restituisce e azzera parole e millisecondi letti (per le statistiche). */
    fun drainReading(): Pair<Int, Long> {
        val r = pendingWords to pendingMillis
        pendingWords = 0
        pendingMillis = 0
        return r
    }

    private fun currentWpm(s: ReaderSettings): Int {
        val cap = maxWpm()
        val base = s.wpm.coerceIn(ReaderSettings.MIN_WPM, cap)
        if (!s.trainingMode) return base
        val steps = ((now() - trainingStartedAt) / ReaderSettings.TRAINING_STEP_MS).toInt()
        val target = s.trainingTargetWpm.coerceIn(base, cap)
        return (base + steps * ReaderSettings.TRAINING_STEP_WPM).coerceAtMost(target)
    }

    private fun setIndex(i: Int) {
        _index.value = i
        val t = text ?: return
        _frameEnd.value = t.chunkEnd(i, settings.value.chunkSize.coerceIn(1, ReaderSettings.MAX_CHUNK)).coerceAtMost(t.size)
    }

    /** Da chiamare quando cambia la dimensione del gruppo di parole. */
    fun refreshFrame() = setIndex(_index.value)
}
