package ru.afe.lifequest

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class StatsTest {
    private val zone = ZoneOffset.UTC

    private fun entryAt(day: LocalDate, skill: Int = 0, points: Int = 10, minutes: Int = 30): Entry {
        val millis = day.atTime(12, 0).toInstant(zone).toEpochMilli()
        return Entry("Дело", skill, points, millis, minutes, 1, 0)
    }

    @Test fun streakHandlesTodayYesterdayAndBreaks() {
        val today = LocalDate.of(2026, 12, 18)
        assertEquals(StreakStats(0, 0, false, 0), calculateStreak(emptyList(), today, zone))

        val ongoing = listOf(
            entryAt(today.minusDays(2)),
            entryAt(today.minusDays(1)),
            entryAt(today),
            entryAt(today)
        )
        val s1 = calculateStreak(ongoing, today, zone)
        assertEquals(3, s1.current)
        assertEquals(3, s1.best)
        assertTrue(s1.activeToday)
        assertEquals(3, s1.totalActiveDays)

        // If today has no entry yet, yesterday's streak stays alive.
        val pendingToday = listOf(
            entryAt(today.minusDays(10)),
            entryAt(today.minusDays(9)),
            entryAt(today.minusDays(8)),
            entryAt(today.minusDays(7)),
            entryAt(today.minusDays(2)),
            entryAt(today.minusDays(1))
        )
        val s2 = calculateStreak(pendingToday, today, zone)
        assertEquals(2, s2.current)
        assertEquals(4, s2.best)
        assertFalse(s2.activeToday)

        // Gap yesterday resets current streak to 0 while keeping best.
        val broken = listOf(entryAt(today.minusDays(4)), entryAt(today.minusDays(3)), entryAt(today.minusDays(2)))
        val s3 = calculateStreak(broken, today, zone)
        assertEquals(0, s3.current)
        assertEquals(3, s3.best)
    }

    @Test fun periodStatsComputeWeeklyAndMonthlyBuckets() {
        val today = LocalDate.of(2026, 12, 18)
        val entries = listOf(
            entryAt(today, skill = 0, points = 20, minutes = 40),
            entryAt(today, skill = 1, points = 15, minutes = 30),
            entryAt(today.minusDays(6), skill = 2, points = 10, minutes = 20),
            entryAt(today.minusDays(15), skill = 3, points = 50, minutes = 60),
            entryAt(today.minusDays(40), skill = 0, points = 100, minutes = 120)
        )

        val week = calculatePeriodStats(entries, PeriodKind.WEEK, today, zone)
        assertEquals(7, week.days.size)
        assertEquals(45, week.totalXp)
        assertEquals(3, week.totalCount)
        assertEquals(90, week.totalMinutes)
        assertEquals(2, week.activeDays)
        assertArrayEquals(intArrayOf(20, 15, 10, 0), week.skillXp)
        assertEquals(35, week.days.last().totalXp)

        val month = calculatePeriodStats(entries, PeriodKind.MONTH, today, zone)
        assertEquals(30, month.days.size)
        assertEquals(95, month.totalXp)
        assertEquals(4, month.totalCount)
        assertEquals(3, month.activeDays)
        assertArrayEquals(intArrayOf(20, 15, 10, 50), month.skillXp)
    }
}
