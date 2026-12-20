package local.screenstat

import android.app.*
import android.content.*
import android.provider.Settings
import androidx.core.content.edit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

internal fun Context.limitAccessEnabled(): Boolean {
    val target = ComponentName(this, LimitService::class.java)
    return Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        ?.split(':')?.any { ComponentName.unflattenFromString(it) == target } == true
}

internal enum class MonitorStatus { WAITING, ACTIVE, BACKUP, DISCONNECTED, UNAVAILABLE, EMPTY }

internal fun monitorStatus(state: LimitState, connected: Boolean, failure: String?) = when {
    state.loaded && !state.error && state.rules.isEmpty() -> MonitorStatus.EMPTY
    !connected -> MonitorStatus.DISCONNECTED
    state.error || failure != null -> MonitorStatus.UNAVAILABLE
    !state.loaded -> MonitorStatus.WAITING
    !state.access -> MonitorStatus.UNAVAILABLE
    else -> MonitorStatus.ACTIVE
}

// Shares the enforcement process. No wake lock or permission changes.
class LimitMonitor : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val manager by lazy { getSystemService(NotificationManager::class.java) }
    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Фоновый контроль",
            NotificationManager.IMPORTANCE_LOW))
        try {
            startForeground(ID, notification(MonitorStatus.WAITING))
        } catch (_: RuntimeException) {
            unavailable.value = true
            stopSelf()
            return
        }
        running.value = true
        unavailable.value = false
        val store = LimitStore.get(this)
        scope.launch {
            if (!enabled(this@LimitMonitor) || withContext(Dispatchers.IO) {
                    runCatching { History.open(applicationContext).limits().rules().isEmpty() }
                        .getOrElse { unavailable.value = true; true }
                }) {
                stopSelf()
                return@launch
            }
            if (android.os.Build.VERSION.SDK_INT >= 35) launch {
                BackupLimits(this@LimitMonitor, store).watch()
            }
            combine(store.state, store.connected, store.failure, store.backup) { state, connected, error, backup ->
                if (backup && !connected && state.rules.isNotEmpty()) MonitorStatus.BACKUP
                else monitorStatus(state, connected, error)
            }
                .distinctUntilChanged().collectLatest { status ->
                    if (status == MonitorStatus.EMPTY) {
                        stopSelf()
                        return@collectLatest
                    }
                    if (status == MonitorStatus.DISCONNECTED) delay(4000)
                    if (manager.areNotificationsEnabled()) manager.notify(ID, notification(status))
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) =
        if (running.value) START_STICKY else START_NOT_STICKY

    private fun notification(status: MonitorStatus): Notification {
        val message = when (status) {
            MonitorStatus.ACTIVE -> "Контроль лимитов работает"
            MonitorStatus.BACKUP -> "Резервный контроль через статистику"
            MonitorStatus.DISCONNECTED -> "Нет связи со службой. Проверьте «Лимиты»"
            MonitorStatus.UNAVAILABLE -> "Контроль недоступен. Проверьте «Лимиты»"
            else -> "Проверка контроля лимитов…"
        }
        val open = PendingIntent.getActivity(this, ID, Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_screenstat)
            .setContentTitle("ScreenStat").setContentText(message).setContentIntent(open)
            .setOnlyAlertOnce(true).setOngoing(true).build()
    }

    override fun onDestroy() {
        scope.cancel()
        running.value = false
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "limit_monitor"
        private const val ID = 23
        internal val running = MutableStateFlow(false)
        internal val unavailable = MutableStateFlow(false)
        internal val recheck = MutableStateFlow(0L)
        private fun prefs(context: Context) = context.getSharedPreferences(CHANNEL, MODE_PRIVATE)
        internal fun enabled(context: Context) = prefs(context).getBoolean("enabled", false)

        internal fun setEnabled(context: Context, value: Boolean) {
            prefs(context).edit { putBoolean("enabled", value) }
            unavailable.value = false
            if (value) resumeIfEnabled(context)
            else context.stopService(Intent(context, LimitMonitor::class.java))
        }

        internal fun resumeIfEnabled(context: Context) {
            recheck.update { it + 1 }
            if (!enabled(context) || running.value) return
            try {
                context.startForegroundService(Intent(context, LimitMonitor::class.java))
            } catch (_: RuntimeException) {
                unavailable.value = true
            }
        }
    }
}
