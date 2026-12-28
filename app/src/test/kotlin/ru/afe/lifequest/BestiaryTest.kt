package ru.afe.lifequest

import org.junit.Assert.*
import org.junit.Test

class BestiaryTest {
    @Test fun allNewEnemiesHaveThreeCompleteDistinctFrames() {
        for (kind in Kind.entries.filter { it.zone != Zone.FOREST }) {
            val poses = mutableSetOf<Int>()
            for (step in -1..1) {
                val sprite = Bestiary.Sprite(kind, step)
                val pixels = sprite.draw()
                assertEquals(sprite.edge * sprite.edge, pixels.size)
                assertTrue(kind.name, pixels.count { it != 0 } > pixels.size / 6)
                assertTrue(kind.name, pixels.distinct().size >= 8)
                assertEquals(0, pixels.first())
                assertEquals(0, pixels.last())
                assertTrue(kind.name, poses.add(pixels.contentHashCode()))
            }
        }
    }
}
