package ru.afe.lifequest

import org.junit.Assert.*
import org.junit.Test

class ProgressTest {
    private val legacy = """[["Зал",0,50,1797395430000],["Учёба",1,25,1797395440000],["Прогулка",2,10,1797395450000],["Уборка",3,25,1797395460000]]"""
    private val training = Entry("Зал", 0, 50, 1797395430000L)

    @Test fun javaJournalRoundTripsWithoutChangingOrderOrDates() {
        val entries = Journal.decode(legacy)
        assertEquals(training, entries.first())
        assertEquals(legacy, Journal.encode(entries))
        val progress = Progress(entries)
        assertEquals(110, progress.total)
        assertArrayEquals(intArrayOf(50, 25, 10, 25), progress.stats)
        assertEquals(2, level(progress.total))
    }

    @Test fun emptyAndCustomTasksRoundTrip() {
        assertTrue(Journal.decode("[]").isEmpty())
        val entries = listOf(training.copy(task = "Книга «Тест» / 3 главы 📚"))
        assertEquals(entries, Journal.decode(Journal.encode(entries)))
    }

    @Test fun everySkillTriggersEvolutionAtBothThresholds() {
        for (target in listOf(900, 2400)) {
            val p = Progress(listOf(training.copy(points = target - 1)))
            for (skill in skills.indices) {
                val gain = training.copy(skill = skill, points = 1)
                assertTrue(p.reward(gain).evolves)
                val after = Progress(p.entries + gain)
                assertEquals(p.stage + 1, after.stage)
                assertFalse(after.reward(gain).evolves)
            }
        }
    }

    @Test fun level17UsesSecondFormForBothHeroes() {
        val p = Progress(listOf(training.copy(points = 700), training.copy(skill = 1, points = 890),
            training.copy(skill = 3, points = 100)))
        assertEquals(17, level(p.total))
        assertEquals("Атлет", formsFor(0)[p.stage])
        assertEquals("Профессор", formsFor(2)[p.stage])
        assertEquals(710, p.remainingForForm())
    }

    @Test fun stagesFollowThresholdsAndDeletion() {
        assertEquals(listOf(0, 0, 1, 1, 2, 2), listOf(0, 899, 900, 2399, 2400, 9999).map(::stageFor))
        val entries = List(48) { training }
        assertEquals(2, Progress(entries).stage)
        val back = Progress(entries.dropLast(1))
        assertEquals(1, back.stage)
        assertTrue(back.reward(training).evolves)
    }

    @Test fun independentSkillLevelShowsItsOwnMessage() {
        val progress = Progress(listOf(training, training.copy(skill = 3)))
        assertEquals("Сила  2!", progress.reward(training).message)
        assertNull(Progress(emptyList()).reward(training).message)
    }

    @Test fun descriptionSurvivesWithLegacyAndLateEntries() {
        val record = earned("Делал МЛ", 1, 2, 60, 2, 1).copy(description = "Подготовил данные\nОбучил модель")
        val rows = Journal.decode(legacy) + record
        assertEquals(rows, Journal.decode(Journal.encode(rows)))
        assertTrue(rows.first().description.isEmpty())
    }

    @Test fun shortcutsRankTapsThenUsesAndMergeDuplicates() {
        val entries = listOf(training, training.copy(task = "Тренировка в зале"), training.copy(task = "МЛ"))
        val plans = listOf(Plan("мл", 1, 2, 100), Plan("Йога", 2, 1, 110))
        val choices = shortcuts(entries, plans) { if (it == "йога") 3 else 0 }
        assertEquals(listOf("йога","зал","мл"), choices.take(3).map { it.key })
        assertEquals(6, choices.size)
        assertEquals(2, choices[2].effort)
        assertEquals(1, choices[2].skill)
        assertEquals("зал", shortcuts(emptyList(), emptyList()) { 0 }.first().key)
    }

    @Test fun allSixAnimationsUseThreePosesAndLoop() {
        for (hero in heroNames.keys) for (stage in 0..2) {
            assertEquals(setOf(0,1,2), (0 until 6000 step 100).map { poseFor(hero,stage,it) }.toSet())
            assertEquals(poseFor(hero,stage,0), poseFor(hero,stage,6000))
        }
    }

    @Test fun heroSpecsPreserveLegacyIdsAndForms() {
        assertEquals("Бодибилдер", heroSpec(0).name)
        assertEquals("Студент", heroSpec(2).name)
        assertEquals(2, heroSpec(1).id)
        assertEquals(2, heroSpec(3).id)
        assertEquals(listOf(Weapon.FISTS, Weapon.BELL, Weapon.BAR), heroSpec(0).weapons)
        assertEquals(listOf(Weapon.BOOK, Weapon.FLASK, Weapon.SPELL), heroSpec(2).weapons)
    }
}
