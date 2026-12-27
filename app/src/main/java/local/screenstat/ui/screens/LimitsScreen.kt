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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import local.screenstat.*
import android.content.Intent
import android.provider.Settings
import android.widget.Toast

internal class LimitControl(val state: LimitState, val connected: Boolean,
                            val failure: String?, val edit: (String) -> Unit) {
    val needsRecovery get() = state.loaded && state.rules.isNotEmpty() && inactive != null
    val enforcing get() = state.loaded && inactive == null
    val inactive get() = when {
        state.error -> "Не удалось обновить расход. Повторите обновление."
        !state.access -> "Нужен доступ к статистике, чтобы сверять расход с начала дня."
        !connected -> "Служба ScreenStat не подключена. Даже если лимит исчерпан, приложение откроется. Для блокировки службе нужны события смены приложений. Текст и содержимое окон не читаются."
        else -> failure
    }
}

internal val LocalControl = compositionLocalOf { LimitControl(LimitState(), false, null) {} }

@Composable
internal fun LimitProgress(limit: Limit, compact: Boolean = false) {
    val control = LocalControl.current
    val used = limit.spend.used
    val budget = limit.rule.budget
    val locked = limit.spend.locked
    val message = when {
        locked && control.enforcing -> "Заблокировано до 00:00"
        locked -> "Исчерпан · блокировка не работает"
        used == null -> "Расход неизвестен"
        compact -> "Осталось ${durationLabel(limit.left!!)} из ${durationLabel(budget)}"
        else -> "${used * 100 / budget}% · осталось ${durationLabel(limit.left!!)}"
    }
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (locked) Icon(if (control.enforcing) Icons.Default.Lock else Icons.Default.Warning,
                null, Modifier.size(16.dp), tint = limitColor(1f))
            val text = if (used == null) "Лимит ${durationLabel(budget)}" else "${durationLabel(used)} из ${durationLabel(budget)}"
            Text(if (compact && used != null) message else "$text · $message", style = type.bodySmall,
                color = if (locked && !control.enforcing) colors.error else colors.onSurface)
        }
        if (!compact && used != null) LinearProgressIndicator(progress = { (used.toFloat() / budget).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp), color = limitColor(used.toFloat() / budget),
            trackColor = colors.outlineVariant, drawStopIndicator = {})
    }
}

