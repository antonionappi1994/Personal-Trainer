package app.lampo.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

data class DayStat(val epochDay: Long, val words: Int, val millis: Long) {
    val minutes: Double get() = millis / 60_000.0
    val wpm: Int get() = if (millis < 5_000) 0 else (words / (millis / 60_000.0)).toInt()
}

/** Risultato di un test di lettura con domande di comprensione. */
data class TestResult(
    val epochDay: Long,
    val at: Long,
    val textId: String,
    val wpm: Int,
    val correct: Int,
    val total: Int,
) {
    val comprehension: Int get() = if (total == 0) 0 else correct * 100 / total
    /** Velocità "efficace": velocità × comprensione. */
    val effectiveWpm: Int get() = wpm * correct / total.coerceAtLeast(1)
}

data class Stats(
    val days: Map<Long, DayStat> = emptyMap(),
    val tests: List<TestResult> = emptyList(),
    val booksFinished: Int = 0,
) {
    fun day(epochDay: Long) = days[epochDay] ?: DayStat(epochDay, 0, 0)
    val totalWords: Long get() = days.values.sumOf { it.words.toLong() }
    val totalMillis: Long get() = days.values.sumOf { it.millis }
    val averageWpm: Int get() = if (totalMillis < 5_000) 0 else (totalWords / (totalMillis / 60_000.0)).toInt()

    /** Giorni consecutivi con almeno un minuto di lettura (oggi può ancora mancare). */
    fun streak(today: Long): Int {
        var d = if ((days[today]?.millis ?: 0) >= 60_000) today else today - 1
        var n = 0
        while ((days[d]?.millis ?: 0) >= 60_000) {
            n++
            d--
        }
        return n
    }

    fun lastDays(today: Long, count: Int): List<DayStat> = (count - 1 downTo 0).map { day(today - it) }
}

class StatsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("stats", Context.MODE_PRIVATE)
    private val _stats = MutableStateFlow(load())
    val stats: StateFlow<Stats> = _stats.asStateFlow()

    var clock: () -> LocalDate = { LocalDate.now() }

    fun today(): Long = clock().toEpochDay()

    @Synchronized
    fun recordReading(words: Int, millis: Long) {
        if (words <= 0 && millis <= 0) return
        val day = today()
        val s = _stats.value
        val cur = s.day(day)
        val days = s.days.toMutableMap()
        days[day] = cur.copy(words = cur.words + words, millis = cur.millis + millis)
        // Conserva circa 13 mesi di storico.
        days.keys.filter { it < day - 400 }.forEach { days.remove(it) }
        publish(s.copy(days = days))
    }

    @Synchronized
    fun recordTest(result: TestResult) {
        val s = _stats.value
        publish(s.copy(tests = (s.tests + result).takeLast(200)))
    }

    @Synchronized
    fun recordBookFinished() {
        val s = _stats.value
        publish(s.copy(booksFinished = s.booksFinished + 1))
    }

    @Synchronized
    fun replaceAll(stats: Stats) = publish(stats)

    private fun publish(s: Stats) {
        _stats.value = s
        prefs.edit().putString("data", toJson(s).toString()).apply()
    }

    private fun load(): Stats = prefs.getString("data", null)?.let { runCatching { fromJson(JSONObject(it)) }.getOrNull() } ?: Stats()

    companion object {
        fun toJson(s: Stats): JSONObject {
            val days = JSONArray()
            s.days.values.sortedBy { it.epochDay }.forEach {
                days.put(JSONObject().put("d", it.epochDay).put("w", it.words).put("ms", it.millis))
            }
            val tests = JSONArray()
            s.tests.forEach {
                tests.put(
                    JSONObject().put("d", it.epochDay).put("at", it.at).put("t", it.textId)
                        .put("wpm", it.wpm).put("c", it.correct).put("n", it.total)
                )
            }
            return JSONObject().put("days", days).put("tests", tests).put("finished", s.booksFinished)
        }

        fun fromJson(o: JSONObject): Stats {
            val days = HashMap<Long, DayStat>()
            o.optJSONArray("days")?.let { a ->
                for (i in 0 until a.length()) {
                    val d = a.getJSONObject(i)
                    days[d.getLong("d")] = DayStat(d.getLong("d"), d.getInt("w"), d.getLong("ms"))
                }
            }
            val tests = ArrayList<TestResult>()
            o.optJSONArray("tests")?.let { a ->
                for (i in 0 until a.length()) {
                    val t = a.getJSONObject(i)
                    tests += TestResult(t.getLong("d"), t.getLong("at"), t.getString("t"), t.getInt("wpm"), t.getInt("c"), t.getInt("n"))
                }
            }
            return Stats(days, tests, o.optInt("finished", 0))
        }
    }
}
