package com.qashyapp.qashy.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Who gives its records to whom when two phones pair. */
class HandoverTest {

    private fun phone(id: String, vararg group: String, fresh: Boolean = false) =
        Standing(id, group.map { Named(it, it) }, expenses = 1, budgets = 0, subscriptions = 0, fresh = fresh)

    /** What the one that called does, then what the one that answered does. */
    private fun roles(caller: Standing, answerer: Standing) =
        role(caller, answerer, calling = true) to role(answerer, caller, calling = false)

    @Test
    fun theCallerPicksWhenNeitherIsInAGroup() {
        assertEquals(Role.Choose to Role.Wait, roles(phone("a"), phone("b")))
        assertTrue(forming(phone("a"), phone("b")))
    }

    @Test
    fun aPhoneInSetupTakes() {
        assertEquals(Role.Take to Role.Give, roles(phone("a", fresh = true), phone("b")))
        assertEquals(Role.Give to Role.Take, roles(phone("a"), phone("b", fresh = true)))
        assertEquals(Role.Empty to Role.Empty, roles(phone("a", fresh = true), phone("b", fresh = true)))
    }

    @Test
    fun theGroupIsNeverAsked() {
        val member = phone("a", "a", "c")
        assertEquals(Role.Give to Role.Take, roles(member, phone("b")))
        assertEquals(Role.Take to Role.Give, roles(phone("b"), member))
        assertFalse(forming(member, phone("b")))
    }

    @Test
    fun twoGroupsDoNotMix() {
        assertEquals(Role.Together to Role.Together, roles(phone("a", "a", "b"), phone("b", "a", "b")))
        assertEquals(Role.Apart to Role.Apart, roles(phone("a", "a", "c"), phone("b", "b", "d")))
    }

    @Test
    fun aPhoneTakenOutWhileAwayJoinsAgain() {
        // It still lists the others, who carry on without it.
        val out = phone("a", "a", "b", "c")
        val kept = phone("b", "b", "c")
        assertEquals(Role.Take to Role.Give, roles(out, kept))
        assertTrue(leftBehind(out, kept))
        assertFalse(leftBehind(kept, out))
    }

    @Test
    fun aPairThatWasSplitStartsOver() {
        val out = phone("a", "a", "b")
        val kept = phone("b")
        assertEquals(Role.Choose to Role.Wait, roles(out, kept))
        assertTrue(leftBehind(out, kept))
    }

    @Test
    fun whatAPhoneSaysOfItselfComesThroughWhole() {
        val said = phone("a", "a", "b", fresh = true)
        assertEquals(said, standing(said.toJson()))
    }
}
