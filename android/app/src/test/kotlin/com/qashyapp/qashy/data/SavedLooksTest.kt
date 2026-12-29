package com.qashyapp.qashy.data

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private val settings = Settings(
    currency = "ILS",
    theme = ThemeMode.Dark,
    accent = Accent.Jade,
    look = Look(expenses = Swipes(Swipe.Off, Swipe.Edit), home = HomeLayout(hidden = setOf(HomeBlock.Due))),
)

class SavedLooksTest {
    @Test
    fun `what was saved is what is on, and putting it on leaves swipes and Home alone`() {
        val saved = settings.dress("1", "Mine")
        assertTrue(settings.wears(saved))
        val other = settings.copy(theme = ThemeMode.Light, look = settings.look.copy(corners = Corners.Sharp, subs = Swipes(Swipe.Off, Swipe.Off)))
        assertFalse(other.wears(saved))
        val back = other.wearing(saved)
        assertTrue(back.wears(saved))
        assertEquals(other.look.subs, back.look.subs)
        assertEquals(other.look.home, back.look.home)
        assertEquals(ThemeMode.Dark, back.theme)
    }

    @Test
    fun `what can't be seen doesn't tell two looks apart`() {
        val dock = settings.dress()
        // A dock has no place beside it, so its + is in the corner all the same.
        assertTrue(settings.copy(look = settings.look.copy(plus = PlusPlace.Beside)).wears(dock))
        assertTrue(settings.copy(look = settings.look.copy(clarity = Clarity.Tinted, bend = Bend.High)).wears(dock))
        assertTrue(settings.copy(look = settings.look.copy(letters = Letters.Follow, edges = Edges.Faint)).wears(dock))
        val glass = settings.copy(look = settings.look.inGlass())
        assertFalse(glass.copy(look = glass.look.copy(bend = Bend.High)).wears(glass.dress()))
        assertFalse(glass.copy(look = glass.look.copy(letters = Letters.Follow)).wears(glass.dress()))
        assertFalse(glass.copy(look = glass.look.copy(edges = Edges.Faint)).wears(glass.dress()))
    }

    @Test
    fun `a mix always shows, and changes only what a saved look keeps`() {
        val random = Random(7)
        var now = settings
        repeat(200) {
            val mix = now.mixed(random)
            assertFalse(mix.wears(now.dress()))
            assertEquals(now.look.expenses, mix.look.expenses)
            assertEquals(now.look.home, mix.look.home)
            assertEquals(now.currency, mix.currency)
            assertFalse(mix.look.bar == BarStyle.Dock && mix.look.plus == PlusPlace.Beside)
            now = mix
        }
    }
}