@Composable
internal fun LimitAction(pkg: String, historical: Boolean) {
    val context = LocalContext.current
    val control = LocalControl.current
    val existing = control.state.rules[pkg]
    val allowed by produceState(false, pkg) {
        value = withContext(Dispatchers.IO) { runCatching { SafeTargets(context).allowed(pkg) }.getOrDefault(false) }
    }
    if (!allowed && existing == null) return
    if (existing != null) LimitProgress(existing)
    if (historical) Hint("Лимит действует с сегодняшнего дня")
    if (control.inactive != null && control.state.loaded) Hint("Контроль лимитов неактивен · проверьте раздел «Лимиты»")
    if (existing?.spend?.locked != true) OutlinedButton({ control.edit(pkg) }, Modifier.fillMaxWidth()) {
        Text(if (existing == null) "Установить лимит" else "Изменить лимит")
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
internal fun LimitIdentity(pkg: String, known: AppUsage?) {
    val context = LocalContext.current
    val app by produceState(known ?: AppUsage(pkg, pkg, null, 0), pkg, known) {
        if (value.icon == null) value = withContext(Dispatchers.IO) { context.appIdentity(pkg) }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AppIcon(app)
        Text(app.name, Modifier.weight(1f), style = type.titleMedium)
    }
}

@Composable
internal fun ControlStatus() {
    val context = LocalContext.current
    val control = LocalControl.current
    val reason = control.inactive
    val scope = rememberCoroutineScope()
    if (!control.state.loaded) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else if (reason != null) {
        val disconnected = !control.connected && control.state.access && !control.state.error
        val enabled = disconnected && context.limitAccessEnabled()
        Notice("Контроль лимитов неактивен", if (enabled)
            "Доступ выдан, но Android не подключил службу. Блокировка не работает. Если связь не восстановилась через несколько секунд, выключите и снова включите «ScreenStat · Лимиты» в специальных возможностях."
            else reason + if (disconnected)
                " В специальных возможностях включите «ScreenStat · Лимиты». Вернитесь сюда и проверьте статус." else "",
            if (control.state.error) "Обновить" else "Открыть настройки") {
            if (control.state.error) {
                scope.launch(Dispatchers.IO) { LimitStore.get(context).refresh() }
            } else try {
                context.startActivity(Intent(if (!control.state.access) Settings.ACTION_USAGE_ACCESS_SETTINGS
                    else Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } catch (_: RuntimeException) {
                Toast.makeText(context, "Откройте настройки доступа Android вручную", Toast.LENGTH_LONG).show()
            }
        }
    } else {
        val backup by LimitStore.get(context).backup.collectAsState()
        Hint(if (backup) "Резервный контроль включён · возможна задержка блокировки"
            else "Контроль включён · новый отсчёт в 00:00")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LimitsScreen(stats: Statistics) {
    val control = LocalControl.current
    val context = LocalContext.current
    var picker by rememberSaveable { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { ControlStatus() }
        item {
            Button({ picker = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Default.Add, null)
                Text("Добавить лимит")
            }
        }
        if (control.state.rules.isEmpty()) item {
            Notice("Дневные лимиты", "Выберите приложение и время на каждый день. Учитывается весь расход с полуночи. Исчерпанный лимит нельзя изменить до завтра.")
        }
        items(control.state.rules.values.sortedBy { it.left ?: Long.MAX_VALUE }, key = { it.rule.pkg }) { limit ->
            val pkg = limit.rule.pkg
            Panel {
                LimitIdentity(pkg, stats.catalog[pkg])
                LimitProgress(limit)
                if (!limit.spend.locked) TextButton({ control.edit(pkg) }) { Text("Изменить лимит") }
                else Hint("Изменения доступны с 00:00")
            }
        }
        if (control.state.rules.isNotEmpty()) item { BackgroundSetup() }
    }
    if (picker) {
        ModalBottomSheet(onDismissRequest = { picker = false }, sheetState = rememberModalBottomSheetState(true)) {
            val choices by produceState<List<AppUsage>?>(null) {
                value = withContext(Dispatchers.IO) { runCatching { SafeTargets(context).list() }.getOrDefault(emptyList()) }
            }
            var query by rememberSaveable { mutableStateOf("") }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).imePadding()) {
                Text("Выберите приложение", style = type.titleLarge)
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    singleLine = true, label = { Text("Поиск по названию") })
                val filtered = remember(choices, query, control.state.rules) {
                    choices?.filter { it.pkg !in control.state.rules && it.name.contains(query.trim(), true) }
                }
                if (filtered == null) LinearProgressIndicator()
                else if (filtered.isEmpty()) Text("Нет доступных приложений")
                else LazyColumn(Modifier.fillMaxHeight(.72f)) {
                    items(filtered, key = { it.pkg }) { app ->
                        Box(Modifier.fillMaxWidth().clickable { picker = false; control.edit(app.pkg) }.padding(vertical = 8.dp)) {
                            LimitIdentity(app.pkg, stats.catalog[app.pkg] ?: app)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BackgroundSetup() {
    val context = LocalContext.current
    val running by LimitMonitor.running.collectAsState()
    val unavailable by LimitMonitor.unavailable.collectAsState()
    var enabled by remember { mutableStateOf(LimitMonitor.enabled(context)) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val realme = android.os.Build.BRAND.equals("realme", true) ||
        android.os.Build.MANUFACTURER.equals("realme", true)
    Panel {
        Text("Работа в фоне", style = type.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Постоянное уведомление", Modifier.weight(1f))
            Switch(enabled, {
                enabled = it
                LimitMonitor.setEnabled(context, it)
            })
        }
        Hint(when {
            unavailable -> "Android не разрешил фоновый запуск. Попробуйте включить режим снова."
            running && !context.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled() ->
                "Режим работает. Чтобы видеть статус, разрешите уведомления в сведениях о приложении."
            running -> "Фоновый режим запущен. Статус блокировки указан в уведомлении."
            else -> "Показывает связь со службой и повышает приоритет процесса. Прошивка всё равно может его остановить."
        })
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            val revision by LimitMonitor.recheck.collectAsState()
            val granted = remember(revision) { Settings.canDrawOverlays(context) }
            val failure by LimitStore.get(context).backupError.collectAsState()
            Text("Резервный контроль", style = type.titleMedium)
            Hint(failure ?: when {
                !enabled -> "Для резерва включите постоянное уведомление. Доступ поверх приложений нужен для показа блокировки."
                !granted -> "Доступ «Поверх других приложений» нужен для показа экрана блокировки."
                !running -> "Доступ выдан. Для резерва нужен запущенный фоновый режим."
                else -> "Доступ выдан. Резерв подхватит контроль при потере связи со службой."
            })
            if (!granted || expanded) {
                OutlinedButton({
                    try {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            android.net.Uri.fromParts("package", context.packageName, null)))
                    } catch (_: RuntimeException) {
                        Toast.makeText(context, "Откройте специальный доступ Android вручную", Toast.LENGTH_LONG).show()
                    }
                }) { Text("Поверх других приложений") }
            }
        }
        HorizontalDivider(color = colors.outlineVariant)
        Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Как настроить работу в фоне", Modifier.weight(1f), style = type.titleMedium)
            Icon(if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                if (expanded) "Свернуть" else "Развернуть", tint = colors.onSurfaceVariant)
        }
        if (!expanded) return@Panel
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            Hint("При потере связи с включённой службой резерв проверяет события приложений с лимитами. Если отключить службу или полностью остановить ScreenStat, резерв не сработает.")
        }
        if (realme) Text("В недавних приложениях нажмите ⋮ на карточке ScreenStat и выберите «Закрепить» или «Заблокировать». Проверьте значок замка. Иначе «Закрыть все» может отключить службу.", style = type.bodyMedium)
        Text("В сведениях о ScreenStat откройте расход батареи. Разрешите фоновую работу и автозапуск, если эти пункты доступны.", style = type.bodyMedium)
        OutlinedButton({
            try {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.fromParts("package", context.packageName, null)))
            } catch (_: RuntimeException) {
                Toast.makeText(context, "Откройте настройки приложения вручную", Toast.LENGTH_LONG).show()
            }
        }) { Text("Сведения о ScreenStat") }
        Hint("После перезагрузки Android подключает включённую службу. Если при проверке она недоступна, ScreenStat предупредит об этом при разрешённых уведомлениях. После принудительной остановки может понадобиться повторное включение.")
    }
}
