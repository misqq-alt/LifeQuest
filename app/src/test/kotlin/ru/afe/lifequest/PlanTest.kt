package ru.afe.lifequest

import org.junit.Assert.*
import org.junit.Test

class PlanTest {
    @Test fun timeAndDifficulty() {
        assertEquals(listOf(8,16,24), rates.indices.map { earned("A",0,it,60,1,null).points })
        assertEquals(36, earned("A",0,2,90,1,null).points)
        assertEquals(1, earned("A",0,0,1,1,null).points)
        assertTrue(runCatching { earned("A",0,0,0,1,null) }.isFailure)
    }

    @Test fun bonusesAndCompatibility() {
        val timely = earned("Урок",1,1,30,100,100)
        assertEquals(10, timely.points)
        assertEquals(2, timely.bonus)
        assertEquals(7, earned("Урок",1,1,30,101,100).points)
        val list = listOf(Entry("Зал",0,50,0), timely)
        assertEquals(list, Journal.decode(Journal.encode(list)))
        assertEquals(60, Progress(list).total)
    }

    @Test fun deadlineChangesBonusToPenaltyWithoutRewritingHistory() {
        val onTime = earned("Зал", 0, 1, 75, 100, 100)
        val late = earned("Зал", 0, 1, 75, 101, 100)
        assertEquals(25, onTime.points)
        assertEquals(18, late.points)
        assertEquals(-2, late.bonus)
        assertEquals(1, earned("Зал", 0, 0, 1, 101, 100).points)
        val history = listOf(onTime, late, late.copy(points = 22, bonus = 2))
        assertEquals(history, Journal.decode(Journal.encode(history)))
    }

    @Test fun distinctTasksSortedByDeadline() {
        val a = Plan("Учёба",1,2,300)
        val b = Plan("Учёба",1,2,200)
        assertEquals(listOf(b,a), Plans.decode(Plans.encode(listOf(a,b))))
    }

    @Test fun oldAndNewPlansKeepTheirIdsAndDescriptions() {
        val old = Plans.decode("""[["Зал",0,1,100,"abc"]]""").single()
        assertEquals("", old.description)
        val tasks = listOf(old, old.copy(id = "def", due = 200, description = "Спина\nПлечи"))
        assertEquals(tasks, Plans.decode(Plans.encode(tasks)))
    }

    @Test fun reportsUseLocalMidnightAndKeepOriginalDeletionIndices() {
        val midnight = java.time.Instant.parse("2026-12-16T17:00:00Z").toEpochMilli()
        val entries = listOf(Entry("A", 1, 10, midnight), Entry("B", 0, 20, midnight - 1),
            Entry("C", 3, 7, midnight), Entry("D", 1, 4, midnight + 1))
        val days = journalDays(entries, java.time.ZoneOffset.ofHours(7))
        assertEquals(listOf(21, 20), days.map { it.total })
        assertArrayEquals(intArrayOf(0,14,0,7), days.first().xp)
        assertEquals(listOf(3,2,0), days.first().records.map { it.index })
        assertEquals(1, days.last().records.single().index)
        assertTrue(journalDays(emptyList(), java.time.ZoneOffset.UTC).isEmpty())
    }

    @Test fun recalculatingEditedEntryPreservesDeadlineModifierAndLegacyPoints() {
        val regular = earned("Зал", 0, 1, 30, 100L, null)
        val editedRegular = recalculateEntry(regular, "Зал и пресс", 2, 2, 60, "Новое описание")
        assertEquals(24, editedRegular.points)
        assertEquals(0, editedRegular.bonus)
        assertEquals(2, editedRegular.skill)
        assertEquals(100L, editedRegular.time)

        val onTime = earned("Урок", 1, 1, 30, 100L, 200L)
        assertTrue(onTime.bonus > 0)
        val editedOnTime = recalculateEntry(onTime, "Урок", 1, 2, 60, "")
        assertEquals(30, editedOnTime.points)
        assertEquals(6, editedOnTime.bonus)

        val late = earned("Урок", 1, 1, 60, 300L, 200L)
        assertTrue(late.bonus < 0)
        val editedLate = recalculateEntry(late, "Урок", 1, 2, 60, "")
        assertEquals(22, editedLate.points)
        assertEquals(-2, editedLate.bonus)

        val legacy = Entry("Зал", 0, 50, 1797395430000L)
        val editedLegacy = recalculateEntry(legacy, "Тренировка", 3, 0, 0, "Описание")
        assertEquals(50, editedLegacy.points)
        assertEquals(3, editedLegacy.skill)
        assertEquals(0, editedLegacy.minutes)
    }

    @Test fun deadlineFormatsTodayBasedOnClock() {
        val todayNoon = java.time.LocalDate.of(2026, 12, 18).atTime(12, 0)
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val dueToday = java.time.LocalDate.of(2026, 12, 18).atTime(23, 59)
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val nextDay = java.time.LocalDate.of(2026, 12, 19).atTime(10, 30)
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals("Сегодня 23:59", deadline(dueToday, todayNoon))
        assertEquals("19.12.26 10:30", deadline(nextDay, todayNoon))
    }
}
