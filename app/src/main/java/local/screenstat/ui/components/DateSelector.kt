package local.screenstat.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import local.screenstat.*

@Composable
internal fun DateSelector(date: LocalDate, today: LocalDate, select: (LocalDate) -> Unit) {
    var calendar by rememberSaveable { mutableStateOf(false) }
    val start = today.minusDays(89)
    val monday = date.minusDays(date.dayOfWeek.value - 1L)
    val title = when (date) {
        today -> "Сегодня, "
        today.minusDays(1) -> "Вчера, "
        else -> ""
    } + date.pretty()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ select(date.minusDays(1)) }, enabled = date > start) {
            Icon(Icons.Default.KeyboardArrowLeft, "Предыдущий день")
        }
        Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(MaterialTheme.shapes.small)
            .clickable { calendar = true }, horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically) {
            AnimatedContent(title, Modifier.weight(1f, fill = false), label = "Дата") {
                Text(it, style = type.titleMedium)
            }
            Icon(Icons.Default.ArrowDropDown, "Календарь", tint = colors.primary)
        }
        IconButton({ select(date.plusDays(1)) }, enabled = date < today) {
            Icon(Icons.Default.KeyboardArrowRight, "Следующий день")
        }
    }
    Week(monday, start, today, date, select)
    if (calendar) {
        var month by remember { mutableStateOf(YearMonth.from(date)) }
        val first = month.atDay(1)
        val grid = first.minusDays(first.dayOfWeek.value - 1L)
        AlertDialog(onDismissRequest = { calendar = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ month = month.minusMonths(1) }, enabled = first > start) {
                        Icon(Icons.Default.KeyboardArrowLeft, "Предыдущий месяц")
                    }
                    Text(first.pretty("LLLL yyyy").replaceFirstChar { it.uppercase() }, Modifier.weight(1f),
                        style = type.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    IconButton({ month = month.plusMonths(1) }, enabled = month < YearMonth.from(today)) {
                        Icon(Icons.Default.KeyboardArrowRight, "Следующий месяц")
                    }
                }
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    repeat((first.dayOfWeek.value - 1 + month.lengthOfMonth() + 6) / 7) { i ->
                        Week(grid.plusWeeks(i.toLong()), start, today, date, {
                            calendar = false
                            select(it)
                        }, month, i == 0)
                    }
                }
            },
            dismissButton = { TextButton({ calendar = false }) { Text("Закрыть") } },
            confirmButton = { TextButton({ calendar = false; select(today) }) { Text("Сегодня") } })
    }
}

@Composable
private fun Week(monday: LocalDate, start: LocalDate, today: LocalDate, date: LocalDate,
                 select: (LocalDate) -> Unit, month: YearMonth? = null, header: Boolean = true) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(7) { i ->
            val day = monday.plusDays(i.toLong())
            val visible = month == null || month == YearMonth.from(day)
            val enabled = visible && day in start..today
            val active = day == date
            val fill by animateColorAsState(if (active) colors.primaryContainer else Color.Transparent, tween(180))
            val ink = when {
                active -> colors.onPrimaryContainer
                !enabled -> colors.onSurfaceVariant.copy(alpha = .45f)
                day == today -> colors.primary
                else -> colors.onSurface
            }
            Column(Modifier.weight(1f).clip(MaterialTheme.shapes.medium).background(fill)
                .clickable(enabled = enabled) { select(day) }
                .semantics { selected = active; if (visible) contentDescription = day.pretty("d MMMM yyyy") }
                .heightIn(min = if (month == null) 64.dp else 48.dp).padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                if (header) Text(listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс")[i],
                    color = if (active || !enabled) ink else colors.onSurfaceVariant, style = type.labelMedium)
                if (month == null) Spacer(Modifier.height(4.dp))
                Text(if (visible) day.dayOfMonth.toString() else "", color = ink, style = type.titleMedium)
                SelectionMark(active && visible)
            }
        }
    }
}
