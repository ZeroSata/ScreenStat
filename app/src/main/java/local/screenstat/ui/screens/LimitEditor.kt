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
import android.Manifest
import android.app.NotificationManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType

private val options = listOf(15, 30, 45, 60, 90, 120, 180)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LimitEditor(pkg: String, known: AppUsage?, store: LimitStore, close: () -> Unit) {
    val control = LocalControl.current
    val current = control.state.rules[pkg]
    val initial = ((current?.rule?.budget ?: 60 * MINUTE) / MINUTE).toInt()
    val context = LocalContext.current
    var choice by rememberSaveable(pkg) { mutableIntStateOf(if (initial in options) initial else -1) }
    var hours by rememberSaveable(pkg) { mutableStateOf((initial / 60).toString()) }
    var minutes by rememberSaveable(pkg) { mutableStateOf((initial % 60).toString()) }
    var alerts by rememberSaveable(pkg) { mutableStateOf(current?.rule?.alerts == true) }
    var busy by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }
    var confirmation by remember { mutableStateOf(false) }
    var used by remember { mutableStateOf(current?.spend?.used) }
    val scope = rememberCoroutineScope()
    val duration = if (choice > 0) choice else {
        val h = hours.toIntOrNull() ?: 0
        val m = minutes.toIntOrNull() ?: 0
        if (m in 0..59 && h * 60 + m in 1..1440) h * 60 + m else 0
    }
    val budget = duration * MINUTE
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        alerts = granted
        if (!granted) message = "Уведомления отключены. Контроль времени от них не зависит."
    }

    LaunchedEffect(pkg) {
        try {
            used = withContext(Dispatchers.IO) { store.preview(pkg) }
        } catch (_: RuntimeException) {
            message = "Не удалось проверить расход"
        } finally { busy = false }
    }

    fun save(remove: Boolean = false, confirmed: Boolean = false) {
        if (busy) return
        busy = true
        scope.launch {
            val decision = withContext(Dispatchers.IO) {
                runCatching { store.edit(pkg, if (remove) null else LimitRule(pkg, budget, alerts), confirmed) }
                    .getOrDefault(Decision.UNAVAILABLE)
            }
            busy = false
            when (decision) {
                Decision.SAVED -> close()
                Decision.LOCKED -> message = "Лимит уже исчерпан. Изменения доступны завтра."
                Decision.INVALID -> message = "Проверьте время и доступность приложения."
                Decision.UNAVAILABLE -> message = "Расход недоступен. Проверьте доступ к статистике."
                Decision.CONFIRM -> confirmation = true
            }
        }
    }

    ModalBottomSheet(onDismissRequest = { if (!busy) close() }, sheetState = rememberModalBottomSheetState(true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LimitIdentity(pkg, known)
            Text("Дневной лимит", style = type.titleLarge)
            ControlStatus()
            if (current?.spend?.locked == true) {
                LimitProgress(current)
                Text("Редактирование доступно завтра")
            } else {
                (options + -1).chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { value ->
                            FilterChip(choice == value, { choice = value },
                                label = { Text(if (value < 0) "Свой вариант" else durationLabel(value * MINUTE)) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp))
                        }
                    }
                }
                if (choice < 0) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TimeField("Часы", hours, Modifier.weight(1f)) { hours = it }
                    TimeField("Минуты", minutes, Modifier.weight(1f)) { minutes = it }
                }
                if (duration == 0) Text("Укажите от 1 минуты до 24 часов. Минуты — от 0 до 59.")
                val amount = current?.spend?.used ?: used
                if (amount == null) Hint("Расход за сегодня неизвестен. Остаток уточнится после появления данных.")
                else Text("Сегодня · ${durationLabel(amount)}\nОстанется · ${durationLabel((budget - amount).coerceAtLeast(0))}")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Уведомления")
                        Hint("За 15, 5 и 1 минуту и при исчерпании")
                    }
                    Switch(alerts, { enabled ->
                        if (enabled && Build.VERSION.SDK_INT >= 33 &&
                            !context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()) {
                            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else alerts = enabled
                    })
                }
                Hint("Когда время закончится, изменить или удалить лимит можно будет только завтра.")
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                Button({ save() }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !busy && duration > 0 && control.state.access) {
                    Text("Сохранить")
                }
                if (current != null) TextButton({ save(remove = true) }, Modifier.fillMaxWidth(), enabled = !busy) {
                    Text("Удалить лимит")
                }
            }
            message?.let { Text(it, color = colors.secondary) }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (confirmation) AlertDialog(onDismissRequest = { confirmation = false },
        title = { Text("Время уже израсходовано") },
        text = { Text("Лимит будет зафиксирован до 00:00. " + if (control.inactive == null)
            "При открытии приложение будет заблокировано." else "Контроль неактивен. Для блокировки включите службу.") },
        confirmButton = { TextButton({ confirmation = false; save(confirmed = true) }) { Text("Установить и заблокировать") } },
        dismissButton = { TextButton({ confirmation = false }) { Text("Отмена") } })
}

@Composable
private fun TimeField(label: String, value: String, modifier: Modifier, change: (String) -> Unit) {
    OutlinedTextField(value, { if (it.length <= 2 && it.all(Char::isDigit)) change(it) }, modifier,
        label = { Text(label) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
}
