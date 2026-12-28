package ru.afe.lifequest

import java.nio.ByteBuffer
import kotlin.math.min

/** All game state changes happen on the frame thread. The socket only moves bytes. */
internal class Duo(val link: PartyLink, val peer: PlayerCard) {
    private val hostCard = if (link.guest) peer else link.self
    private val guestCard = if (link.guest) link.self else peer
    private fun world() = Arena(hostCard.hero, hostCard.progress).apply {
        join(Arena(guestCard.hero, guestCard.progress))
    }

    var game = world()
        private set
    private var epoch = 0
    private var hostPick = -1
    private var guestPick = -1
    val localPick get() = if (link.guest) guestPick else hostPick
    val remotePick get() = if (link.guest) hostPick else guestPick
    private var remoteX = 0f
    private var remoteY = 0f
    private var elapsed = 0f
    private var silence = 0f

    companion object {
        const val MOVE = -1
        const val PAUSE = -2
        const val DASH = -3
    }

    fun action(value: Int, x: Float = 0f, y: Float = 0f) {
        if (link.guest) {
            link.send(ByteBuffer.allocate(16).putInt(epoch).putInt(value).putFloat(x).putFloat(y).array())
        } else {
            applyAction(value, x, y, false)
            publish()
        }
    }

    private fun publish() {
        link.send(PartyFrame.encode(game, epoch, hostPick, guestPick))
        elapsed = 0f
    }

    private fun changedPhase() {
        epoch++
        hostPick = -1
        guestPick = -1
        remoteX = 0f
        remoteY = 0f
        silence = 0f
    }

    private fun applyAction(value: Int, x: Float, y: Float, guest: Boolean) {
        val player = if (guest) checkNotNull(game.ally) else game
        if (game.phase == Phase.FIGHT) {
            when (value) {
                MOVE -> { remoteX = x; remoteY = y }
                DASH -> player.dash(x, y)
                PAUSE -> {
                    game.pause()
                    changedPhase()
                }
            }
            return
        }
        if (value == PAUSE) {
            if (guest) guestPick = -1 else hostPick = -1
            return
        }
        if (game.phase == Phase.REWARD) {
            if (value !in player.choices.indices) return
        } else if (value != 0) return
        if (guest) guestPick = value else hostPick = value
        if (guestPick < 0 || hostPick < 0) return
        when (game.phase) {
            Phase.REWARD -> game.advance(game.choices[hostPick], checkNotNull(game.ally).choices[guestPick])
            Phase.DEFEAT -> game = world().apply { start() }
            else -> game.start()
        }
        changedPhase()
    }

    fun update(dt: Float, dx: Float, dy: Float): Boolean {
        elapsed += dt
        silence += dt
        if (link.guest) {
            val packet = link.receive()
            if (packet != null) {
                val state = PartyFrame.decode(packet, game)
                epoch = state[0]
                hostPick = state[1]
                guestPick = state[2]
                silence = 0f
            }
            if (elapsed >= .03f && game.phase == Phase.FIGHT) {
                action(MOVE, dx, dy)
                elapsed = 0f
            }
            return packet != null
        }
        var refresh = false
        while (true) {
            val packet = link.receive() ?: break
            val b = ByteBuffer.wrap(packet)
            if (b.int != epoch) continue // never replay a late dash or a stale vote after a transition
            val command = b.int
            val x = b.float
            val y = b.float
            require(x in -1.01f..1.01f && y in -1.01f..1.01f)
            silence = 0f
            applyAction(command, x, y, true)
            if (command != MOVE) refresh = true
        }
        if (game.phase == Phase.FIGHT) {
            if (silence > 2f) game.pause()
            var delta = dt
            while (delta > 0 && game.phase == Phase.FIGHT) {
                val step = min(delta, 1f / 60f)
                game.tick(step, dx, dy, remoteX, remoteY)
                delta -= step
            }
            if (game.phase != Phase.FIGHT) {
                changedPhase()
                refresh = true
            }
        }
        if (refresh || elapsed >= (if (game.phase == Phase.FIGHT) .03f else .45f)) publish()
        return refresh || game.phase == Phase.FIGHT
    }
}
