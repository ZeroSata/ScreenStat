package local.screenstat.ui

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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import local.screenstat.*
import local.screenstat.BuildConfig

@Composable
internal fun SettingsScreen(stats: Statistics, showSystem: Boolean, toggleSystem: (Boolean) -> Unit,
                            settings: () -> Unit, manage: () -> Unit, info: () -> Unit, clear: () -> Unit) {
    var confirm by rememberSaveable { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp)) {
        item {
            Group("Статистика") {
                Setting(Icons.Default.List, "Категории", "Распределение приложений", manage)
                Rule()
                Setting(Icons.Default.Settings, "Системные компоненты", "Скрытие не меняет общее время",
                    { toggleSystem(!showSystem) }) { Switch(showSystem, onCheckedChange = null) }
                Rule()
                Setting(Icons.Default.Refresh, "Последнее обновление", updatedLabel(stats.updated))
            }
        }
        item {
            Group("Разрешения") {
                Setting(Icons.Default.Lock, "Доступ к статистике",
                    when (stats.access) { true -> "Разрешён"; false -> "Отключён"; null -> "Проверка доступа" }, settings)
            }
        }
        item {
            Group("Данные") {
                Setting(Icons.Default.DateRange, "90 дней", "История хранится только на телефоне")
                Rule()
                Setting(Icons.Default.Delete, "Очистить историю", "Удалить сохранённые дневные итоги", { confirm = true })
            }
        }
        item {
            Group("О приложении") {
                Setting(Icons.Default.Info, "ScreenStat · ${BuildConfig.VERSION_NAME}", "Как считается время", info)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Очистить историю?") },
        text = { Text("Дневные итоги ScreenStat будут удалены. Лимиты, их расход и блокировки за сегодня, категории, названия и настройки сохранятся. При следующем обновлении Android может вернуть доступную часть истории.") },
        confirmButton = { TextButton({ confirm = false; clear() }) { Text("Очистить") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Отмена") } })
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, Modifier.padding(top = 16.dp, bottom = 8.dp), style = type.titleLarge)
    Surface(shape = MaterialTheme.shapes.large, color = colors.surface) { Column(content = content) }
}

@Composable
private fun Rule() = HorizontalDivider(Modifier.padding(start = 52.dp), color = colors.outlineVariant)

@Composable
private fun Setting(icon: ImageVector, title: String, subtitle: String, click: (() -> Unit)? = null,
                    trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().then(if (click == null) Modifier else Modifier.clickable(onClick = click))
        .padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, tint = colors.onSurfaceVariant)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = type.titleMedium)
            Hint(subtitle)
        }
        if (trailing != null) trailing()
        else if (click != null) Icon(Icons.Default.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
    }
}

@Composable
internal fun ManageCategories(stats: Statistics, categories: Map<String, Category>, edit: (String) -> Unit) {
    val apps = remember(stats.catalog) { stats.catalog.values.sortedBy { it.name.lowercase() } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp)) {
        item { Hint(if (apps.isEmpty()) "В истории пока нет приложений." else "Выберите приложение. Категория изменится для всей истории.") }
        items(apps, key = { it.pkg }) { app ->
            val category = categories.of(app.pkg)
            Row(Modifier.fillMaxWidth().clickable { edit(app.pkg) }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppIcon(app)
                Column(Modifier.weight(1f)) {
                    Text(app.name, style = type.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Hint(category.label)
                }
                Dot(category.color)
                Icon(Icons.Default.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CategorySheet(name: String, manual: Category?, automatic: Category, close: () -> Unit, assign: (Category?) -> Unit) {
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text("Категория", style = type.titleLarge)
            Hint(name, Modifier.padding(vertical = 8.dp))
            Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { assign(null) }
                .heightIn(min = 68.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Dot(automatic.color)
                Column(Modifier.weight(1f)) {
                    Text("Определять автоматически", style = type.titleMedium)
                    Hint(automatic.label)
                }
                if (manual == null) Icon(Icons.Default.Check, "Выбрано", tint = colors.primary)
            }
            HorizontalDivider(color = colors.outlineVariant)
            Category.entries.forEach { category ->
                Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { assign(category) }
                    .heightIn(min = 56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Dot(category.color)
                    Text(category.label, Modifier.weight(1f), style = type.titleMedium)
                    if (category == manual) Icon(Icons.Default.Check, "Выбрано", tint = colors.primary)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
