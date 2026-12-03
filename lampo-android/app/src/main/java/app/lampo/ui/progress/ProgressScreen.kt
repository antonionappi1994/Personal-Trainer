package app.lampo.ui.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lampo.LampoApplication
import app.lampo.R
import app.lampo.data.DayStat
import app.lampo.data.FreeTier
import app.lampo.ui.components.ProBadge
import app.lampo.ui.theme.LampoTheme
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProgressScreen(onTest: () -> Unit, onPro: () -> Unit, bottomBar: @Composable () -> Unit) {
    val app = LocalContext.current.applicationContext as LampoApplication
    val stats by app.stats.stats.collectAsStateWithLifecycle()
    val settings by app.settings.settings.collectAsStateWithLifecycle()
    val isPro by app.pro.isPro.collectAsStateWithLifecycle()
    val today = app.stats.today()
    var range by remember { mutableIntStateOf(7) }

    Scaffold(bottomBar = bottomBar) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        ) {
            Text(stringResource(R.string.progress_title), style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(top = 20.dp))
            Spacer(Modifier.height(16.dp))

            // Serie e obiettivo di oggi
            val todayStat = stats.day(today)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigStat(
                    modifier = Modifier.weight(1f),
                    value = stats.streak(today).toString(),
                    label = pluralStringResource(R.plurals.streak_label, stats.streak(today)),
                    accent = true,
                    icon = { Icon(Icons.Rounded.LocalFireDepartment, null, tint = LampoTheme.colors.pivot) },
                )
                BigStat(
                    modifier = Modifier.weight(1f),
                    value = "${todayStat.minutes.roundToInt()}/${settings.dailyGoalMinutes}",
                    label = stringResource(R.string.minutes_today),
                )
            }

            // Grafico dei minuti di lettura
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.reading_time), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(range == 7, { range = 7 }, SegmentedButtonDefaults.itemShape(0, 2)) { Text(stringResource(R.string.days_7)) }
                    SegmentedButton(range == 30, { if (isPro) range = 30 else onPro() }, SegmentedButtonDefaults.itemShape(1, 2), icon = {
                        if (!isPro) Icon(Icons.Rounded.Lock, null, Modifier.size(14.dp))
                    }) { Text(stringResource(R.string.days_30)) }
                }
            }
            Spacer(Modifier.height(12.dp))
            val days = stats.lastDays(today, if (isPro) range else FreeTier.STATS_DAYS)
            BarChart(days, settings.dailyGoalMinutes, Modifier.fillMaxWidth().height(170.dp))

            // Totali
            Spacer(Modifier.height(20.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), maxItemsInEachRow = 2) {
                SmallStat(Modifier.weight(1f), formatBig(stats.totalWords), stringResource(R.string.words_read))
                SmallStat(Modifier.weight(1f), "%.1f".format(stats.totalMillis / 3_600_000.0), stringResource(R.string.hours_read))
                SmallStat(Modifier.weight(1f), stats.averageWpm.toString(), stringResource(R.string.avg_wpm))
                SmallStat(Modifier.weight(1f), stats.booksFinished.toString(), stringResource(R.string.books_finished))
            }

            // Obiettivo giornaliero
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.daily_goal), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15, 20, 30, 45, 60).forEach { m ->
                    FilterChip(
                        selected = settings.dailyGoalMinutes == m,
                        onClick = { app.settings.update { it.copy(dailyGoalMinutes = m) } },
                        label = { Text(stringResource(R.string.minutes_short, m)) },
                    )
                }
            }

            // Test di lettura
            Spacer(Modifier.height(24.dp))
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Icon(Icons.Rounded.Quiz, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(32.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.test_title), style = MaterialTheme.typography.headlineSmall)
                    Text(stringResource(R.string.test_desc), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = onTest) { Text(stringResource(R.string.test_start)) }
                }
            }
            if (stats.tests.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.test_history), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    if (!isPro) ProBadge(Modifier.clickable(onClick = onPro))
                }
                Spacer(Modifier.height(8.dp))
                val shown = if (isPro) stats.tests.takeLast(20) else stats.tests.takeLast(1)
                if (isPro && shown.size >= 2) {
                    LineChart(shown.map { it.effectiveWpm }, Modifier.fillMaxWidth().height(120.dp))
                    Spacer(Modifier.height(8.dp))
                }
                shown.reversed().take(5).forEach { r ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(LocalDate.ofEpochDay(r.epochDay).toString(), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(stringResource(R.string.test_row, r.wpm, r.comprehension, r.effectiveWpm), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

private fun formatBig(n: Long): String = when {
    n >= 1_000_000 -> "%.1fM".format(n / 1_000_000.0)
    n >= 10_000 -> "${n / 1000}k"
    else -> n.toString()
}

@Composable
private fun BigStat(modifier: Modifier, value: String, label: String, accent: Boolean = false, icon: (@Composable () -> Unit)? = null) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = if (accent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(value, style = MaterialTheme.typography.displaySmall)
                if (icon != null) {
                    Spacer(Modifier.width(6.dp))
                    icon()
                }
            }
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SmallStat(modifier: Modifier, value: String, label: String) {
    Surface(modifier = modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(14.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BarChart(days: List<DayStat>, goal: Int, modifier: Modifier) {
    val bar = LampoTheme.colors.pivot
    val dim = MaterialTheme.colorScheme.outlineVariant
    val goalColor = MaterialTheme.colorScheme.onSurfaceVariant
    val label = MaterialTheme.colorScheme.onSurfaceVariant
    val max = maxOf(goal.toDouble(), days.maxOfOrNull { it.minutes } ?: 0.0, 1.0)
    val description = days.joinToString { "${LocalDate.ofEpochDay(it.epochDay)}: ${it.minutes.roundToInt()} min" }
    Column(modifier.semantics { contentDescription = description }) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            val n = days.size
            val gap = size.width / n * 0.28f
            val w = size.width / n - gap
            days.forEachIndexed { i, d ->
                val h = (d.minutes / max * size.height).toFloat()
                val x = i * (w + gap) + gap / 2
                drawRoundRect(dim, Offset(x, 0f), Size(w, size.height), CornerRadius(w / 2.5f))
                if (h > 0) drawRoundRect(bar, Offset(x, size.height - h), Size(w, h), CornerRadius(w / 2.5f))
            }
            val gy = size.height - (goal / max * size.height).toFloat()
            var x = 0f
            while (x < size.width) {
                drawLine(goalColor, Offset(x, gy), Offset(x + 8f, gy), 2f)
                x += 16f
            }
        }
        if (days.size <= 7) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                days.forEach {
                    Text(
                        LocalDate.ofEpochDay(it.epochDay).dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                        style = MaterialTheme.typography.labelSmall,
                        color = label,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun LineChart(values: List<Int>, modifier: Modifier) {
    val line = LampoTheme.colors.pivot
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(16.dp)).padding(12.dp)) {
        val min = (values.minOrNull() ?: 0) * 0.9f
        val max = (values.maxOrNull() ?: 1) * 1.1f
        val span = (max - min).coerceAtLeast(1f)
        val step = size.width / (values.size - 1).coerceAtLeast(1)
        drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), 2f)
        val path = Path()
        values.forEachIndexed { i, v ->
            val p = Offset(i * step, size.height - (v - min) / span * size.height)
            if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            drawCircle(line, 4.dp.toPx(), p)
        }
        drawPath(path, line, style = Stroke(3.dp.toPx()))
    }
}
