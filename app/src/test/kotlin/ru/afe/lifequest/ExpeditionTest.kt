package ru.afe.lifequest

import kotlin.math.hypot
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class ExpeditionTest {
    private val dt = 1f / 60
    private fun player(id: Int = 0) = Arena(id, Progress(emptyList()), Random(33))

    private fun clearWave(a: Arena): Monster {
        repeat(5400) {
            a.boss?.let { return it }
            a.monsters.forEach { m -> m.hp = 0f }
            a.tick(dt, 0f, 0f)
        }
        error("No boss on floor ${a.floor}")
    }

    @Test fun eachEvenFloorBringsADifferentWaveBossAndAttackPattern() {
        val a = player()
        a.start()
        val path = listOf(Zone.FOREST, Zone.FROST, Zone.FROST, Zone.VOLCANO, Zone.VOLCANO, Zone.RUINS, Zone.RUINS, Zone.GRAVE)
        for ((i, zone) in path.withIndex()) {
            assertEquals(i + 1, a.floor)
            assertEquals(zone, a.zone)
            assertEquals(zone.roster.take(3).toSet(), a.monsters.map { it.kind }.toSet())
            val boss = clearWave(a)
            assertEquals(a.quota, a.kills)
            assertEquals(zone.roster.last(), boss.kind)
            assertTrue(boss.kind.boss)
            boss.rest = 5f
            repeat(75) { a.tick(dt, 0f, 0f) }
            val count = when (zone) {
                Zone.FOREST -> 3
                Zone.FROST, Zone.VOLCANO -> 5
                Zone.RUINS -> 7
                Zone.GRAVE -> 1
                else -> error("Not in this stretch")
            }
            assertEquals(count, a.rocks.size)
            val aim = a.rocks.map { it.x to it.y }
            repeat(10) { a.tick(dt, 1f, 0f) }
            assertEquals(aim, a.rocks.map { it.x to it.y })
            boss.hp = 0f
            a.tick(dt, 0f, 0f)
            assertTrue(a.rocks.isEmpty())
            a.advance(a.choices.first())
        }
    }

    @Test fun partnersShareTheWorldButMoveShootAndDashSeparately() {
        val host = player(5)
        val guest = player(2)
        host.join(guest)
        host.start()
        assertSame(host.monsters, guest.monsters)
        assertSame(host.rocks, guest.rocks)
        assertSame(host.effects, guest.effects)
        assertNotSame(host.shots, guest.shots)
        val solo = player().apply { start() }
        assertTrue(host.quota > solo.quota)
        assertTrue(host.monsters.first().maxHp > solo.monsters.first().maxHp)
        host.monsters.clear()
        val enemy = Monster(Kind.SLIME, guest.x + 65, guest.y, 1000f, 0f)
        host.monsters.add(enemy)
        host.tick(dt, 0f, 1f, 1f, 0f)
        assertTrue(host.y > guest.y)
        assertTrue(guest.x > Arena.WIDTH / 2 + 27f)
        assertEquals(1, host.shots.size)
        assertEquals(1, guest.shots.size)
        assertTrue(guest.dash(0f, -1f))
        assertTrue(host.dashReady)
        assertFalse(guest.dashReady)
        repeat(22) { host.tick(dt, 0f, 0f) }
        assertEquals(956f, enemy.hp, .1f)
        assertTrue(guest.y < host.y - 85f)
        host.pause()
        assertEquals(Phase.PAUSE, guest.phase)
        val pos = guest.y
        host.tick(dt, 1f, 0f, 0f, 1f)
        assertEquals(pos, guest.y, .01f)
    }

    @Test fun fallenHeroWaitsAndReturnsOnNextFloorWithOwnBoon() {
        val host = player()
        val mate = player()
        host.join(mate)
        host.start()
        host.hp = 1
        host.monsters.add(Monster(Kind.SLIME, host.x, host.y, 10f, 0f))
        host.tick(dt, 0f, 0f)
        assertEquals(0, host.hp)
        assertFalse(host.dash(1f, 0f))
        assertEquals(Phase.FIGHT, host.phase)
        val boss = clearWave(host)
        assertTrue(boss.maxHp > clearWave(player().apply { start() }).maxHp)
        boss.hp = 0f
        host.tick(dt, 0f, 0f)
        assertEquals(Phase.REWARD, host.phase)
        assertEquals(Phase.REWARD, mate.phase)
        val first = host.choices.first()
        val second = mate.choices.first { it != first }
        host.advance(first, second)
        assertEquals(1, host.boonRank(first))
        assertEquals(1, mate.boonRank(second))
        assertEquals(0, mate.boonRank(first))
        assertTrue(host.hp > 0)
        assertEquals(2, host.floor)
        assertEquals(host.floor, mate.floor)
        assertEquals(6, host.monsters.size)
        assertEquals(host.phase, mate.phase)
    }

    @Test fun sharedSlamHitsBothAndEndsOnlyWithBothDown() {
        val a = player()
        val b = player()
        a.join(b)
        a.start()
        a.monsters.clear()
        val king = Monster(Kind.FROST_KING, a.x, a.y - 49, 1000f, 0f)
        a.monsters.add(king)
        a.tick(dt, 0f, 0f)
        assertTrue(king.windup > 0)
        a.hp = 3
        b.hp = 3
        repeat(75) { a.tick(dt, 0f, 0f) }
        assertEquals(0, b.hp)
        assertEquals(0, a.hp)
        assertEquals(Phase.DEFEAT, a.phase)
        assertEquals(Phase.DEFEAT, b.phase)
    }

    private fun withBoon(boon: Boon): Arena = player().apply {
        phase = Phase.REWARD
        choices = listOf(boon)
        advance(boon)
        monsters.clear()
    }

    @Test fun barrierAbsorbsFirstBlowAndStrideSpeedsUpMovement() {
        val shield = withBoon(Boon.BARRIER)
        val fast = withBoon(Boon.STRIDE)
        shield.monsters.add(Monster(Kind.BAT, shield.x, shield.y, 100f, 0f))
        shield.tick(dt, 1f, 0f)
        fast.tick(dt, 1f, 0f)
        assertEquals(shield.maxHp, shield.hp)
        assertEquals(0, shield.shields)
        assertTrue(fast.x > shield.x)
    }

    @Test fun neutralDashEscapesAndNovaStrikesAtLanding() {
        val hero = withBoon(Boon.NOVA)
        val behind = Monster(Kind.BAT, hero.x - 50f, hero.y, 500f, 0f)
        val ahead = Monster(Kind.BAT, hero.x + 150f, hero.y, 500f, 0f)
        hero.monsters.addAll(listOf(behind, ahead))
        val from = hero.x
        assertTrue(hero.dash(0f, 0f))
        assertFalse(hero.dash(0f, 1f))
        repeat(12) { hero.tick(dt, 0f, 0f) }
        assertEquals(Arena.DASH_SPEED * Arena.DASH_DURATION, hero.x - from, .01f)
        assertTrue(hypot(ahead.x - hero.x, ahead.y - hero.y) < 80f)
        assertTrue(ahead.hp < 500)
        assertTrue(hero.effects.any { it.dash && it.radius > 50f })
    }

    @Test fun hunterOnlyEnhancesBossDamage() {
        fun strike(kind: Kind): Float {
            val a = withBoon(Boon.HUNTER)
            val enemy = Monster(kind, a.x + 55f, a.y, 100f, 0f)
            a.monsters.add(enemy)
            a.tick(dt, 0f, 0f)
            return 100 - enemy.hp
        }
        assertEquals(20f, strike(Kind.WOLF), .01f)
        assertEquals(26f, strike(Kind.FROST_KING), .01f)
    }
}
