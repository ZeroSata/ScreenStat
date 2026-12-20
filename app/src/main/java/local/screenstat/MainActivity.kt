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
    private val reader by lazy { UsageReader(applicationContext) }
    private val prefs by lazy { getSharedPreferences("appearance", MODE_PRIVATE) }
    private var stats by mutableStateOf(Statistics())
    private var date by mutableStateOf(LocalDate.now())
    private var busy by mutableStateOf(false)
    private var error by mutableStateOf(false)
    private var importFailed by mutableStateOf(false)
    private var showSystem by mutableStateOf(true)
    private val categories = mutableStateMapOf<String, Category>()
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
        prefs.all.forEach { (key, value) ->
            if (key.startsWith("cat:")) Category.entries.find { it.name == value }?.let {
                categories[key.removePrefix("cat:")] = it
            }
        }
        setContent {
            ScreenStatTheme {
                ScreenStatApp(stats, date, busy, error || importFailed, showSystem, categories.toMap(),
                    select = { date = it; refresh() }, refresh = ::refresh, settings = ::openSettings,
                    toggleSystem = { value -> showSystem = value; prefs.edit { putBoolean("system", value) } },
                    assign = { pkg, category ->
                        categories[pkg] = category
                        prefs.edit { putString("cat:$pkg", category.name) }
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
