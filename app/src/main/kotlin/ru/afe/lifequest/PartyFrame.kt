package ru.afe.lifequest

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

// A guest renders the host's world. No second simulation or platform-specific
// rounding can change who got hit, which floor opened, or which buffs were offered.
internal object PartyFrame {
    private val dummy = Monster(Kind.SLIME, 0f, 0f, 1f, 0f)

    fun encode(game: Arena, epoch: Int, hostPick: Int, guestPick: Int): ByteArray {
        val bytes = ByteArrayOutputStream(1536)
        with(DataOutputStream(bytes)) {
            writeInt(epoch)
            writeInt(hostPick)
            writeInt(guestPick)
            writeInt(game.phase.ordinal)
            writeInt(game.floor)
            writeInt(game.kills)
            writeInt(game.totalKills)
            writeFloat(game.time)
            player(game)
            player(checkNotNull(game.ally))
            writeInt(game.monsters.size)
            for (m in game.monsters) {
                writeInt(m.kind.ordinal)
                writeFloat(m.x)
                writeFloat(m.y)
                writeFloat(m.maxHp)
                writeFloat(m.hp)
                writeFloat(m.flash)
                writeFloat(m.slow)
                writeFloat(m.windup)
                writeFloat(m.rest)
                writeFloat(m.aimX)
                writeFloat(m.aimY)
            }
            writeInt(game.rocks.size)
            for (r in game.rocks) {
                writeFloat(r.x)
                writeFloat(r.y)
                writeFloat(r.remaining)
            }
            writeInt(game.effects.size)
            for (e in game.effects) {
                writeFloat(e.x)
                writeFloat(e.y)
                writeFloat(e.radius)
                writeUTF(e.text)
                writeBoolean(e.danger)
                writeBoolean(e.crit)
                writeBoolean(e.dash)
                writeBoolean(e.shattered)
                writeFloat(e.life)
            }
        }
        return bytes.toByteArray()
    }

    private fun DataOutputStream.player(a: Arena) {
        writeInt(a.hp)
        writeInt(a.maxHp)
        writeInt(a.shields)
        writeFloat(a.damage)
        writeFloat(a.reach)
        writeFloat(a.period)
        writeFloat(a.x)
        writeFloat(a.y)
        writeFloat(a.angle)
        writeBoolean(a.moving)
        writeFloat(a.walk)
        writeFloat(a.facing)
        writeFloat(a.swing)
        writeFloat(a.strikeX)
        writeFloat(a.strikeY)
        writeFloat(a.immunity)
        writeFloat(a.dashStartX)
        writeFloat(a.dashStartY)
        writeFloat(a.dashCooldown)
        writeFloat(a.dashTime)
        writeInt(a.shots.size)
        for (s in a.shots) {
            writeFloat(s.x)
            writeFloat(s.y)
            writeUTF(s.glyph)
            writeBoolean(s.isWave)
            writeFloat(s.vx)
            writeFloat(s.vy)
        }
        writeInt(a.boons.size)
        for ((key, rank) in a.boons) {
            writeInt(key.ordinal)
            writeInt(rank)
        }
        writeInt(a.choices.size)
        for (choice in a.choices) writeInt(choice.ordinal)
    }

    private fun DataInputStream.f() = readFloat().also { require(it.isFinite() && it in -1e15f..1e15f) }
    private fun DataInputStream.count(max: Int = 2048) = readInt().also { require(it in 0..max) }
    private fun DataInputStream.label() = readUTF().also { require(it.length <= 48) }

    private fun DataInputStream.player(a: Arena) {
        a.hp = count(Int.MAX_VALUE)
        a.maxHp = count(Int.MAX_VALUE).also { require(it > 0 && a.hp <= it) }
        a.shields = count(32)
        a.damage = f()
        a.reach = f()
        a.period = f().also { require(it > 0) }
        a.x = f()
        a.y = f()
        a.angle = f()
        a.moving = readBoolean()
        a.walk = f()
        a.facing = f()
        a.swing = f()
        a.strikeX = f()
        a.strikeY = f()
        a.immunity = f()
        a.dashStartX = f()
        a.dashStartY = f()
        a.dashCooldown = f()
        a.dashTime = f()
        a.shots.clear()
        repeat(count()) {
            val shot = Shot(f(), f(), dummy, label(), isWave = readBoolean())
            shot.vx = f()
            shot.vy = f()
            a.shots.add(shot)
        }
        a.collectedBoons.clear()
        repeat(count(Boon.entries.size)) {
            a.collectedBoons[Boon.entries[readInt()]] = count(10000)
        }
        a.choices = List(count(3)) { Boon.entries[readInt()] }
    }

    fun decode(bytes: ByteArray, game: Arena): IntArray = with(DataInputStream(ByteArrayInputStream(bytes))) {
        val state = intArrayOf(readInt(), readInt(), readInt())
        game.phase = Phase.entries[readInt()]
        game.floor = count(10000).also { require(it > 0) }
        game.kills = count(100000)
        game.totalKills = count(Int.MAX_VALUE)
        game.time = f()
        player(game)
        val ally = checkNotNull(game.ally)
        ally.time = game.time
        ally.phase = game.phase
        ally.floor = game.floor
        player(ally)
        game.monsters.clear()
        game.boss = null
        repeat(count()) {
            val m = Monster(Kind.entries[readInt()], f(), f(), f().also { require(it > 0) }, 0f)
            m.hp = f()
            m.flash = f()
            m.slow = f()
            m.windup = f()
            m.rest = f()
            m.aimX = f()
            m.aimY = f()
            if (m.kind.boss) game.boss = m
            game.monsters.add(m)
        }
        game.rocks.clear()
        repeat(count()) { game.rocks.add(Boulder(f(), f(), f())) }
        game.effects.clear()
        repeat(count(4096)) {
            val burst = Burst(f(), f(), f(), label(), readBoolean(), readBoolean(), readBoolean(), readBoolean())
            burst.life = f()
            game.effects.add(burst)
        }
        require(available() == 0)
        state
    }
}
