package local.screenstat.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import local.screenstat.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Overview(stats: Statistics, date: LocalDate, list: LazyListState, busy: Boolean,
                      showSystem: Boolean, categories: Map<String, Category>, select: (LocalDate) -> Unit,
                      refresh: () -> Unit, settings: () -> Unit, open: (String) -> Unit, info: () -> Unit) {
    var grouped by rememberSaveable { mutableStateOf(false) }
    val expanded = rememberSaveable { mutableStateOf<Category?>(null) }
    val record = stats.days[date]
    val apps = remember(stats, date) { stats.ranking(date, 1) }
    val previous = stats.days[date.minusDays(1)]
    val sum = record?.time(null)
    val partial = record?.partial(stats.today) == true
    val diff = if (!partial && previous != null && !previous.partial(stats.today) && sum != null)
        sum - previous.values.values.sum() else null
    PullToRefreshBox(isRefreshing = busy, onRefresh = refresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            item {
                DateSelector(date, stats.today, select)
                Spacer(Modifier.height(16.dp))
            }
            if (stats.access == false) item {
                Notice(if (stats.days.isEmpty()) "Откройте доступ к статистике" else "Доступ отключён",
                    if (stats.days.isEmpty()) "Выберите ScreenStat в настройках Android и разрешите доступ к истории использования. Дневные итоги хранятся только на телефоне до 90 дней."
                    else "Показана сохранённая история. Для обновления разрешите доступ ScreenStat.",
                    "Открыть настройки", settings)
                Spacer(Modifier.height(12.dp))
            }
            if (record != null) {
                item {
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Время в приложениях", Modifier.weight(1f), style = type.titleMedium)
                            IconButton(info) { Icon(Icons.Default.Info, "Как считается время", Modifier.size(24.dp), tint = colors.onSurfaceVariant) }
                        }
                        BigTime(sum)
                        if (diff != null) Text(deltaLabel(diff, if (date == stats.today) "вчера" else "днём ранее"),
                            style = type.bodyMedium, color = colors.onSurfaceVariant)
                        if (partial || android.os.Build.VERSION.SDK_INT < 28) {
                            Text("Данные могут быть неполными", style = type.labelLarge, color = colors.secondary)
                        }
                        if (stats.stale == date) Hint("Показана сохранённая статистика")
                        if (record.meta.zone != java.time.ZoneId.systemDefault().id) Hint("Часовой пояс при сборе — ${record.meta.zone}")
                        Hint("Обновлено · ${updatedLabel(record.meta.updated)}")
                    }
                    Spacer(Modifier.height(16.dp))
                    Segments(listOf("Приложения", "Категории"), if (grouped) 1 else 0) { grouped = it == 1 }
                    Spacer(Modifier.height(8.dp))
                }
                breakdown(apps, categories, grouped, showSystem, expanded, date == stats.today, open)
            } else if (!busy && stats.access == true) item {
                Notice("За этот день нет данных", "Выберите другую дату или повторите обновление. Android хранит события ограниченное время.",
                    if (date == stats.today) "Повторить" else "Сегодня", { if (date == stats.today) refresh() else select(stats.today) })
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
