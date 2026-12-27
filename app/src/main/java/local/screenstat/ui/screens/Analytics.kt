package local.screenstat.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import local.screenstat.*
internal enum class Period(val label: String, val size: Int) {
    WEEK("Неделя", 7), MONTH("Месяц", 30), ALL("90 дней", 90)
}

@Composable
internal fun HistoryScreen(stats: Statistics, categories: Map<String, Category>, showSystem: Boolean,
                           open: (String, LocalDate) -> Unit) {
    var grouped by rememberSaveable { mutableStateOf(false) }
    val expanded = rememberSaveable { mutableStateOf<Category?>(null) }
    var period by rememberSaveable { mutableStateOf(Period.WEEK) }
    val apps = remember(stats, period) { stats.ranking(stats.today, period.size) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp)) {
        item {
            Analytics(stats, null, stats.today, period, colors.primary) { period = it }
        }
        if (apps.isNotEmpty()) {
            item {
                Text("За период", Modifier.padding(vertical = 16.dp), style = type.titleLarge)
                Segments(listOf("Приложения", "Категории"), if (grouped) 1 else 0) { grouped = it == 1 }
            }
            breakdown(apps, categories, grouped, showSystem, expanded) { pkg ->
                val latest = stats.days.filterValues { pkg in it.values }.keys.maxOrNull() ?: stats.today
                open(pkg, latest)
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
internal fun AppDetailsScreen(stats: Statistics, pkg: String, date: LocalDate, category: Category, edit: () -> Unit) {
    val app = stats.catalog[pkg] ?: AppUsage(pkg, pkg, null, 0)
    var period by rememberSaveable { mutableStateOf(Period.WEEK) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                AppIcon(app, 56)
                Column(Modifier.weight(1f)) {
                    Text(app.name, style = type.titleLarge)
                    Row(Modifier.clip(MaterialTheme.shapes.small).clickable(onClick = edit).heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Dot(category.color)
                        Text(category.label, Modifier.weight(1f, fill = false), style = type.bodyMedium)
                        Icon(Icons.Default.Edit, "Изменить категорию", Modifier.size(20.dp), tint = colors.primary)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            LimitAction(pkg, date != stats.today)
            Analytics(stats, pkg, date, period, category.color) { period = it }
        }
    }
}

@Composable
private fun Analytics(stats: Statistics, pkg: String?, date: LocalDate, period: Period, accent: Color, change: (Period) -> Unit) {
    val first = stats.today.minusDays(89)
    val end = maxOf(date, first.plusDays(period.size - 1L))
    val current = remember(stats, end, period, pkg) { stats.series(end, period.size, pkg) }
    val previous = remember(stats, end, period, pkg) { stats.series(end.minusDays(period.size.toLong()), period.size, pkg) }
    var selected by rememberSaveable(date.toEpochDay()) { mutableLongStateOf(date.toEpochDay()) }
    val point = current.points.find { it.date.toEpochDay() == selected } ?: current.points.last()
    Segments(Period.entries.map { it.label }, period.ordinal) {
        selected = date.toEpochDay()
        change(Period.entries[it])
    }
    Spacer(Modifier.height(16.dp))
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(point.date.pretty("d MMMM yyyy"), Modifier.weight(1f), style = type.titleMedium)
            if (period.size > 7) Hint("Листайте график")
        }
        BigTime(point.ms)
        if (point.partial) Hint("За этот день возможны пропуски")
        Spacer(Modifier.height(4.dp))
        Crossfade(period, animationSpec = tween(220), label = "Период") { displayed ->
            val series = if (displayed == period) current else stats.series(
                maxOf(date, first.plusDays(displayed.size - 1L)), displayed.size, pkg)
            UsageBarChart(series, point.date, accent) { selected = it.toEpochDay() }
        }
        Spacer(Modifier.height(4.dp))
        Hint("${current.points.first().date.pretty("d MMM")} — ${end.pretty("d MMM yyyy")}")
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = colors.outlineVariant)
        PeriodSummary(current, previous)
    }
}
