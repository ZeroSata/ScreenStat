package local.screenstat

import android.content.Intent
import android.content.res.Configuration
import androidx.core.content.edit
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import local.screenstat.ui.*
import java.time.LocalDate
import java.time.ZonedDateTime

class MainActivity : ComponentActivity() {
    internal var excludeCard by mutableStateOf(false)
        private set

    @Suppress("DEPRECATION")
    internal fun setCardExcluded(exclude: Boolean) {
        try {
            val tasks = getSystemService(android.app.ActivityManager::class.java).appTasks
            // Only our main task. The separate block screen always stays out of Recents.
            val task = tasks.first { it.taskInfo.id == taskId }
            task.setExcludeFromRecents(exclude)
            excludeCard = exclude
            prefs.edit { putBoolean("excludeCard", exclude) }
        } catch (_: RuntimeException) {
            Toast.makeText(this, "Android не разрешил изменить показ карточки", Toast.LENGTH_LONG).show()
        }
    }

    private val reader by lazy { UsageReader(applicationContext) }
    private val prefs by lazy { getSharedPreferences("appearance", MODE_PRIVATE) }
    private var stats by mutableStateOf(Statistics())
    private var date by mutableStateOf(LocalDate.now())
    private var busy by mutableStateOf(false)
    private var error by mutableStateOf(false)
    private var importFailed by mutableStateOf(false)
    private var showSystem by mutableStateOf(true)
    private val overrides by lazy { CategoryOverrides(prefs) }
    private val manual = mutableStateMapOf<String, Category>()
    private var request: Job? = null
    private var rollover: Job? = null
    private var importJob: Job? = null
    private var imported: LocalDate? = null
    private val lock = Mutex()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        savedInstanceState?.let { date = LocalDate.ofEpochDay(it.getLong("date", date.toEpochDay())) }
        showSystem = prefs.getBoolean("system", true)
        manual.putAll(overrides.load())
        setContent {
            ScreenStatTheme {
                ScreenStatApp(stats, date, busy, error || importFailed, showSystem, manual.toMap(),
                    select = { date = it; refresh() }, refresh = ::refresh, settings = ::openSettings,
                    toggleSystem = { value -> showSystem = value; prefs.edit { putBoolean("system", value) } },
                    assign = { pkg, category ->
                        overrides.save(pkg, category)
                        if (category == null) manual.remove(pkg) else manual[pkg] = category
                    }, clear = ::clearHistory)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        enableEdgeToEdge()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putLong("date", date.toEpochDay())
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        if (prefs.getBoolean("excludeCard", false)) setCardExcluded(true)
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
        lifecycleScope.launch(Dispatchers.IO) { LimitStore.get(applicationContext).refresh() }
        val today = LocalDate.now()
        if (date == stats.today) date = today
        date = date.coerceIn(today.minusDays(89), today)
        val selected = date
        request?.cancel()
        busy = true
        request = lifecycleScope.launch {
            try {
                stats = withContext(Dispatchers.IO) { lock.withLock { reader.read(selected) } }
                error = false
                if (stats.access == true && imported != today && importJob?.isActive != true) {
                    startImport(today)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                error = true
            } finally {
                if (isActive) busy = false
            }
        }
    }

    private fun startImport(today: LocalDate) {
        importJob = lifecycleScope.launch {
            try {
                val complete = withContext(Dispatchers.IO) { reader.backfill() }
                val previous = stats
                val result = withContext(Dispatchers.IO) { lock.withLock { reader.read(null, previous.stale) } }
                if (stats === previous) stats = result
                if (complete) imported = today
                importFailed = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                importFailed = true
            }
        }
    }

    private fun clearHistory() {
        val pending = request
        val importing = importJob
        request = lifecycleScope.launch {
            busy = true
            try {
                pending?.cancelAndJoin()
                importing?.cancelAndJoin()
                stats = withContext(Dispatchers.IO) {
                    lock.withLock {
                        History.open(applicationContext).dao().clearDays()
                        reader.read(null)
                    }
                }
                imported = null
                error = false
                importFailed = false
                Toast.makeText(this@MainActivity, "История очищена", Toast.LENGTH_SHORT).show()
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                error = true
            } finally {
                if (isActive) busy = false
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
