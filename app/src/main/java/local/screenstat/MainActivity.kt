package local.screenstat

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    private var screen by mutableStateOf<Screen>(Screen.Loading)
    private var request: Job? = null
    private var rollover: Job? = null
    private var daysAgo by mutableIntStateOf(0)
    private var importJob: Job? = null
    private var imported: LocalDate? = null
    private var importFailed by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Scaffold { insets ->
                    Dashboard(screen, Modifier.padding(insets), ::refresh, ::openSettings, daysAgo, importFailed) {
                        daysAgo = it
                        refresh()
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
        rollover = lifecycleScope.launch {
            while (true) {
                val now = ZonedDateTime.now()
                val next = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
                delay((next.toInstant().toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(1))
                refresh()
            }
        }
    }

    override fun onPause() {
        rollover?.cancel()
        super.onPause()
    }

    private fun refresh() {
        request?.cancel()
        screen = Screen.Loading
        request = lifecycleScope.launch {
            val offset = daysAgo
            val result = withContext(Dispatchers.IO) { UsageReader(applicationContext).read(offset) }
            screen = result
            val today = LocalDate.now()
            if ((result is Screen.Data && !result.denied || result == Screen.Empty) &&
                imported != today && importJob?.isActive != true) {
                importJob = lifecycleScope.launch {
                    try {
                        val finished = withContext(Dispatchers.IO) { UsageReader(applicationContext).backfill() }
                        if (finished) imported = today
                        importFailed = false
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: RuntimeException) {
                        importFailed = true
                    }
                }
            }
        }
    }

    private fun openSettings() {
        try {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        } catch (_: RuntimeException) {
            Toast.makeText(this, "Найдите «Доступ к статистике использования» в настройках Android", Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
private fun Dashboard(state: Screen, modifier: Modifier, refresh: () -> Unit, settings: () -> Unit,
                      daysAgo: Int, importFailed: Boolean, select: (Int) -> Unit) {
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ScreenStat", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                if (state != Screen.Loading && state != Screen.Permission) {
                    TextButton(onClick = refresh) { Text("Обновить") }
                }
            }
        }
        if (importFailed) item { Text("Не удалось обновить историю. Повторите обновление.") }
        item {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                TextButton({ select(daysAgo + 1) }, enabled = daysAgo < 89) { Text("Раньше") }
                Text(when (daysAgo) {
                    0 -> "Сегодня"
                    1 -> "Вчера"
                    else -> LocalDate.now().minusDays(daysAgo.toLong()).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
                })
                TextButton({ select(daysAgo - 1) }, enabled = daysAgo > 0) { Text("Позже") }
            }
        }
        when (state) {
            Screen.Loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            Screen.Permission -> item {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("Время в приложениях", style = MaterialTheme.typography.headlineMedium)
                    Text("Чтобы показать время в каждом приложении, ScreenStat нужен доступ к истории использования. Дневные итоги хранятся на телефоне до 90 дней.")
                    Text("В настройках выберите ScreenStat, разрешите доступ и вернитесь сюда.")
                    Button(onClick = settings) { Text("Открыть настройки") }
                }
            }
            Screen.Empty -> item { Text("Android пока не вернул данные о времени в приложениях. Попробуйте обновить позже.") }
            Screen.Error -> item { Text("Не удалось прочитать статистику Android. Повторите запрос.") }
            is Screen.Data -> {
                if (state.denied) item {
                    Text("Доступ отключён. Доступна сохранённая история.")
                    Button(onClick = settings) { Text("Открыть настройки") }
                }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Время в приложениях · оценка")
                            Text(durationLabel(state.apps.sumOf { it.ms }), style = MaterialTheme.typography.displaySmall)
                            Text("Сумма времени приложений может отличаться от экранного времени.", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                item { Text(state.note, style = MaterialTheme.typography.bodySmall) }
                item { Text("Приложения", style = MaterialTheme.typography.titleLarge) }
                items(state.apps, key = { it.pkg }) { app ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (app.icon != null) {
                            Image(app.icon.asImageBitmap(), null, Modifier.size(40.dp))
                        } else {
                            Surface(Modifier.size(40.dp), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                                Box(contentAlignment = Alignment.Center) { Text("?") }
                            }
                        }
                        Text(app.name, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(durationLabel(app.ms), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}
