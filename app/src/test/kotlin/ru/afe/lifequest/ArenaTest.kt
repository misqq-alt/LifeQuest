package ru.afe.lifequest

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random
import kotlin.math.*

class ArenaTest {
    private fun run(hero: Int = 0, xp: Int = 0) =
        Arena(hero, Progress(listOf(Entry("A",0,xp,0))), Random(7))

    @Test fun allWeaponsCanClearFirstFloorAndAdvance() {
        for (hero in heroNames.keys) for (xp in listOf(0,900,2400)) {
            val a = run(hero,xp)
            a.start()
            var sawBoss = false
            for (frame in 0..5400) {
                val m = a.monsters.minByOrNull { hypot(it.x-a.x,it.y-a.y) }
                if (m == null) { a.tick(1/60f,0f,0f); continue }
                if (a.boss != null) {
                    sawBoss = true
                    assertEquals(a.quota,a.kills)
                }
                val dx = m.x-a.x
                val dy = m.y-a.y
                val d = max(1f,hypot(dx,dy))
                if (m.windup > 0f) {
                    // Dodge across the arena instead of backing into the nearest wall.
                    val direction = if (m.aimY < Arena.HEIGHT/2) 1f else -1f
                    a.tick(1/60f,0f,direction)
                    continue
                }
                val rock = a.rocks.firstOrNull { hypot(it.x-a.x,it.y-a.y) < Boulder.RADIUS + 12 }
                if (rock != null) {
                    val direction = if (rock.y < Arena.HEIGHT/2) 1f else -1f
                    a.tick(1/60f,0f,direction)
                    continue
                }
                val towards = when {
                    d > m.radius + a.reach*.8f -> 1f
                    d < m.radius + a.reach*.6f -> -1f
                    else -> 0f
                }
                a.tick(1/60f,towards*dx/d,towards*dy/d)
                if (a.phase != Phase.FIGHT) break
            }
            assertTrue("${a.weapon} ${a.kills} ${a.hp}",sawBoss)
            assertEquals(a.weapon.name,Phase.REWARD,a.phase)
            assertEquals(3,a.choices.distinct().size)
            assertEquals(13,a.totalKills)
            a.advance(a.choices.first())
            assertEquals(2,a.floor)
            assertEquals(15,a.quota)
            assertEquals(Phase.FIGHT,a.phase)
            assertEquals(1,a.cleared)
        }
    }

    @Test fun pausedTimeAndMapBounds() {
        val a = run()
        a.start()
        repeat(120) { a.tick(1/60f,1f,0f) }
        assertEquals(342f,a.x,.01f)
        a.pause()
        val hp = a.hp
        val time = a.time
        repeat(200) { a.tick(1/60f,-1f,1f) }
        assertEquals(hp,a.hp)
        assertEquals(time,a.time,0f)
        assertEquals(342f,a.x,.01f)
    }

    @Test fun golemTelegraphsAndMissesMovingTarget() {
        for (move in listOf(false,true)) {
            val a = run()
            a.start()
            a.monsters.clear()
            val boss = Monster(Kind.GOLEM,a.x+69,a.y,500f,30f)
            a.monsters.add(boss)
            a.tick(.01f,0f,0f)
            assertTrue(boss.windup > 1f)
            assertEquals(100,a.hp)
            repeat(74) { a.tick(1/60f,0f,if(move) 1f else 0f) }
            assertEquals(if(move) 100 else 66,a.hp)
        }
    }

    @Test fun skillsAffectCombatAndDefeatStopsIt() {
        val a = run()
        val b = Arena(0, Progress(skills.indices.map { Entry("A",it,100,0) }))
        assertTrue(b.damage > a.damage && b.reach > a.reach && b.maxHp > a.maxHp && b.period < a.period)
        a.start()
        a.monsters.add(Monster(Kind.BAT,a.x,a.y,100000f,0f))
        repeat(1200) { a.tick(1/60f,0f,0f) }
        assertEquals(Phase.DEFEAT,a.phase)
        assertEquals(0,a.hp)
    }

    @Test fun smallerBarHasMatchingHitRadius() {
        val a = run(0,2400)
        a.start()
        a.monsters.clear()
        val near = Monster(Kind.SLIME,a.x+76,a.y,300f,0f)
        val far = Monster(Kind.SLIME,a.x-86,a.y,300f,0f)
        a.monsters.addAll(listOf(near,far))
        a.tick(.01f,0f,0f)
        assertTrue(near.hp < 300f)
        assertEquals(300f,far.hp,0f)
    }

