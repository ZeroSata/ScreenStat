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
import java.time.LocalDate
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal data class AppUsage(val pkg: String, val name: String, val icon: Bitmap?, val ms: Long)

internal sealed interface Screen {
    data object Loading : Screen
    data object Permission : Screen
    data object Empty : Screen
    data object Error : Screen
    data class Data(val apps: List<AppUsage>, val note: String, val denied: Boolean) : Screen
}

internal class UsageReader(private val context: Context) {
    private val pm = context.packageManager
    private val dao by lazy { History.open(context).dao() }

    @Suppress("DEPRECATION")
    private fun allowed() =
        context.getSystemService(AppOpsManager::class.java).checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
        ) == AppOpsManager.MODE_ALLOWED

    fun read(daysAgo: Int): Screen = try {
        load(daysAgo)
    } catch (_: SecurityException) {
        Screen.Permission
    } catch (_: RuntimeException) {
        Screen.Error
    }

    suspend fun backfill(): Boolean {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay()
        for (offset in 1..89) {
            currentCoroutineContext().ensureActive()
            if (!allowed() || LocalDate.now().toEpochDay() != today) return false
            val date = today - offset
            if (dao.snapshot(date)?.closed == true) continue
            importDay(date, dayWindow(now, zone, offset), zone, now, true)
        }
        return true
    }

    private fun load(daysAgo: Int): Screen {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay()
        val date = today - daysAgo
        dao.expire(today - 89)
        val denied = !allowed()
        val fresh = !denied && importDay(date, dayWindow(now, zone, daysAgo), zone, now, daysAgo > 0)
        val (saved, rows) = dao.load(date) ?: return if (denied) Screen.Permission else Screen.Empty
        val apps = rows.map { describe(it.pkg, it.ms) }
        val format = DateTimeFormatter.ofPattern("dd.MM HH:mm").withZone(zone)
        val note = buildString {
            append("События за ${LocalDate.ofEpochDay(date).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))}")
            append(" · Обновлено ${format.format(Instant.ofEpochMilli(saved.updated))}")
            if (!fresh || saved.updated != now) append("\nПоказаны сохранённые данные.")
            if (saved.zone != zone.id) append("\nЧасовой пояс при сборе — ${saved.zone}.")
            if (saved.incomplete || (!saved.closed && daysAgo > 0)) append("\nВозможны пропуски в истории событий.")
            if (Build.VERSION.SDK_INT < 28) append("\nНет событий блокировки экрана.")
        }
        return Screen.Data(apps, note, denied)
    }

    private fun importDay(date: Long, window: DayWindow, zone: ZoneId, now: Long, closed: Boolean): Boolean {
        val (from, start, end) = window
        val manager = context.getSystemService(UsageStatsManager::class.java)
        val timeline = EventTimeline(start, end)
        val events = manager.queryEvents(from, end) ?: return false
        val e = Event()
        var observed = false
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
            if (e.timeStamp >= start) observed = true
            timeline.accept(e.timeStamp, change, e.packageName.orEmpty(), e.className.orEmpty())
        }
        // A missing historical day must not inherit 24 hours from an open session.
        if (closed && !observed) return false
        val day = timeline.finish()
        if (day.totals.isEmpty()) return false
        dao.replace(SavedDay(date, zone.id, now, day.incomplete, closed),
            day.totals.map { (pkg, time) -> DurationRow(date, pkg, time) })
        return true
    }

    @Suppress("DEPRECATION")
    private fun describe(pkg: String, ms: Long): AppUsage {
        val previous = dao.label(pkg)
        val fallback = AppUsage(pkg, previous ?: pkg, null, ms)
        return try {
            val info = pm.getApplicationInfo(pkg, 0)
            val name = info.loadLabel(pm).toString().ifBlank { pkg }
            if (name != previous) dao.remember(SavedApp(pkg, name))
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
