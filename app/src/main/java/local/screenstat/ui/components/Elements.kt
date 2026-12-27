package local.screenstat.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import local.screenstat.*

internal val russian = Locale.forLanguageTag("ru")
internal fun LocalDate.pretty(pattern: String = "d MMMM") = format(DateTimeFormatter.ofPattern(pattern, russian))
internal fun updatedLabel(time: Long?) = time?.let {
    DateTimeFormatter.ofPattern("d MMM, HH:mm", russian).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(it))
} ?: "Ещё не обновлялось"

internal fun deltaLabel(delta: Long?, period: String): String = when {
    delta == null -> "Недостаточно данных для сравнения"
    delta == 0L -> "Без изменений"
    else -> "На " + durationLabel(kotlin.math.abs(delta)) +
        (if (delta > 0) " больше" else " меньше") + ", чем $period"
}

@Composable
internal fun SelectionMark(selected: Boolean) {
    val ink by animateColorAsState(if (selected) colors.primary else Color.Transparent, tween(180))
    Box(Modifier.padding(top = 4.dp).size(16.dp, 3.dp).background(ink, CircleShape))
}

@Composable
internal fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = type.bodySmall, color = colors.onSurfaceVariant)
}

@Composable
internal fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = colors.surface) {
        Column(Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
internal fun BigTime(ms: Long?) {
    AnimatedContent(ms, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(180)) }, label = "Время") {
        Text(it?.let(::durationLabel) ?: "Нет данных", style = if (it == null) type.titleLarge else type.displaySmall,
            color = colors.onSurface)
    }
}

@Composable
internal fun Segments(labels: List<String>, index: Int, choose: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(colors.surfaceVariant)
        .padding(4.dp).height(IntrinsicSize.Min)) {
        labels.forEachIndexed { i, label ->
            val active = i == index
            val fill by animateColorAsState(if (active) colors.surface else Color.Transparent, tween(180))
            Box(Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)
                .clip(MaterialTheme.shapes.small).background(fill).semantics { selected = active }
                .clickable(role = Role.Tab) { choose(i) }.padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center) {
                Text(label, style = type.labelLarge, color = if (active) colors.secondary else colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun AppIcon(app: AppUsage, size: Int = 40) {
    val modifier = Modifier.size(size.dp)
    if (app.icon != null) Image(app.icon.asImageBitmap(), null, modifier)
    else Box(modifier.clip(MaterialTheme.shapes.small).background(colors.surfaceVariant), Alignment.Center) {
        Text(app.name.take(1).uppercase(), style = type.titleLarge, color = colors.onSurfaceVariant)
    }
}

@Composable
internal fun Dot(color: Color) {
    Box(Modifier.size(10.dp).background(color, CircleShape))
}

@Composable
internal fun ShareBar(ms: Long, total: Long, color: Color) {
    val fraction by animateFloatAsState(if (total > 0) (ms.toFloat() / total).coerceIn(0f, 1f) else 0f, tween(240))
    Box(Modifier.fillMaxWidth().height(4.dp).background(colors.outlineVariant, CircleShape)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(color, CircleShape))
    }
}

@Composable
internal fun UsageItem(app: AppUsage, total: Long, category: Category, open: (String) -> Unit, today: Boolean) {
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { open(app.pkg) }
        .padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AppIcon(app)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(app.name, Modifier.weight(1f), style = type.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(durationLabel(app.ms), Modifier.widthIn(max = 128.dp), style = type.titleMedium)
            }
            Hint(category.label)
            ShareBar(app.ms, total, category.color)
            if (today) LocalControl.current.state.rules[app.pkg]?.let { LimitProgress(it, compact = true) }
        }
    }
}

@Composable
internal fun CategoryItem(category: Category, apps: List<AppUsage>, total: Long, expanded: Boolean, toggle: () -> Unit) {
    val ms = apps.sumOf { it.ms }
    val percent = if (total > 0) (ms * 100.0 / total + 0.5).toInt() else 0
    Column {
        Column(Modifier.clip(MaterialTheme.shapes.small).clickable(onClick = toggle).padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Dot(category.color)
                Text(category.label, Modifier.weight(1f), style = type.titleMedium)
                Text(durationLabel(ms), Modifier.widthIn(max = 104.dp), style = type.titleMedium)
                Hint("$percent%")
                Icon(if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    if (expanded) "Свернуть" else "Раскрыть", tint = colors.onSurfaceVariant)
            }
            ShareBar(ms, total, category.color)
        }
    }
}

@Composable
internal fun Notice(title: String, message: String, action: String? = null, click: () -> Unit = {}) {
    Panel {
        Text(title, style = type.titleMedium)
        Text(message, style = type.bodyMedium, color = colors.onSurfaceVariant)
        if (action != null) Button(onClick = click) { Text(action) }
    }
}

@Composable
internal fun InfoDialog(close: () -> Unit) {
    AlertDialog(onDismissRequest = close, title = { Text("Как считается время") },
        text = { Text("ScreenStat складывает время активных приложений с местной полуночи. Параллельные окна и системные компоненты входят в сумму, даже если их строки скрыты. Поэтому итог может отличаться от экранного времени Android.\n\nAndroid хранит события ограниченное время. Пропущенные дни исключаются из среднего. Если для приложения нет записи за день, его время неизвестно.") },
        confirmButton = { TextButton(close) { Text("Понятно") } })
}
