package ru.afe.lifequest

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import org.json.JSONObject
import kotlin.random.Random

class WorldTest {
    private val today=LocalDate.of(2026,12,23)
    private val world=Journey().toggle(Goods.RONIN,100).toggle(Goods.FOX,100)
    private fun activity(day:LocalDate=today,skill:Int=0,points:Int=20) =
        Entry("Запись",skill,points,day.atTime(22,45).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),60,1,4)
    private val progress=Progress(List(4) { activity(skill=it,points=625) })

    @Test fun historyPaysOnceAndChallengesUsePreviousFortnight() {
        val p=Progress(listOf(activity(today.minusDays(1),2),activity(skill=2),activity(skill=2),activity()))
        val ledger=Ledger(p,today)
        assertEquals("Выносливость",ledger.daily(today).first().name)
        assertEquals(4,ledger.challenge)
        assertEquals(12,ledger.balance(Journey()))
        assertEquals(12,Ledger(p,today.plusDays(10)).balance(Journey()))
        val rich=Ledger(progress,today)
        assertEquals(250+4+8,rich.balance(Journey()))
        assertEquals(8,rich.weekly().filter { it.reached }.size*8)
        assertEquals(0,ledger.balance(world))
        assertTrue(world.unlocked(7))
        assertFalse(world.unlocked(8))
    }
    @Test fun purchasesAndPetSlotCannotDoubleSpend() {
        assertEquals(world,world.toggle(Goods.OWL,1))
        val owl=world.toggle(Goods.OWL,50)
        assertFalse(Goods.FOX in owl.worn)
        assertTrue(Goods.OWL in owl.worn)
        val back=owl.toggle(Goods.FOX,0)
        assertEquals(owl.spent,back.spent)
        assertFalse(Goods.OWL in back.worn)
        assertTrue(Goods.FOX in back.worn)
        assertEquals(back,Journey.decode(back.encode()))
    }
    @Test fun awardsSurviveLogEditsAndGoalCompletionIsFinal() {
        val ledger=Ledger(Progress(List(30) { activity(today.minusDays(it.toLong())) }),today)
        val j=world.copy(badges=ledger.available(world),title=0)
        assertEquals(setOf(0,2,4),j.badges)
        assertEquals("Несокрушимый",Ledger(Progress(emptyList()),today).honor(j))
        val goal=Goal("Учёба",listOf("Один","Два")).change(1).change(0)
        assertTrue(goal.complete)
        assertEquals(goal,goal.change(1))
        assertEquals(10,Expedition(world.copy(goals=listOf(goal))).charge)
    }
    @Test fun everyNewBossWorksInPracticeWithEveryHero() {
        for(hero in heroNames.keys) for(zone in Zone.entries.drop(4)) {
            val game=soloArena(hero,progress,null,zone)
            game.start()
            val boss=checkNotNull(game.boss)
            boss.rest=6f
            game.tick(.01f,0f,0f)
            assertTrue(game.ultimate())
            assertFalse(game.ultimate())
            game.pause()
            val before=game.path!!.ultimate
            game.tick(.1f,0f,0f)
            assertEquals(before,game.path.ultimate,0f)
            game.start()
            repeat(360) { game.tick(1/60f,0f,0f) }
            assertEquals(0,game.cleared)
            assertTrue(game.x in 18f..342f)
        }
    }

    @Test fun mageFreezesAllHazards() {
        val g=soloArena(2,progress,null,Zone.FROST)
        g.start()
        val boss=checkNotNull(g.boss)
        val x=boss.x
        g.rocks.add(Boulder(g.x,g.y,.1f))
        assertTrue(g.ultimate())
        repeat(30) { g.tick(1/60f,0f,0f) }
        assertEquals(x,boss.x,0f)
        assertEquals(1,g.rocks.size)
        assertEquals(g.maxHp,g.hp)
    }

    @Test fun threeEventKindsAreGuaranteedAndUnpaidShopIsRejected() {
        for(seed in 1..20) assertEquals(setOf(Road.ALTAR,Road.SHOP,Road.CHEST),(1..3).map { fork(seed,it).site }.toSet())
        val seed = (1..100).first { fork(it,1).site==Road.SHOP }
        val g=Arena(7,progress,path=Expedition(world,seed))
        g.phase=Phase.REWARD; g.choices=listOf(Boon.POWER,Boon.REACH,Boon.HEART)
        val item=fork(seed,1).goods.first()
        assertFalse(g.travel(Boon.HEART,Road.SHOP,item))
        assertEquals(1,g.floor)
        g.path!!.coins=item.price
        assertTrue(g.travel(Boon.POWER,Road.SHOP,item))
        assertEquals(0,g.path.coins)
        assertEquals(listOf(item),g.path.loot)
        assertFalse(g.travel(Boon.POWER,Road.SHOP,item))
        assertEquals(2,g.floor)
    }

    @Test fun pactAndEvolutionApplyOnce() {
        val seed=(1..100).first { fork(it,1).site==Road.ALTAR }
        val g=Arena(0,progress,path=Expedition(world,seed))
        val hp=g.maxHp
        val power=g.damage
        g.phase=Phase.REWARD;g.choices=listOf(Boon.POWER)
        assertTrue(g.travel(Boon.POWER,Road.ALTAR,Loot.BLOOD))
        assertEquals(hp/2,g.maxHp)
        assertEquals(power*2.5f,g.damage,.01f)
        assertFalse(g.evolved)
        g.phase=Phase.REWARD;g.choices=listOf(Boon.REACH)
        assertTrue(g.travel(Boon.REACH,Road.ELITE))
        assertTrue(g.evolved)
        assertEquals("Огненный молот титана",g.weaponName)
        assertTrue(g.monsters.any { it.elite!=null })
    }

    @Test fun campaignReplayAndBackupPreserveBuild() {
        val g=Arena(7,progress,Random(432),Treasure(Relic.BLADE,625),path=Expedition(world,87))
        g.start()
        for(i in 1..18) {
            g.immunity=10000f
            for(frame in 0..3500) {
                g.monsters.forEach { it.hp=0f }
                g.tick(1/60f,0f,0f)
                if (g.phase!=Phase.FIGHT) break
            }
            assertEquals(Phase.REWARD,g.phase)
            assertEquals(i,g.floor)
            val raw=g.checkpoint()
            val restored=checkNotNull(restoreRun(raw,world))
            assertEquals(g.damage,restored.damage,.01f)
            assertEquals(g.choices,restored.choices)
            assertEquals(g.hero,restored.hero)
            assertEquals(g.floor,restored.floor)
            assertEquals(g.maxHp,restored.maxHp)
            assertEquals(g.path!!.coins,restored.path!!.coins)
            assertEquals(g.boons,restored.boons)
            assertEquals(g.path.loot,restored.path.loot)
            assertEquals(g.treasure,restored.treasure)
            val snap=ProfileSnapshot(true,"Тест",7,i,true,false,Accent.Red,true,emptyMap(),emptyList(),progress.entries,42,
                journey=world,checkpoint=raw)
            val out=ProfileBackup.encode(snap)
            val result=ProfileBackup.parse(out) as BackupValidation.Valid
            assertEquals(snap,result.snapshot)
            assertNull(restoreRun(JSONObject(raw).put("floor",-1).toString(),world))
            val boon=g.choices.first()
            if (i%3==0) assertTrue(g.travel(boon,Road.ELITE))
            else {
                val site=fork(g.path.seed,i)
                assertTrue(g.travel(boon,site.site,site.goods.last()))
            }
        }
    }

    @Test fun specialElitesSplitWithoutQuotaAndMarkBombs() {
        val g=soloArena(5,progress,null)
        g.start()
        val m=g.monsters.first()
        m.hp=0f;m.elite=Elite.SPLIT
        g.tick(.01f,0f,0f)
        assertEquals(2,g.monsters.count { it.summoned })
        for(other in g.monsters.filter { it.summoned }) { other.elite=Elite.BOMB;other.hp=0f }
        g.tick(.01f,0f,0f)
        assertEquals(1,g.kills)
        assertEquals(2,g.rocks.size)
    }
    @Test fun audioHasBoundedSignalAndLoopBoundary() {
        for (samples in listOf(Score.loop,Score.strike,Score.crash)) {
            assertTrue(samples.max()>0 && samples.max()<16000)
            assertTrue(samples.min()<0 && samples.min()>-16000)
        }
        assertEquals(0,Score.loop.first().toInt())
        assertTrue(kotlin.math.abs(Score.loop.last().toInt())<100)
    }
}
