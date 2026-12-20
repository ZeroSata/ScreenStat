package local.screenstat

import java.time.Instant
import java.time.ZoneId

internal data class DayWindow(val from: Long, val start: Long, val end: Long)

internal fun dayWindow(now: Long, zone: ZoneId, daysAgo: Int): DayWindow {
    val date = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().minusDays(daysAgo.toLong())
    fun boundary(offset: Long) = date.plusDays(offset).atStartOfDay(zone).toInstant().toEpochMilli()
    return DayWindow(boundary(-1), boundary(0), minOf(now, boundary(1)))
}

internal fun durationLabel(ms: Long): String {
    val minutes = ms / 60000
    return when {
        ms == 0L -> "0 мин"
        minutes == 0L -> "< 1 мин"
        minutes < 60 -> "$minutes мин"
        else -> "${minutes / 60} ч ${minutes % 60} мин"
    }
}
