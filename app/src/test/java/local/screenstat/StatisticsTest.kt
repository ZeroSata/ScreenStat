package local.screenstat

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class StatisticsTest {
    private val today = LocalDate.of(2026, 12, 20)
    private fun record(date: LocalDate, amounts: Map<String, Long>, partial: Boolean = false) =
        DailyRecord(SavedDay(date.toEpochDay(), ZoneId.systemDefault().id, 1, partial, true), amounts)

    private val yesterday = today.minusDays(1)
    private val data = Statistics(today, mapOf(
        today to record(today, mapOf("a" to 10L, "b" to 8L)),
        yesterday to record(yesterday, mapOf("b" to 12L))
    ))

    @Test fun missingDaysAreNotZeros() {
        val week = data.series(today, 7)
        assertEquals(2, week.coverage)
        assertEquals(30L, week.total)
        assertEquals(15L, week.average)
        assertNull(week.points.first().ms)
        assertNull(week.difference(data.series(today.minusWeeks(1), 7)))
    }

    @Test fun individualAppUsesOnlyKnownDates() {
        val series = data.series(today, 7, "a")
        assertEquals(1, series.coverage)
        assertEquals(10L, series.average)
        assertNull(data.series(today, 7, "missing").total)
    }

    @Test fun comparisonRequiresComparableCoverage() {
        assertEquals(6L, data.series(today, 1).difference(data.series(yesterday, 1)))
        val incomplete = Series(listOf(Sample(today, 10, true)))
        assertNull(incomplete.difference(data.series(yesterday, 1)))
    }

    @Test fun rankingMatchesChartAndSortsByTime() {
        val ranked = data.ranking(today, 7)
        assertEquals(listOf("b", "a"), ranked.map { it.pkg })
        assertEquals(data.series(today, 7).total, ranked.sumOf { it.ms })
    }

    @Test fun systemFilterKeepsPreinstalledApps() {
        assertTrue(systemComponent("com.android.systemui"))
        assertFalse(systemComponent("com.android.chrome"))
        assertFalse(systemComponent("com.android.settings"))
    }

    @Test fun zeroAndUnknownRemainDistinct() {
        val series = Series(listOf(Sample(today, 0, false), Sample(yesterday, null, false)))
        assertEquals(1, series.coverage)
        assertEquals(0L, series.average)
        assertEquals(today.minusDays(89), data.series(today, 90).points.first().date)
    }
}
