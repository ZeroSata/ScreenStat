package local.screenstat

import java.time.Instant
import java.time.ZoneId

internal data class Interval(val pkg: String, val start: Long, val duration: Long)

internal fun midnight(now: Long, zone: ZoneId): Long =
    Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone)
        .toInstant().toEpochMilli()

internal fun summarize(rows: List<Interval>): List<Pair<String, Long>> =
    rows.filter { it.duration > 0 }
        .groupBy { it.pkg }
        .map { (pkg, entries) -> pkg to entries.sumOf { it.duration } }
        .sortedByDescending { it.second }

internal fun durationLabel(ms: Long): String {
    val minutes = ms / 60000
    return when {
        ms == 0L -> "0 мин"
        minutes == 0L -> "< 1 мин"
        minutes < 60 -> "$minutes мин"
        else -> "${minutes / 60} ч ${minutes % 60} мин"
    }
}
