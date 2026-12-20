package local.screenstat

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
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
    fun read(): Screen = try {
        val mode = context.getSystemService(AppOpsManager::class.java).checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
        )
        if (mode != AppOpsManager.MODE_ALLOWED) Screen.Permission else query()
    } catch (_: SecurityException) {
        Screen.Permission
    } catch (_: RuntimeException) {
        Screen.Error
    }

    private fun query(): Screen {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val start = midnight(now, zone)
        val rows = context.getSystemService(UsageStatsManager::class.java)
            .queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, now)
            .orEmpty().map { Interval(it.packageName, it.firstTimeStamp, it.totalTimeInForeground) }
        val apps = summarize(rows).map { (pkg, time) -> describe(pkg, time) }
        if (apps.isEmpty()) return Screen.Empty

        val format = DateTimeFormatter.ofPattern("dd.MM HH:mm").withZone(zone)
        val first = rows.filter { it.duration > 0 }.minOf { it.start }
        val warning = when {
            first < start -> "В сумму может попасть часть вчерашнего дня."
            first > start -> "Данные с начала суток могут быть неполными."
            else -> "Интервалы Android могут отличаться от календарных суток."
        }
        val note = "Начало первого интервала Android — ${format.format(Instant.ofEpochMilli(first))}. " +
            "Запрос до ${format.format(Instant.ofEpochMilli(now))}. $warning"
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
