package ru.afe.lifequest

import java.net.InetAddress
import java.net.ServerSocket
import org.junit.Assert.*
import org.junit.Test

class PartyTest {
    private val hostCard = PlayerCard("A0B1C2D3", "Майя", 5, listOf(610, 700, 600, 510))
    private val guestCard = PlayerCard("FE401239", "Дым", 6, listOf(200, 320, 90, 310))
    private val loopback = InetAddress.getByName("127.0.0.1")

    private fun world() = Arena(hostCard.hero, hostCard.progress).apply {
        join(Arena(guestCard.hero, guestCard.progress))
    }

    @Test fun framesRoundTripBothPlayersAndReplaceTransientState() {
        val original = world()
        original.start()
        val guest = checkNotNull(original.ally)
        original.floor = 4
        original.collectedBoons[Boon.STRIDE] = 2
        guest.collectedBoons[Boon.BARRIER] = 1
        guest.shields = 1
        original.monsters.clear()
        val dragon = Monster(Kind.DRAGON, 130f, 260f, 900f, 0f)
        dragon.aimX = 155f
        dragon.aimY = 250f
        dragon.windup = .8f
        original.monsters.add(dragon)
        original.boss = dragon
        original.rocks.add(Boulder(112f, 116f, .8f))
        original.effects.add(Burst(50f, 80f, 16f, "−10", danger = true))
        original.shots.add(Shot(25f, 24f, dragon, "Σ").apply { vx = .4f })
        guest.shots.add(Shot(150f, 90f, dragon, "", isWave = true))
        assertTrue(guest.dash(-1f, 0f))
        val encoded = PartyFrame.encode(original, 3, -1, -1)
        val client = world()
        val state = PartyFrame.decode(encoded, client)
        assertArrayEquals(intArrayOf(3, -1, -1), state)
        assertArrayEquals(encoded, PartyFrame.encode(client, 3, -1, -1))
        val remote = checkNotNull(client.ally)
        assertSame(client.monsters, remote.monsters)
        assertSame(client.monsters.single(), client.boss)
        assertEquals(Zone.VOLCANO, client.zone)
        assertEquals(1, remote.shields)
        assertEquals(1, remote.boonRank(Boon.BARRIER))
        assertEquals(2, client.boonRank(Boon.STRIDE))
        assertTrue(remote.shots.single().isWave)
        assertEquals("Σ", client.shots.single().glyph)
        val reset = PartyFrame.encode(world(), 4, 0, -1)
        assertArrayEquals(intArrayOf(4, 0, -1), PartyFrame.decode(reset, client))
        assertNull(client.boss)
        assertTrue(client.monsters.isEmpty() && client.rocks.isEmpty() && client.effects.isEmpty())
        assertTrue(client.shots.isEmpty() && remote.shots.isEmpty())
        assertEquals(0, remote.shields)
        assertTrue(client.boons.isEmpty() && remote.boons.isEmpty())
    }

    // Poll the real asynchronous transport, with a bound even if a peer never sends.
    private fun awaitState(label: String, ready: () -> Boolean) {
        val deadline = System.nanoTime() + 5_000_000_000L
        while (!ready()) {
            if (System.nanoTime() > deadline) fail("Timed out: $label")
            Thread.sleep(6)
        }
    }

    private fun withRoom(run: (PartyLink, Int) -> Unit) {
        val port = ServerSocket(0, 1, loopback).use { it.localPort }
        PartyLink(hostCard, port = port).use { host ->
            host.start()
            awaitState("server") { host.status.value.listening || host.status.value.error != null }
            assertNull(host.status.value.error)
            run(host, port)
        }
    }

    @Test fun wrongCodeLeavesRoomAvailableForFriend() = withRoom { host, port ->
        val wrongCode = if (host.pin == "321987") "123987" else "321987"
        PartyLink(guestCard, loopback, wrongCode, port = port).use { wrong ->
            wrong.start()
            awaitState("rejected") { wrong.status.value.error != null }
            assertNull(host.status.value.peer)
            assertTrue(host.status.value.listening)
        }
        PartyLink(guestCard, loopback, host.pin, hostCard.id, port).use { guest ->
            guest.start()
            awaitState("friends") { host.status.value.peer == guestCard && guest.status.value.peer == hostCard }
        }
        awaitState("disconnect") { host.status.value.error != null }
    }

    @Test fun loopbackPlayersCoordinateStartMovementDashPauseAndRewards() = withRoom { server, port ->
        PartyLink(guestCard, loopback, server.pin, hostCard.id, port).use { client ->
            client.start()
            awaitState("handshake") { server.status.value.peer == guestCard && client.status.value.peer == hostCard }
            val host = Duo(server, checkNotNull(server.status.value.peer))
            val guest = Duo(client, checkNotNull(client.status.value.peer))
            var stick = 0f
            fun until(label: String, condition: () -> Boolean) = awaitState(label) {
                assertNull(server.status.value.error)
                assertNull(client.status.value.error)
                host.update(1f / 60, 0f, 0f)
                guest.update(1f / 60, stick, 0f)
                condition()
            }
            host.action(0)
            until("host ready") { guest.remotePick == 0 }
            assertEquals(Phase.READY, guest.game.phase)
            guest.action(0)
            until("team ready") { guest.game.phase == Phase.FIGHT }
            val partner = checkNotNull(host.game.ally)
            val avatar = checkNotNull(guest.game.ally)
            assertEquals(guestCard.hero, avatar.hero)
            assertEquals(hostCard.hero, guest.game.hero)
            assertTrue(guest.game.quota > 12)
            val startX = partner.x
            stick = 1f
            until("guest move") { avatar.x > startX + 8f && partner.x > startX + 8f }
            stick = 0f
            val startY = partner.y
            guest.action(Duo.DASH, 0f, -1f)
            until("guest dash") { avatar.y < startY - 30f && partner.y < startY - 30f }
            assertTrue(host.game.dashReady && !partner.dashReady)
            guest.action(Duo.PAUSE)
            until("pause") { guest.game.phase == Phase.PAUSE }
            assertEquals(Phase.PAUSE, host.game.phase)
            host.action(0)
            guest.action(0)
            until("resume") { guest.game.phase == Phase.FIGHT }

            // Fast-forward the wave on the host. The guest only gets normal frames.
            host.game.monsters.clear()
            host.game.kills = host.game.quota
            until("boss") { guest.game.boss != null }
            checkNotNull(host.game.boss).hp = 0f
            until("rewards") { guest.game.phase == Phase.REWARD }
            val first = host.game.choices.first()
            val second = avatar.choices.last()
            guest.action(2)
            until("guest pick") { host.remotePick == 2 }
            assertEquals(Phase.REWARD, host.game.phase)
            host.action(0)
            until("next floor") { guest.game.floor == 2 }
            assertEquals(Phase.FIGHT, guest.game.phase)
            assertEquals(Zone.FROST, guest.game.zone)
            assertEquals(1, guest.game.boonRank(first))
            assertEquals(1, avatar.boonRank(second))
            assertEquals(host.game.boons, guest.game.boons)
            assertEquals(partner.boons, avatar.boons)
        }
    }
}
