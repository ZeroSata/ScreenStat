package local.screenstat

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.app.usage.UsageEvents.Event
import android.os.Build
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Process
import androidx.core.graphics.drawable.toBitmap
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal data class AppUsage(val pkg: String, val name: String, val icon: Bitmap?, val ms: Long)

internal sealed interface Screen {
    data object Loading : Screen
    data object Permission : Screen
    data object Empty : Screen
    data object Error : Screen
    data class Data(val apps: List<AppUsage>, val note: String) : Screen
}

internal class UsageReader(private val context: Context) {
    private val pm = context.packageManager

    @Suppress("DEPRECATION")
    fun read(daysAgo: Int): Screen = try {
        val mode = context.getSystemService(AppOpsManager::class.java).checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
        )
        if (mode != AppOpsManager.MODE_ALLOWED) Screen.Permission else query(daysAgo)
    } catch (_: SecurityException) {
        Screen.Permission
    } catch (_: RuntimeException) {
        Screen.Error
    }

    private fun query(daysAgo: Int): Screen {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val (from, start, end) = dayWindow(now, zone, daysAgo)
        val manager = context.getSystemService(UsageStatsManager::class.java)
        val timeline = EventTimeline(start, end)
        val events = manager.queryEvents(from, end) ?: return Screen.Empty
        val e = Event()
        while (events.hasNextEvent() && events.getNextEvent(e)) {
            val change = when (e.eventType) {
                Event.ACTIVITY_RESUMED -> Change.RESUME
                Event.ACTIVITY_PAUSED, Event.ACTIVITY_STOPPED -> Change.PAUSE
                Event.SCREEN_INTERACTIVE -> Change.ON
                Event.SCREEN_NON_INTERACTIVE -> Change.OFF
                Event.KEYGUARD_SHOWN -> Change.LOCK
                Event.KEYGUARD_HIDDEN -> Change.UNLOCK
                Event.DEVICE_SHUTDOWN -> Change.SHUTDOWN
                Event.DEVICE_STARTUP -> Change.BOOT
                else -> continue
            }
            timeline.accept(e.timeStamp, change, e.packageName.orEmpty(), e.className.orEmpty())
        }
        val day = timeline.finish()
        val apps = day.totals.map { (pkg, time) -> describe(pkg, time) }
        if (apps.isEmpty()) return Screen.Empty

        val format = DateTimeFormatter.ofPattern("dd.MM HH:mm").withZone(zone)
        val note = "События Android · ${format.format(Instant.ofEpochMilli(start))} — " +
            format.format(Instant.ofEpochMilli(end)) +
            (if (day.incomplete) "\nВозможны пропуски в истории событий." else "") +
            (if (Build.VERSION.SDK_INT < 28) "\nНет событий блокировки экрана." else "")
        return Screen.Data(apps, note)
    }

    @Suppress("DEPRECATION")
    private fun describe(pkg: String, ms: Long): AppUsage {
        val fallback = AppUsage(pkg, pkg, null, ms)
        return try {
            val info = pm.getApplicationInfo(pkg, 0)
            val name = info.loadLabel(pm).toString().ifBlank { pkg }
            val icon = try {
                info.loadIcon(pm).toBitmap(96, 96)
            } catch (_: RuntimeException) {
                null
            }
            AppUsage(pkg, name, icon, ms)
        } catch (_: PackageManager.NameNotFoundException) {
            fallback
        } catch (_: SecurityException) {
            fallback
        }
    }
}
