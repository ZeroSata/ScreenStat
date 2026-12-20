package local.screenstat

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.app.usage.UsageEvents.Event
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Process
import androidx.core.graphics.drawable.toBitmap
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.time.ZoneId

internal data class AppUsage(
    val pkg: String,
    val name: String,
    val icon: Bitmap?,
    val ms: Long,
    val androidCategory: Int = ApplicationInfo.CATEGORY_UNDEFINED
)

internal class UsageReader(private val context: Context) {
    private val pm = context.packageManager
    private val dao by lazy { History.open(context).dao() }

    @Suppress("DEPRECATION")
    fun allowed() =
        context.getSystemService(AppOpsManager::class.java).checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
        ) == AppOpsManager.MODE_ALLOWED

    private val catalog = mutableMapOf<String, AppUsage>()

    fun read(date: LocalDate?, stale: LocalDate? = null): Statistics {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val last = today.toEpochDay()
        val first = last - 89
        dao.expire(first)
        val access = allowed()
        var outdated = stale
        if (date != null && access) {
            val day = date.toEpochDay().coerceIn(first, last)
            val offset = (last - day).toInt()
            if (!importDay(day, dayWindow(now, zone, offset), zone, now, offset > 0) ||
                dao.snapshot(day)?.updated != now) outdated = date
        }
        val (metadata, rows) = dao.range(first, last)
        val grouped = rows.groupBy { it.day }
        val records = metadata.associate { saved ->
            LocalDate.ofEpochDay(saved.day) to DailyRecord(saved,
                grouped[saved.day].orEmpty().associate { it.pkg to it.ms })
        }
        val packages = rows.mapTo(mutableSetOf()) { it.pkg }
        catalog.keys.retainAll(packages)
        packages.forEach { pkg -> catalog.getOrPut(pkg) { describe(pkg) } }
        return Statistics(today, records, catalog.toMap(), access, outdated)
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

    private fun importDay(date: Long, window: DayWindow, zone: ZoneId, now: Long, closed: Boolean): Boolean {
        val day = queryDay(window, closed) ?: return false
        if (day.totals.isEmpty()) return false
        dao.replace(SavedDay(date, zone.id, now, day.incomplete, closed),
            day.totals.map { (pkg, time) -> DurationRow(date, pkg, time) })
        return true
    }

    fun queryDay(window: DayWindow, closed: Boolean = false): DayUsage? {
        val (from, start, end) = window
        val manager = context.getSystemService(UsageStatsManager::class.java)
        val timeline = EventTimeline(start, end)
        val events = manager.queryEvents(from, end) ?: return null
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
        if (closed && !observed) return null
        return timeline.finish()
    }

    @Suppress("DEPRECATION")
    private fun describe(pkg: String): AppUsage {
        val previous = dao.label(pkg)
        val fallback = AppUsage(pkg, previous ?: pkg, null, 0)
        return try {
            val info = pm.getApplicationInfo(pkg, 0)
            val name = info.loadLabel(pm).toString().ifBlank { pkg }
            if (name != previous) dao.remember(SavedApp(pkg, name))
            val icon = try {
                info.loadIcon(pm).toBitmap(96, 96)
            } catch (_: RuntimeException) {
                null
            }
            AppUsage(pkg, name, icon, 0, info.category)
        } catch (_: PackageManager.NameNotFoundException) {
            fallback
        } catch (_: SecurityException) {
            fallback
        }
    }
}
