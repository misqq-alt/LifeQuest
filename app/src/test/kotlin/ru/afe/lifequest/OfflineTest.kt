package ru.afe.lifequest

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class OfflineTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private fun at(local: String) = LocalDateTime.parse(local).atZone(zone).toInstant().toEpochMilli()
    private val fri = at("2026-03-27T19:00")
    private val task = Plan("Зал", 0, 2, fri, "A", "Ноги", RepeatRule.WORKDAYS)

    @Test fun weekdaysAndWeeklyKeepLocalHourThroughClockChange() {
        val mon = at("2026-03-30T19:00")
        assertEquals(mon, task.following(fri, zone)!!.due)
        assertEquals(mon, task.copy(repeat = RepeatRule.DAILY).following(at("2026-03-29T21:00"), zone)!!.due)
        assertEquals(at("2026-04-10T19:00"), task.copy(repeat = RepeatRule.WEEKLY)
            .following(at("2026-04-04T12:15"), zone)!!.due)
        assertEquals(at("2026-03-28T19:00"), task.copy(repeat = RepeatRule.DAILY).following(fri - 200_000, zone)!!.due)
        assertNull(task.copy(repeat = RepeatRule.ONCE).following(fri, zone))
    }

    @Test fun noDuplicateOccurrenceAndTimerResets() {
        val running = task.copy(started = fri - 3000, elapsed = 1400)
        val before = listOf(running)
        val after = before.afterCompletion(running, fri)
        val next = after.single()
        assertEquals(next, task.copy(id = next.id, due = next.due))
        assertNotEquals(running.id, next.id)
        assertTrue(next.due > fri)
        assertEquals(after, after.afterCompletion(running, fri))
        assertEquals(after, Plans.decode(Plans.encode(after)))
    }

    @Test fun timerSwitchResumeAndRestart() {
        val second = task.copy(id = "B")
        val on = listOf(task, second).switchTimer("A", fri)
        val restored = Plans.decode(Plans.encode(on))
        val swap = restored.switchTimer("B", fri + 60_000)
        assertEquals(60_000L, swap.first().elapsed)
        assertEquals(0L, swap.first().started)
        assertEquals(1, swap.count { it.started > 0 })
        val paused = swap.switchTimer("A", fri + 90_000).switchTimer("A", fri + 150_000)
        assertEquals(2, paused.first().duration())
        assertEquals(1, paused.last().duration())
        assertTrue(paused.none { it.started > 0 })
        assertEquals(0L, on.first().spent(fri - 1))
        assertEquals(1440, on.first().paused(fri + 2 * TIMER_LIMIT).duration())
    }

    @Test fun oldPlansAndInvalidPayloads() {
        assertEquals(task.copy(repeat = RepeatRule.ONCE), Plans.decode("""[["Зал",0,2,$fri,"A","Ноги"]]""").single())
        assertTrue(Plans.decodeSafe(Plans.encode(listOf(task, task))) is DecodeOutcome.Corrupted)
        assertTrue(Plans.decodeSafe(Plans.encode(listOf(task.copy(elapsed = -2)))) is DecodeOutcome.Corrupted)
        assertTrue(Journal.decodeSafe("""[["A",1,42,1000,9999]]""") is DecodeOutcome.Corrupted)
        assertTrue(Journal.decodeSafe("""[["A",1,2147483647,1000],["B",1,1,1200]]""") is DecodeOutcome.Corrupted)
    }

    @Test fun roundedZeroPenaltySurvivesEdit() {
        val old = earned("Зал",0,0,2,100L,50L)
        assertTrue(old.late)
        assertEquals(0, old.bonus)
        val restored = Journal.decode(Journal.encode(listOf(old))).single()
        val edit = recalculateEntry(restored, "Зал", 0, 2, 60, "")
        assertEquals(22, edit.points)
        assertEquals(-2, edit.bonus)
    }

    @Test fun searchKeepsIndexesAndFiltersTotals() {
        val rows = listOf(Entry("Зал",0,40,fri), Entry("Учёба",1,8,fri), Entry("Курс",2,11,fri,description="учеба дома"))
        val result = journalDays(rows, zone, " УЧЕБА ", 2).single()
        assertEquals(2, result.records.single().index)
        assertEquals(11, result.total)
        assertEquals(19, journalDays(rows, zone, "учёба").single().total)
        assertTrue(journalDays(rows, zone, "Курс", 0).isEmpty())
    }

    private val progress = Progress(List(4) { i -> Entry("День $i",i,500,fri + i * TIMER_LIMIT,60,2,1) })

    @Test fun allRelicsHaveValidSpritesAndThresholds() {
        val items = progress.treasures()
        for (relic in Relic.entries) {
            assertEquals(16, relic.rows.size)
            assertTrue(relic.rows.all { it.length == 16 })
            assertNull(Progress(emptyList()).treasures().active(relic))
            assertNotNull(items.active(relic))
            relic.thresholds.forEachIndexed { i, threshold ->
                assertEquals(i, Treasure(relic, threshold - 1).rank)
                assertEquals(i + 1, Treasure(relic, threshold).rank)
            }
        }
    }

    @Test fun relicBonusesAreSoloOnlyAndDoNotStack() {
        fun game(relic: Relic?) = soloArena(2, progress, relic)
        val base = game(null)
        val sword = game(Relic.BLADE)
        assertEquals(base.damage * 1.20f, sword.damage, .001f)
        assertEquals(base.maxHp, sword.maxHp)
        assertEquals(base.maxHp + 40, game(Relic.HEART).maxHp)
        assertEquals(base.period / 1.2f, game(Relic.GLASS).period, .001f)
        assertEquals(1, game(Relic.WARD).shields)
        assertTrue(runCatching { base.join(sword) }.isFailure)
        val wing = game(Relic.WING)
        base.start()
        wing.start()
        wing.tick(.05f, 1f, 0f)
        base.tick(.05f, 1f, 0f)
        assertTrue(wing.x > base.x)
        val crown = game(Relic.CROWN)
        crown.start()
        crown.monsters.clear()
        crown.hp = 40
        crown.monsters.add(Monster(Kind.SLIME, crown.x + 40, crown.y, 1f, 0f))
        repeat(15) { crown.tick(1f/60,0f,0f) }
        assertEquals(41, crown.hp)
    }

    @Test fun practiceIsOneBossAndNeverSetsRecordOrUnlocksBoons() {
        for (zone in Zone.entries) {
            val a = soloArena(5, progress, Relic.HEART, zone)
            assertEquals(0, a.cleared)
            a.start()
            assertEquals(zone, a.zone)
            assertEquals(zone.roster.last(), a.monsters.single().kind)
            val boss = checkNotNull(a.boss)
            a.pause()
            a.start()
            assertSame(boss, a.monsters.single())
            boss.hp = 0f
            a.tick(.01f,0f,0f)
            assertEquals(Phase.REWARD, a.phase)
            assertTrue(a.choices.isEmpty())
            assertEquals(0, a.cleared)
            a.advance(Boon.POWER)
            assertEquals(Phase.REWARD, a.phase)
        }
    }
}
