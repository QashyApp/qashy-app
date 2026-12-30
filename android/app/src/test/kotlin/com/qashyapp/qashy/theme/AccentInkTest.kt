package com.qashyapp.qashy.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.qashyapp.qashy.data.Accent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccentInkTest {
    private val builtIn = Accent.entries.filter { it != Accent.Wallpaper }

    /** The real surfaces small accent words sit on, in the app and under glass. */
    private fun surfaces(colors: QashyColors, dark: Boolean, glass: Boolean): List<Color> {
        val all = mutableListOf(colors.background, colors.card.compositeOver(colors.background), colors.sheet)
        if (glass) {
            if (dark) {
                colors.tones.water.forEach { all += colors.card.compositeOver(it) }
                all += colors.card.compositeOver(colors.tones.night)
                all += colors.card.compositeOver(colors.tones.pale.copy(alpha = 0.11f).compositeOver(colors.tones.night))
                all += colors.card.compositeOver(colors.tones.dusk)
                all += colors.card.compositeOver(colors.accent.copy(alpha = 0.22f).compositeOver(colors.tones.dusk))
            } else {
                all += colors.card.compositeOver(colors.accent.copy(alpha = 0.42f).compositeOver(colors.background))
            }
        }
        return all
    }

    private fun assertReadsOnAll(words: Color, surfaces: List<Color>, label: String) {
        surfaces.forEach { surface ->
            assertTrue("$label on $surface: ${contrast(words, surface)}", contrast(words, surface) >= READABLE)
        }
    }

    @Test
    fun `light built in accents keep their plain ink`() {
        builtIn.forEach { accent ->
            for (glass in listOf(false, true)) {
                val base = ownColors(false, accent)
                val colors = if (glass) base.underGlass() else base
                assertTrue("$accent", contrast(accent.color, colors.card) < SEEN)
                assertEquals("$accent glass=$glass", colors.ink, colors.accentInk)
                assertReadsOnAll(colors.accentInk, surfaces(colors, dark = false, glass = glass), "$accent light glass=$glass")
            }
        }
    }

    @Test
    fun `dark built in accents stay accent and their words reach four and a half`() {
        builtIn.forEach { accent ->
            for (glass in listOf(false, true)) {
                val base = ownColors(true, accent)
                val colors = if (glass) base.underGlass() else base
                val words = colors.accentInk
                assertNotEquals("$accent glass=$glass", colors.ink, words)
                // Eight keep their exact color; only Blue needs a shade lighter for small words.
                if (accent != Accent.Blue) assertEquals("$accent glass=$glass", accent.color, words)
                assertReadsOnAll(words, surfaces(colors, dark = true, glass = glass), "$accent dark glass=$glass")
            }
        }
    }

    @Test
    fun `a custom accent shades its words without changing its fill or mark`() {
        // Reads 4.5 on white, but only about 4.1 on Qashy's Light page.
        val custom = Color(0xFF767676)
        for (dark in listOf(false, true)) {
            for (glass in listOf(false, true)) {
                val base = ownColors(dark, Accent.Blue).accented(custom)
                val colors = if (glass) base.underGlass() else base
                val fill = colors.accent
                val mark = colors.mark
                val words = colors.accentInk
                assertEquals(fill, colors.accent)
                assertEquals(mark, colors.mark)
                assertNotEquals("dark=$dark glass=$glass", fill, words)
                assertReadsOnAll(words, surfaces(colors, dark, glass), "custom dark=$dark glass=$glass")
            }
        }
    }

    @Test
    fun `legible shifts only as far as needed`() {
        val onWhite = legible(Color(0xFF8592FF), Color.White)
        assertTrue(contrast(onWhite, Color.White) >= READABLE)
        assertTrue(contrast(onWhite, Color.White) < READABLE + 0.5)

        val onDark = legible(Color(0xFF8592FF), Color(0xFF2E3A58))
        assertTrue(contrast(onDark, Color(0xFF2E3A58)) >= READABLE)
        assertTrue(contrast(onDark, Color(0xFF2E3A58)) < READABLE + 0.5)

        // A color that already reads is left exactly as it is.
        assertEquals(Color.White, legible(Color.White, Color.Black))
    }

    @Test
    fun `every preset color maps back to its accent`() {
        builtIn.forEach { accent ->
            assertEquals(accent, accentFor(accent.color.rgb))
        }
        // Wallpaper draws Blue's color by default, and Blue is the preset that stands for it.
        assertEquals(Accent.Blue, accentFor(Accent.Wallpaper.color.rgb))
        assertEquals(null, accentFor(0x123456))
    }
}