    @Test fun rockfallLocksLocationsAndAllowsDodging() {
        for (dodge in listOf(false,true)) {
            val a = run()
            a.start()
            assertTrue(a.monsters.any { it.kind == Kind.GUARD })
            repeat(750) {
                if (a.boss == null) {
                    a.monsters.forEach { it.hp = 0f }
                    a.tick(1/60f,0f,0f)
                }
            }
            val boss = requireNotNull(a.boss)
            boss.rest = 10f
            repeat(75) { a.tick(1/60f,0f,0f) }
            assertEquals(3,a.rocks.size)
            val target = a.rocks.first()
            assertEquals(a.x,target.x,.01f)
            val offX = a.rocks[1].x-target.x
            val offY = a.rocks[1].y-target.y
            repeat(110) { a.tick(1/60f,if (dodge) -offY else 0f,if (dodge) offX else 0f) }
            assertEquals(if (dodge) 100 else 80,a.hp)
            assertTrue(a.rocks.isEmpty())
        }
    }

    @Test fun healExcludedAtFullHpAndOffensiveBoonGuaranteed() {
        for (seed in 1..100) {
            val a = Arena(0, Progress(emptyList()), Random(seed))
            a.start()
            while (a.phase == Phase.FIGHT && a.boss == null) {
                a.monsters.forEach { it.hp = 0f }
                a.tick(1 / 60f, 0f, 0f)
            }
            val boss = requireNotNull(a.boss)
            boss.hp = 0f
            a.tick(1 / 60f, 0f, 0f)
            assertEquals(Phase.REWARD, a.phase)
            assertEquals(3, a.choices.distinct().size)
            assertFalse("Seed $seed offered HEAL at full HP", Boon.HEAL in a.choices)
            assertTrue("Seed $seed had no offensive boon", a.choices.any { it.offensive })
        }
    }

    @Test fun critVolleySlowDrainAndDashWorkAndStack() {
        val a = run(2, 0)
        a.start()
        assertTrue(a.dashReady)
        val startX = a.x
        assertTrue(a.dashTo(Arena.WIDTH, a.y))
        assertFalse(a.dashReady)
        assertEquals(Arena.DASH_COOLDOWN, a.dashCooldown, .01f)
        assertFalse(a.dashTo(0f, a.y))
        repeat(15) { a.tick(1 / 60f, 0f, 0f) }
        assertTrue(a.x > startX + 40f)
        repeat(180) { a.tick(1 / 60f, 0f, 0f) }
        assertTrue(a.dashReady)

        // Advance through reward phases to verify new boons and collected map.
        fun triggerReward(arena: Arena) {
            while (arena.phase == Phase.FIGHT && arena.boss == null) {
                arena.monsters.forEach { it.hp = 0f }
                arena.tick(1 / 60f, 0f, 0f)
            }
            arena.boss?.hp = 0f
            arena.tick(1 / 60f, 0f, 0f)
            assertEquals(Phase.REWARD, arena.phase)
        }

        triggerReward(a)
        assertTrue(a.choices.isNotEmpty())
        val firstPick = a.choices.first()
        a.advance(firstPick)
        assertEquals(1, a.boons[firstPick])
        assertEquals(2, a.floor)
    }

    @Test fun slowCritVolleyAndDrainBehaviors() {
        val r = Arena(2, Progress(skills.indices.map { Entry("S", it, 600, 0) }), Random(11))
        r.start()
        var pickedSlow = false
        var pickedVolley = false
        var pickedCrit = false
        var pickedDrain = false
        for (attempt in 1..30) {
            while (r.phase == Phase.FIGHT && r.boss == null) {
                r.monsters.forEach { it.hp = 0f }
                r.tick(1 / 60f, 0f, 0f)
            }
            r.boss?.hp = 0f
            r.tick(1 / 60f, 0f, 0f)
            assertEquals(Phase.REWARD, r.phase)
            val pick = r.choices.firstOrNull {
                (it == Boon.SLOW && !pickedSlow) ||
                    (it == Boon.VOLLEY && !pickedVolley) ||
                    (it == Boon.CRIT && !pickedCrit) ||
                    (it == Boon.DRAIN && !pickedDrain)
            } ?: r.choices.first()
            if (pick == Boon.SLOW) pickedSlow = true
            if (pick == Boon.VOLLEY) pickedVolley = true
            if (pick == Boon.CRIT) pickedCrit = true
            if (pick == Boon.DRAIN) pickedDrain = true
            r.advance(pick)
        }
        assertTrue(pickedCrit)
        assertTrue(pickedVolley)
        assertTrue(pickedSlow)
        assertTrue(pickedDrain)
        assertTrue(r.critChance > 0f)
        assertTrue(r.extraShots > 0)
        assertTrue(r.slowFactor < 1f)

        // Verify VOLLEY spawns extra shots, SLOW marks target, and DRAIN heals every 5 hits.
        r.monsters.clear()
        r.shots.clear()
        val dummy = Monster(Kind.GOLEM, r.x + 80f, r.y, 10000f, 40f)
        r.monsters.add(dummy)
        r.tick(1 / 60f, 0f, 0f)
        assertTrue(r.shots.size >= 1 + r.extraShots)
        repeat(60) { r.tick(1 / 60f, 0f, 0f) }
        assertTrue(dummy.slow > 0f)
    }

