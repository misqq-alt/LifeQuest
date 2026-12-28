package ru.afe.lifequest

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test

class ThemeTest {
    @Test fun oldProfilesAndUnknownKeysKeepGreen() {
        assertEquals(Accent.Green, Accent.fromKey(null))
        assertEquals(Accent.Green, Accent.fromKey("unknown"))
        for (choice in Accent.entries) assertEquals(choice, Accent.fromKey(choice.key))
    }

    @Test fun eachModeHasThreeDistinctReadableButtons() {
        for (light in listOf(false, true)) {
            val palettes = Accent.entries.map { paletteFor(light, it) }
            assertEquals(3, palettes.map { it.button }.distinct().size)
            assertEquals(Color.White, paletteFor(light, Accent.White).button)
            for (p in palettes) {
                for ((a, b) in listOf(p.button to p.buttonText, p.accent to p.bg, p.accent to p.card)) {
                    val low = minOf(a.luminance(), b.luminance())
                    val high = maxOf(a.luminance(), b.luminance())
                    assertTrue("${p.choice} light=$light", (high + .05f) / (low + .05f) >= 4.5f)
                }
            }
        }
    }
}
