package local.screenstat

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class DailyUsageTest {
    private val saved = SavedDay(100, "Europe/Moscow", 20, incomplete = false, closed = true)

    @Test fun staleImportsAndIncompleteHistoryCannotOverwriteFinishedDay() {
        assertEquals(false, shouldReplace(saved, saved.copy(updated = 19)))
        assertEquals(false, shouldReplace(saved, saved.copy(incomplete = true)))
        assertEquals(false, shouldReplace(saved, saved.copy(closed = false)))
        assertEquals(false, shouldReplace(saved, saved.copy(zone = "UTC")))
    }

    @Test fun newerSnapshotCanReplaceOpenDay() {
        assertEquals(true, shouldReplace(saved.copy(closed = false), saved.copy(updated = 25)))
        assertEquals(true, shouldReplace(null, saved))
    }

    @Test fun combinesPackagesAndSortsByDuration() {
        val day = EventTimeline(0, 14)
        day.accept(0, Change.RESUME, "a")
        day.accept(3, Change.PAUSE, "a")
        day.accept(3, Change.RESUME, "b")
        day.accept(8, Change.PAUSE, "b")
        day.accept(10, Change.RESUME, "a")
        assertEquals(listOf("a" to 7L, "b" to 5L), day.finish().totals)
    }

    @Test fun emptyResponseHasNoTotal() {
        assertEquals(DayUsage(emptyList(), true), EventTimeline(0, 10).finish())
    }

    @Test fun usesLocalMidnightBeforeDaylightSavingChange() {
        val now = Instant.parse("2025-03-30T12:00:00Z").toEpochMilli()
        assertEquals(Instant.parse("2025-03-29T23:00:00Z").toEpochMilli(),
            dayWindow(now, ZoneId.of("Europe/Berlin"), 0).start)
    }

    @Test fun previousDayCanHave25Hours() {
        val now = Instant.parse("2025-10-27T12:00:00Z").toEpochMilli()
        val window = dayWindow(now, ZoneId.of("Europe/Berlin"), 1)
        assertEquals(25 * 3600000L, window.end - window.start)
    }

    @Test fun clipsCrossMidnightSessionAndIgnoresNextDay() {
        val day = EventTimeline(100, 200)
        day.accept(60, Change.RESUME, "a")
        day.accept(120, Change.PAUSE, "a")
        day.accept(200, Change.RESUME, "b")
        assertEquals(DayUsage(listOf("a" to 20L), false), day.finish())
    }

    @Test fun wakingAloneDoesNotUnlock() {
        val day = EventTimeline(0, 100)
        day.accept(0, Change.RESUME, "a")
        day.accept(10, Change.OFF)
        day.accept(12, Change.LOCK)
        day.accept(50, Change.ON)
        day.accept(80, Change.UNLOCK)
        assertEquals(listOf("a" to 30L), day.finish().totals)
    }

    @Test fun twoWindowsCountSeparatelyButActivitiesOfOnePackageDoNot() {
        val day = EventTimeline(0, 100)
        day.accept(0, Change.RESUME, "a", "1")
        day.accept(10, Change.RESUME, "a", "2")
        day.accept(20, Change.RESUME, "b")
        day.accept(30, Change.PAUSE, "a", "1")
        assertEquals(listOf("a" to 100L, "b" to 80L), day.finish().totals)
    }

    @Test fun rebootDoesNotBridgeTwoSessions() {
        val day = EventTimeline(0, 100)
        day.accept(0, Change.RESUME, "a")
        day.accept(10, Change.SHUTDOWN)
        day.accept(80, Change.BOOT)
        day.accept(90, Change.RESUME, "b")
        assertEquals(DayUsage(listOf("a" to 10L, "b" to 10L), true, "b"), day.finish())
    }

    @Test fun unexpectedBootDiscardsUnclosedInterval() {
        val day = EventTimeline(0, 100)
        day.accept(-1, Change.RESUME, "a")
        day.accept(80, Change.BOOT)
        assertEquals(DayUsage(emptyList(), true), day.finish())
    }

    @Test fun shortSessionsAreVisible() {
        assertEquals("< 1 мин", durationLabel(5000))
        assertEquals("1 ч 5 мин", durationLabel(3900000))
    }
}
