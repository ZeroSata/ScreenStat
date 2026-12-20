package local.screenstat

import java.time.LocalDate
import java.time.ZoneId

internal data class DailyRecord(val meta: SavedDay, val values: Map<String, Long>) {
    fun time(pkg: String?): Long? = if (pkg == null) values.values.sum() else values[pkg]
    fun partial(today: LocalDate) = meta.incomplete || meta.zone != ZoneId.systemDefault().id ||
        (!meta.closed && meta.day != today.toEpochDay())
}

internal data class Sample(val date: LocalDate, val ms: Long?, val partial: Boolean)

internal data class Series(val points: List<Sample>) {
    private val known = points.mapNotNull { it.ms }
    val total = known.takeIf { it.isNotEmpty() }?.sum()
    val average = total?.div(known.size)
    val coverage = known.size
    val complete = coverage == points.size && points.none { it.partial }
    fun difference(previous: Series): Long? =
        if (complete && previous.complete && points.size == previous.points.size &&
            total != null && previous.total != null) total - previous.total else null
}

internal data class Statistics(
    val today: LocalDate = LocalDate.now(),
    val days: Map<LocalDate, DailyRecord> = emptyMap(),
    val catalog: Map<String, AppUsage> = emptyMap(),
    val access: Boolean? = null,
    val stale: LocalDate? = null
) {
    val updated = days.values.maxOfOrNull { it.meta.updated }

    fun series(end: LocalDate, count: Int, pkg: String? = null): Series =
        Series(List(count) { i ->
            val date = end.minusDays((count - i - 1).toLong())
            val day = days[date]
            Sample(date, day?.time(pkg), day?.partial(today) == true)
        })

    fun ranking(end: LocalDate, count: Int): List<AppUsage> {
        val totals = mutableMapOf<String, Long>()
        repeat(count) { offset ->
            days[end.minusDays(offset.toLong())]?.values?.forEach { (pkg, ms) ->
                totals[pkg] = totals.getOrDefault(pkg, 0L) + ms
            }
        }
        return totals.map { (pkg, time) ->
            catalog[pkg]?.copy(ms = time) ?: AppUsage(pkg, pkg, null, time)
        }.sortedByDescending { it.ms }
    }
}

// Limit filtering to known OS components. Preinstalled user apps remain visible.
internal fun systemComponent(pkg: String) = pkg in setOf(
    "android", "com.android.systemui", "com.android.launcher", "com.android.launcher3",
    "com.android.permissioncontroller", "com.google.android.permissioncontroller",
    "com.oplus.launcher", "com.google.android.apps.nexuslauncher", "com.miui.home",
    "com.sec.android.app.launcher"
)
