package local.screenstat

import android.accessibilityservice.AccessibilityService
import android.app.*
import android.content.*
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import java.time.ZoneId

internal fun Context.unlocked() = getSystemService(PowerManager::class.java).isInteractive &&
    !getSystemService(KeyguardManager::class.java).isKeyguardLocked

class LimitService : AccessibilityService() {
    private val store by lazy { LimitStore.get(this) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timer: Job? = null
    private var detector: Job? = null
    private var active: String? = null
    private var registered = false
    private val accessListener = AppOpsManager.OnOpChangedListener { _, _ ->
        scope.launch { recover() }
    }

    private val events = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> switchTo(null)
                else -> recover()
            }
        }
    }

    override fun onServiceConnected() {
        LimitStartup.clearWarning(this)
        if (registered) {
            recover()
            return
        }
        registered = true
        ContextCompat.registerReceiver(this, events, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        getSystemService(AppOpsManager::class.java).startWatchingMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, packageName, accessListener)
        store.connected.value = true
        store.failure.value = null
        scope.launch { store.revision.collect { recover() } }
    }

    // Only the package is read. No window trees, text, key logging or gestures.
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (detector?.isActive == true) {
            // A switch during refresh invalidates the sampled foreground, not the rule load.
            pendingWindow = pkg
            return
        }
        if (store.state.value.rules.isEmpty() || (pkg == active && timer?.isActive == true)) return
        if (active == null && pkg !in store.state.value.rules) return
        switchTo(pkg.takeIf { it in store.state.value.rules && unlocked() })
    }

    private var pendingWindow: String? = null

    private fun recover() {
        switchTo(null)
        pendingWindow = null
        detector = scope.launch {
            try {
                val sampled = withContext(serial) { store.refresh() }
                val pkg = pendingWindow ?: sampled
                pendingWindow = null
                if (pkg != null && pkg in store.state.value.rules && unlocked()) {
                    detector = null
                    switchTo(pkg)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                store.failure.value = "Не удалось восстановить контроль. Откройте настройки службы."
            }
        }
    }

    private val serial = Dispatchers.IO.limitedParallelism(1)

    private fun switchTo(pkg: String?) {
        detector?.cancel()
        timer?.cancel()
        val previous = active
        active = pkg
        val started = SystemClock.elapsedRealtime()
        if (previous != null) scope.launch(serial) {
            try { store.stop(started) } catch (_: RuntimeException) {
                store.failure.value = "Не удалось сохранить расход."
            }
        }
        if (pkg == null) return
        timer = scope.launch {
            try {
                var due: Long? = null
                while (isActive && active == pkg && unlocked()) {
                    val before = SystemClock.elapsedRealtime()
                    val limit = withContext(serial) {
                        if (SafeTargets(applicationContext).allowed(pkg)) store.check(pkg, started) else null
                    } ?: break
                    if (!isActive || active != pkg || !unlocked()) break
                    if (limit.rule.alerts) {
                        val threshold = withContext(serial) { store.claim(pkg, limit.spend.day) }
                        if (threshold != null) notifyLimit(pkg, threshold)
                    }
                    if (limit.spend.locked) {
                        block(pkg, due ?: started)
                        break
                    }
                    val now = System.currentTimeMillis()
                    val midnight = nextMidnight(now, ZoneId.systemDefault()) - now
                    val elapsed = SystemClock.elapsedRealtime() - before
                    val wait = limit.nextCheck(midnight + elapsed) ?: break
                    due = before + wait
                    delay((wait - elapsed).coerceAtLeast(50))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                store.failure.value = "Не удалось проверить лимит. Проверьте доступ к статистике."
            }
        }
    }

    private suspend fun block(pkg: String, due: Long) {
        if (!unlocked() || active != pkg) return
        try {
            startActivity(Intent(this, BlockedActivity::class.java)
                .putExtra("pkg", pkg).putExtra("due", due)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS))
            delay(850)
        } catch (_: RuntimeException) {
            // Some OEMs reject background activities even from a bound service.
        }
        if (active == pkg && unlocked() && BlockedActivity.visible != pkg) {
            val home = performGlobalAction(GLOBAL_ACTION_HOME)
            store.failure.value = if (home) "Android не открыл экран блокировки. Использован переход домой."
                else "Android запретил переход домой. Проверьте настройки службы."
        }
    }

    private fun notifyLimit(pkg: String, threshold: Long) {
        try {
            val manager = getSystemService(NotificationManager::class.java)
            if (!manager.areNotificationsEnabled()) return
            val channel = "daily_limits"
            manager.createNotificationChannel(NotificationChannel(channel, "Лимиты", NotificationManager.IMPORTANCE_DEFAULT))
            val title = packageManager.getApplicationInfo(pkg, 0).loadLabel(packageManager)
            val text = if (threshold == 0L) "Дневной лимит исчерпан" else "Осталось ${threshold / MINUTE} мин"
            manager.notify(pkg, 1, Notification.Builder(this, channel).setSmallIcon(R.drawable.ic_screenstat)
                .setContentTitle(title).setContentText(text).setAutoCancel(true).build())
        } catch (_: Exception) {
            // A disabled channel or uninstalled package must not interrupt enforcement.
        }
    }

    override fun onInterrupt() = Unit

    private fun disconnect() {
        if (!registered) return
        registered = false
        store.connected.value = false
        unregisterReceiver(events)
        getSystemService(AppOpsManager::class.java).stopWatchingMode(accessListener)
        timer?.cancel()
        detector?.cancel()
        scope.coroutineContext.cancelChildren()
        val end = SystemClock.elapsedRealtime()
        scope.launch(serial) { runCatching { store.stop(end) } }
        active = null
    }

    override fun onUnbind(intent: Intent?): Boolean {
        disconnect()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }
}
