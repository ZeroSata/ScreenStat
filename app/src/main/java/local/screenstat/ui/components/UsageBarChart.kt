package local.screenstat.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import local.screenstat.*

private fun axis(ms: Long): String = when {
    ms == 0L -> "0"
    ms % 3600000L == 0L -> "${ms / 3600000} ч"
    else -> "${ms / 60000} м"
}

@Composable
internal fun UsageBarChart(series: Series, selection: LocalDate, accent: Color, choose: (LocalDate) -> Unit) {
    val highest = series.points.maxOfOrNull { it.ms ?: 0L } ?: 0L
    val step = if (highest > 3600000) 7200000L else 600000L
    val max = ((highest + step - 1) / step).coerceAtLeast(1) * step
    val initial = if (series.points.size == 7) 0 else series.points.indexOfFirst { it.date == selection }.coerceAtLeast(0)
    val scroll = rememberLazyListState(initial)
    val line = colors.outlineVariant
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val chartWidth = maxWidth - 40.dp
        val weekly = series.points.size == 7
        val columns = if (weekly) 7 else (chartWidth / 48.dp).toInt().coerceIn(1, 7)
        val width = (chartWidth - 1.dp) / columns
        val height = 152.dp
        Column(Modifier.width(40.dp).height(height + 16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            for (value in listOf(max, max / 2, 0L)) Text(axis(value), style = type.labelSmall, color = colors.onSurfaceVariant)
        }
        Box(Modifier.padding(start = 40.dp, top = 8.dp)) {
            Column(Modifier.fillMaxWidth().height(height), verticalArrangement = Arrangement.SpaceBetween) {
                repeat(3) { HorizontalDivider(color = line) }
            }
            LazyRow(state = scroll) {
                items(series.points, key = { it.date.toEpochDay() }) { point ->
                    val active = selection == point.date
                    val fill by animateColorAsState(if (active) accent else accent.copy(alpha = .32f), tween(180))
                    val ratio by animateFloatAsState((point.ms ?: 0).toFloat() / max, tween(240))
                    val description = point.date.pretty() + ", " + (point.ms?.let(::durationLabel) ?: "нет данных")
                    Column(Modifier.width(width).clip(MaterialTheme.shapes.small)
                        .clickable { choose(point.date) }.semantics { selected = active; contentDescription = description },
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.height(height).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                            if (point.ms == null) {
                                Text("–", Modifier.padding(bottom = 6.dp), color = colors.onSurfaceVariant)
                            } else {
                                Box(Modifier.width(20.dp).height(if (point.ms == 0L) 2.dp else maxOf(4.dp, height * ratio))
                                    .background(fill, RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(point.date.pretty(if (weekly) "EE" else "dd.MM"),
                            style = type.labelMedium, color = if (active) colors.onSurface else colors.onSurfaceVariant,
                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal)
                        SelectionMark(active)
                    }
                }
            }
        }
    }
}

@Composable
internal fun PeriodSummary(current: Series, previous: Series) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
            Hint("Всего за период")
            Text(current.total?.let(::durationLabel) ?: "—", style = type.titleLarge)
        }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
            Hint("В среднем за день")
            Text(current.average?.let(::durationLabel) ?: "—", style = type.titleLarge)
        }
    }
    Hint(deltaLabel(current.difference(previous), "за прошлый период"))
    if (!current.complete) {
        Text("Данные могут быть неполными", style = type.labelLarge, color = colors.secondary)
        Hint("Дней с записями · ${current.coverage} из ${current.points.size}. Прочерк означает отсутствие данных.")
    }
}
