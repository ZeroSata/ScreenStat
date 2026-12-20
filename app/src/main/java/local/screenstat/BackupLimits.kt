package local.screenstat

import android.app.usage.UsageEvents.Event
import android.app.usage.UsageEventsQuery
import android.app.usage.UsageStatsManager
import android.content.*
import android.os.SystemClock
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import java.time.LocalDate
import java.time.ZoneId

internal fun backupAllowed(bound: Boolean, enabled: Boolean, overlay: Boolean, usage: Boolean) =
    !bound && enabled && overlay && usage

// Keep a newer foreground activity even if the previous activity pauses late.
internal class ForegroundGuard(private val target: String) {
    private var top: String? = target
    val matches get() = top == target
    fun accept(pkg: String?, resumed: Boolean) {
        if (resumed) top = pkg
        else if (pkg == top) top = null
    }
}

internal fun backupDeadline(now: Long, limit: Limit?, midnight: Long): Long {
    val left = limit?.left ?: return midnight
    return if (limit.spend.locked) midnight else minOf(midnight, now + left.coerceAtLeast(250))
}

@RequiresApi(35)
internal class BackupLimits(private val app: Context, private val store: LimitStore) {
    private val reader = UsageReader(app)
    private val manager = app.getSystemService(UsageStatsManager::class.java)

    private fun permitted() = backupAllowed(store.connected.value, app.limitAccessEnabled(),
        Settings.canDrawOverlays(app), reader.allowed())

    private fun changes() = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { trySend(Unit) }
        }
        ContextCompat.registerReceiver(app, receiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        trySend(Unit)
        awaitClose { app.unregisterReceiver(receiver) }
    }

    suspend fun watch() {
        combine(store.connected, store.revision, LimitMonitor.recheck, changes()) { _, _, _, _ -> Unit }
            .collectLatest {
                store.backupError.value = null
                try {
                    if (store.connected.value || !permitted() || !app.unlocked()) return@collectLatest
                    track()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: RuntimeException) {
                    if (BuildConfig.DEBUG) android.util.Log.w("ScreenStatLimit", "Backup unavailable: ${e.javaClass.simpleName}")
                    store.backupError.value = "Резерв недоступен. Проверьте доступ к статистике и показ поверх приложений."
                } finally {
                    store.backup.value = false
                }
            }
    }

    // The short query is only a wake-up signal. Room is updated exclusively by the
    // normal serialized day reconciliation, never by adding polling intervals.
    private fun changed(from: Long, end: Long, packages: Set<String>): Boolean {
        val query = UsageEventsQuery.Builder(from, end)
            .setPackageNames(*packages.toTypedArray())
            .setEventTypes(Event.ACTIVITY_RESUMED, Event.ACTIVITY_PAUSED, Event.ACTIVITY_STOPPED)
            .build()
        return checkNotNull(manager.queryEvents(query)).hasNextEvent()
    }

    private suspend fun track() {
        var cursor = System.currentTimeMillis()
        var deadline = 0L
        var checked = false
        while (currentCoroutineContext().isActive && app.unlocked() && permitted()) {
            val now = System.currentTimeMillis()
            val packages = store.state.value.rules.keys
            val due = !checked || now <= cursor || SystemClock.elapsedRealtime() >= deadline
            if (due || (packages.isNotEmpty() && withContext(Dispatchers.IO) {
                    changed((cursor - 500).coerceAtLeast(0), now, packages)
                })) {
                val started = SystemClock.elapsedRealtime()
                val pkg = withContext(Dispatchers.IO) { store.refresh() }
                val state = store.state.value
                if (!state.access || state.error || state.rules.isEmpty() || !permitted()) return
                if (!store.backup.value) {
                    store.backup.value = true
                    LimitStartup.clearWarning(app)
                }
                val limit = state.rules[pkg]
                val midnight = started + nextMidnight(now, ZoneId.systemDefault()) - now
                deadline = backupDeadline(started, limit, midnight)
                checked = true
                if (pkg != null && limit?.spend?.locked == true && BlockedActivity.visible == null &&
                    limit.spend.day == LocalDate.now().toEpochDay() && withContext(Dispatchers.IO) {
                        SafeTargets(app).allowed(pkg) && stillForeground(pkg, now - 5000)
                    } && permitted() && app.unlocked()) {
                    val panel = LimitPanel(app, limit)
                    if (withContext(Dispatchers.IO) { stillForeground(pkg, now - 5000) } &&
                        app.unlocked() && permitted()) {
                        try {
                            panel.show(started)
                            var since = now - 5000
                            while (app.unlocked() && permitted() &&
                                limit.spend.day == LocalDate.now().toEpochDay()) {
                                delay(350)
                                val next = System.currentTimeMillis() - 1500
                                if (!withContext(Dispatchers.IO) { stillForeground(pkg, since) }) break
                                since = next
                                panel.update()
                            }
                        } finally {
                            panel.close()
                        }
                        checked = false
                        continue
                    }
                }
            }
            cursor = now
            delay((deadline - SystemClock.elapsedRealtime()).coerceIn(100, 1500))
        }
    }

    // Never launch over a newer activity (including Settings or an emergency dialer).
    private fun stillForeground(pkg: String, from: Long): Boolean {
        val events = manager.queryEvents(UsageEventsQuery.Builder(from, System.currentTimeMillis())
            .setEventTypes(Event.ACTIVITY_RESUMED, Event.ACTIVITY_PAUSED).build()) ?: return false
        val event = Event()
        val guard = ForegroundGuard(pkg)
        while (events.hasNextEvent() && events.getNextEvent(event)) {
            guard.accept(event.packageName, event.eventType == Event.ACTIVITY_RESUMED)
        }
        return guard.matches
    }
}
