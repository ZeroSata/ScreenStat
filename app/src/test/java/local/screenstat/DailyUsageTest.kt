package local.screenstat

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class DailyUsageTest {
    @Test fun combinesPackagesAndSortsByDuration() {
        val rows = listOf(Interval("a", 0, 3), Interval("b", 0, 5),
            Interval("a", 10, 4), Interval("c", 0, 0))
        assertEquals(listOf("a" to 7L, "b" to 5L), summarize(rows))
    }

    @Test fun emptyResponseHasNoTotal() {
        assertEquals(emptyList<Pair<String, Long>>(), summarize(emptyList()))
    }

    @Test fun usesLocalMidnightBeforeDaylightSavingChange() {
        val now = Instant.parse("2025-03-30T12:00:00Z").toEpochMilli()
        assertEquals(Instant.parse("2025-03-29T23:00:00Z").toEpochMilli(),
            midnight(now, ZoneId.of("Europe/Berlin")))
    }

    @Test fun shortSessionsAreVisible() {
        assertEquals("< 1 мин", durationLabel(5000))
        assertEquals("1 ч 5 мин", durationLabel(3900000))
    }
}