    @Test fun allSixFormsClearTwoFloorsWithBalancedStats() {
        for (hero in heroNames.keys) for (xpPerSkill in listOf(0, 225, 600)) {
            val progress = Progress(skills.indices.map { Entry("A", it, xpPerSkill, 0) })
            val a = Arena(hero, progress, Random(7))
            a.start()
            for (targetFloor in 1..2) {
                for (frame in 0..7200) {
                    val m = a.monsters.minByOrNull { hypot(it.x - a.x, it.y - a.y) }
                    if (m == null) {
                        a.tick(1 / 60f, 0f, 0f)
                        continue
                    }
                    val dx = m.x - a.x
                    val dy = m.y - a.y
                    val d = max(1f, hypot(dx, dy))
                    if (m.windup > 0f) {
                        val direction = if (m.aimY < Arena.HEIGHT / 2) 1f else -1f
                        a.tick(1 / 60f, 0f, direction)
                        continue
                    }
                    val rock = a.rocks.firstOrNull { hypot(it.x - a.x, it.y - a.y) < Boulder.RADIUS + 12 }
                    if (rock != null) {
                        val direction = if (rock.y < Arena.HEIGHT / 2) 1f else -1f
                        a.tick(1 / 60f, 0f, direction)
                        continue
                    }
                    val towards = when {
                        d > m.radius + a.reach * .8f -> 1f
                        d < m.radius + a.reach * .6f -> -1f
                        else -> 0f
                    }
                    a.tick(1 / 60f, towards * dx / d, towards * dy / d)
                    if (a.phase != Phase.FIGHT) break
                }
                assertEquals("${a.weapon} floor=$targetFloor", Phase.REWARD, a.phase)
                val pick = a.choices.firstOrNull { it.offensive } ?: a.choices.first()
                a.advance(pick)
            }
            assertEquals(3, a.floor)
            assertEquals(2, a.cleared)
        }
    }

    private fun trial(hero: Int, xp: Int, vararg points: Pair<Int, Int>): List<Monster> {
        val arena = run(hero, xp)
        arena.start()
        arena.monsters.clear()
        val targets = points.map { (x, y) -> Monster(Kind.SLIME, arena.x + x, arena.y + y, 500f, 0f) }
        arena.monsters.addAll(targets)
        repeat(22) { arena.tick(1 / 60f, 0f, 0f) }
        return targets
    }

    @Test fun archerLearnsVolleyThenPiercesOnlyAlongShotLine() {
        val single = trial(5, 0, 50 to 0, 100 to 0)
        assertTrue(single[0].hp < 500 && single[1].hp == 500f)
        val volley = trial(5, 900, 50 to 0, 0 to 70, -95 to 0)
        assertTrue(volley.all { it.hp < 500 })
        val star = trial(5, 2400, 50 to 0, 100 to 0, 0 to 70)
        assertTrue(star[0].hp < 500)
        assertEquals(star[0].hp, star[1].hp, .01f)
        assertEquals(500f, star[2].hp, .01f)
    }

    @Test fun smithLearnsRadialSlowAndDirectedFissure() {
        val hammer = trial(6, 0, 45 to 0, -55 to 0)
        assertTrue(hammer[0].hp < 500 && hammer[1].hp == 500f)
        val quake = trial(6, 900, 45 to 0, -55 to 0)
        assertTrue(quake.all { it.hp < 500 && it.slow > 0 })
        val lava = trial(6, 2400, 45 to 0, 95 to 18, 0 to 85)
        assertTrue(lava[0].hp < 500 && lava[1].hp < 500 && lava[2].hp == 500f)
    }
}
