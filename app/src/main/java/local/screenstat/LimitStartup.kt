package local.screenstat

import android.app.*
import android.content.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

// Android owns the AccessibilityService binding. Never try to enable it from a receiver.
class LimitStartup : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!handles(intent.action)) return
        val result = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (History.open(app).limits().rules().isEmpty()) return@launch
                LimitMonitor.resumeIfEnabled(app)
                val store = LimitStore.get(app)
                // A binding triggers its own recovery. Give Android time to bind on boot.
                withTimeoutOrNull(4000) { kotlinx.coroutines.flow.combine(store.connected, store.backup) { a, b -> a || b }.first { it } }
                if (store.enforcing) return@launch
                val manager = app.getSystemService(NotificationManager::class.java)
                if (!manager.areNotificationsEnabled()) return@launch
                manager.createNotificationChannel(NotificationChannel(CHANNEL,
                    "Состояние контроля", NotificationManager.IMPORTANCE_DEFAULT))
                val open = PendingIntent.getActivity(app, 0,
                    Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_IMMUTABLE)
                val notification = Notification.Builder(app, CHANNEL)
                    .setSmallIcon(R.drawable.ic_screenstat)
                    .setContentTitle("Контроль лимитов не подключён")
                    .setContentText("Откройте ScreenStat и проверьте раздел «Лимиты».")
                    .setContentIntent(open).setAutoCancel(true).build()
                manager.notify(CHANNEL, 1, notification)
                if (store.enforcing) clearWarning(app)
            } catch (e: RuntimeException) {
                android.util.Log.w("ScreenStatLimit", "Startup check unavailable", e)
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        private const val CHANNEL = "limit_status"
        internal fun handles(action: String?) = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED

        internal fun clearWarning(context: Context) {
            runCatching { context.getSystemService(NotificationManager::class.java).cancel(CHANNEL, 1) }
        }
    }
}
