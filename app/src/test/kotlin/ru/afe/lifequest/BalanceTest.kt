package ru.afe.lifequest

import kotlin.math.*
import kotlin.random.Random
import org.junit.Test
import org.junit.Assert.*

class BalanceTest {
    // Reproducible runs: no dash, first available ultimate, always elite, prioritise damage.
    private fun simulate(id:Int, seed:Int, motion:Boolean):Int {
        val p=Progress(listOf(1600,900,1100,600).mapIndexed { i,xp -> Entry("test",i,xp,0) })
        val a=Arena(id,p,Random(seed),Treasure(Relic.BLADE,1600),path=Expedition(Journey(),seed))
        a.start()
        val order=listOf(Boon.VOLLEY,Boon.POWER,Boon.HASTE,Boon.CRIT,Boon.DRAIN,Boon.BARRIER,Boon.HEART)
        while(a.floor<=20) {
            var frames=0
            while(a.phase==Phase.FIGHT && frames++<5400) {
                val theta=a.time*.82f
                val dx=if(motion) ((180+118*cos(theta)-a.x)/16).coerceIn(-1f,1f) else 0f
                val dy=if(motion) ((300+175*sin(theta)-a.y)/16).coerceIn(-1f,1f) else 0f
                a.ultimate()
                a.tick(1/30f,dx,dy)
            }
            if(a.phase!=Phase.REWARD)break
            val boon=order.firstOrNull { it in a.choices } ?: a.choices.first()
            assertTrue(a.travel(boon,Road.ELITE))
        }
        return a.cleared
    }

    @Test fun stationaryBuildsCannotFarmAndRunningInCirclesDoesNotClearEveryFloor() {
        for(id in heroNames.keys) for(mobile in listOf(false,true)) {
            val result=(1..5).map { simulate(id,it,mobile) }
            println("RUN hero=$id moving=$mobile floors=$result")
            if (!mobile) assertTrue("Idle hero $id: $result", result.all { it < 9 })
            else assertTrue("Circling hero $id: $result", result.count { it == 20 } < 4)
        }
    }
    @Test fun lateBonusesAreAdditiveAndShieldsDoNotStackWithoutLimit() {
        val a=soloArena(0,Progress(emptyList()),null)
        val power=a.damage
        val period=a.period
        repeat(10) {
            a.applyBoon(Boon.POWER)
            a.applyBoon(Boon.HASTE)
            a.equip(Loot.SUN)
            a.equip(Loot.PEARL)
        }
        assertEquals(3,a.shields)
        assertEquals(power*(1+10*.57f),a.damage,.01f)
        assertEquals(period/2.8f,a.period,.01f)
        a.equip(Loot.BLOOD)
        a.equip(Loot.BLOOD)
        assertEquals(25,a.maxHp)
        assertTrue(a.damage < power*15)
    }

    @Test fun summonedUnitsAndFreezeDoNotRefillTheUltimate() {
        val a=soloArena(2,Progress(listOf(Entry("T",1,2400,0))),null,Zone.FROST)
        a.start()
        assertTrue(a.ultimate())
        val p=checkNotNull(a.path)
        a.hit(checkNotNull(a.boss),180f)
        val mob=Monster(Kind.SLIME,1f,1f,20f,0f)
        a.onKill(mob)
        assertEquals(0,p.charge)
        p.ultimate=0f
        val coins=p.coins
        mob.summoned=true
        a.onKill(mob)
        assertEquals(coins,p.coins)
        assertEquals(0,p.charge)
        mob.summoned=false
        a.onKill(mob)
        assertEquals(6,p.charge)
    }

    @Test fun drainHasOneCooldownPerHero() {
        val a=soloArena(0,Progress(emptyList()),null)
        a.applyBoon(Boon.DRAIN)
        a.hp=10
        fun kill() = a.hit(Monster(Kind.SLIME,1f,1f,1f,0f),20f)
        repeat(100) {kill()}
        assertEquals(12,a.hp)
        a.time=2.1f
        kill()
        assertEquals(14,a.hp)
    }

    @Test fun interceptWarnsThenLocksBeforePlayerChangesDirection() {
        val a=Arena(5,Progress(emptyList()),Random(19))
        a.floor=6
        a.start()
        a.monsters.clear()
        a.monsters.add(Monster(Kind.SLIME,20f,20f,50000f,0f))
        repeat(93){a.tick(1/30f,0f,0f)}
        repeat(5){a.tick(1/30f,1f,0f)}
        val targets=a.rocks.map {it.x to it.y}
        assertEquals(3,targets.size)
        assertTrue(a.rocks.all {it.remaining>.7f && it.x > a.x})
        repeat(10){a.tick(1/30f,-1f,0f)}
        assertEquals(targets,a.rocks.map {it.x to it.y})
    }
}
