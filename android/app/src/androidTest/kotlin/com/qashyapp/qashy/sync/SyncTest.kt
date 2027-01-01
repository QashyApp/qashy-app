package com.qashyapp.qashy.sync

import androidx.room3.withWriteTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.qashyapp.qashy.Sandbox
import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.db.BudgetCategory
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.DatabaseFile
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.Image
import com.qashyapp.qashy.db.Member
import com.qashyapp.qashy.db.QashyDatabase
import com.qashyapp.qashy.db.Shared
import com.qashyapp.qashy.db.Subscription
import com.qashyapp.qashy.db.Tables
import com.qashyapp.qashy.db.UNCATEGORIZED
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Phones of a group, each a real database, exchanging changes over a connection on this one. */
@RunWith(AndroidJUnit4::class)
class SyncTest {

    private val context = Sandbox(InstrumentationRegistry.getInstrumentation().targetContext)
    private val phones = mutableListOf<Phone>()

    private inner class Phone(name: String) {
        val database: QashyDatabase = DatabaseFile(context, "$name.db").open(null)
        val store = SyncStore(database, "Other")
        val id = runBlocking { store.phone() }
        val member = Member(id, name, name.toByteArray(), false)

        suspend fun expense(id: String) = database.expenses().find(id)

        /** What is left of deletions, waiting to reach the others. */
        suspend fun deletions() = database.sync().deletions().map { it.kind to it.id }
    }

    private fun phone(name: String) = Phone(name).also { phones += it }

    private suspend fun Phone.ids() = database.backup().expenses().mapTo(HashSet()) { it.id }

    /** What a restore does to the records of a phone in a group. */
    private suspend fun Phone.restores(saved: Tables) = database.withWriteTransaction {
        store.restoring(mapOf("currency" to "ILS"))
        database.backup().replace(saved)
    }

    @After
    fun cleanUp() {
        phones.forEach { it.database.close() }
        context.root.deleteRecursively()
    }

    private fun expense(id: String, name: String = "Coffee", amount: Long = 1500, category: String = "food") =
        Expense(id, category, name, null, amount, "ILS", amount, null, false, 20_000, 1, 1)

    private suspend fun Phone.starts() {
        database.categories().insert(
            listOf(Category("food", "Food", "icon:a", 0, 1, 1), Category("home", "Home", "icon:b", 1, 1, 1)),
        )
    }

    /** [joining] takes [keeper]'s records and is in its group from then on. */
    private suspend fun join(keeper: Phone, joining: Phone) {
        keeper.store.admit(keeper.member, joining.member, mapOf("currency" to "ILS"))
        val batch = keeper.store.batch(0)
        joining.store.adopt(batch, keeper.id)
        keeper.store.finishHandover(joining.id, batch.upto, joining.store.seq())
    }

    private suspend fun sync(caller: Phone, answerer: Phone) = coroutineScope {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            val answer = async(Dispatchers.IO) {
                server.accept().use { answerer.store.exchange(it.inputStream, it.outputStream, caller.id, false) }
            }
            async(Dispatchers.IO) {
                Socket(server.inetAddress, server.localPort).use {
                    caller.store.exchange(it.inputStream, it.outputStream, answerer.id, true)
                }
            }.await()
            answer.await()
        }
    }

    @Test
    fun withoutAGroupADeletionLeavesNothing() = runBlocking {
        val a = phone("a")
        a.starts()
        a.database.expenses().save(expense("e1"))
        a.database.expenses().delete("e1")
        assertEquals(emptyList<Pair<String, String>>(), a.deletions())
        assertNull(a.database.sync().change("expense", "e1"))
    }

    @Test
    fun joiningTakesTheGroupsRecords() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        a.database.images().insert(Image("i1", byteArrayOf(1, 2, 3)))
        a.database.expenses().save(expense("e1").copy(logo = "image:i1"))
        a.database.budgets().put(
            Budget("b1", 5000, "month", 1, 1),
            listOf(BudgetCategory("b1", "food")),
            emptyList(),
        )
        b.starts()
        b.database.expenses().save(expense("own"))

        join(a, b)

        assertNull(b.expense("own"))
        assertEquals("Coffee", b.expense("e1")?.name)
        assertArrayEquals(byteArrayOf(1, 2, 3), b.database.images().find("i1")?.bytes)
        assertEquals(listOf(BudgetCategory("b1", "food")), b.database.budgets().categoriesOf("b1"))
        assertEquals(setOf(a.id, b.id), b.store.members().map { it.id }.toSet())
        assertEquals("ILS", b.store.shared()["currency"])
        // It keeps being itself.
        assertEquals(b.id, b.store.phone())
    }

    /** [keeper] gives and [joining] takes, as the pairing sheet has them do. */
    private suspend fun handOver(
        keeper: Phone,
        joining: Phone,
        beforeLast: () -> Unit = {},
        take: suspend (Socket) -> Unit,
    ) = coroutineScope {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            val taking = async(Dispatchers.IO) { server.accept().use { take(it) } }
            val given = async(Dispatchers.IO) {
                Socket(server.inetAddress, server.localPort).use {
                    runCatching {
                        keeper.store.give(it.inputStream, it.outputStream, keeper.member, joining.member, emptyMap(), beforeLast)
                    }
                }
            }.await()
            taking.await()
            given
        }
    }

    @Test
    fun handingOverLeavesBothInTheGroup() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        a.database.expenses().save(expense("e1"))

        val given = handOver(a, b) { b.store.take(it.inputStream, it.outputStream, a.id) }

        given.getOrThrow()
        assertEquals("Coffee", b.expense("e1")?.name)
        assertEquals(setOf(a.id, b.id), a.store.members().map { it.id }.toSet())
        assertEquals(setOf(a.id, b.id), b.store.members().map { it.id }.toSet())
        // Each has heard from the other.
        assertEquals(listOf(b.id), a.store.peers().map { it.id })
        assertEquals(listOf(a.id), b.store.peers().map { it.id })
    }

    @Test
    fun aHandOverThatStopsBeforeTheLastFrameIsTakenBack() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()

        val given = handOver(a, b, beforeLast = { error("cancelled") }) { }

        assertTrue(given.isFailure)
        assertEquals(emptyList<String>(), a.store.members().map { it.id })
    }

    @Test
    fun aPhoneThatMayHaveTheRecordsStaysWhenItsReplyIsLost() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()

        // The other phone reads everything and hangs up without saying it has the records.
        val given = handOver(a, b) { readBatch(it.inputStream::receive) }

        assertTrue(given.exceptionOrNull() is Unconfirmed)
        assertEquals(setOf(a.id, b.id), a.store.members().map { it.id }.toSet())
        a.database.close()
        val reopened = DatabaseFile(context, "a.db").open(null)
        try {
            assertEquals(2, SyncStore(reopened, "Other").members().size)
        } finally {
            reopened.close()
        }
    }

    @Test
    fun theBuiltInCategoryMadeDuringASyncIsNotedAsThisPhonesOwn() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        join(a, b)
        // An expense of no category that arrives without the built-in category itself.
        b.database.expenses().save(expense("e1", category = UNCATEGORIZED))
        sync(a, b)

        assertNotNull(a.database.categories().find(UNCATEGORIZED))
        assertNotNull(a.database.sync().change("category", UNCATEGORIZED))
        assertEquals(UNCATEGORIZED, a.expense("e1")?.categoryId)

        // What the phone does next is still counted on from there, and gets across.
        a.database.expenses().save(expense("e2"))
        sync(a, b)
        sync(a, b)
        assertNotNull(b.expense("e2"))
        assertNotNull(b.database.categories().find(UNCATEGORIZED))
    }

    @Test
    fun aPictureGoesWithWhatShowedIt() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        a.database.images().insert(Image("i1", byteArrayOf(1)))
        a.database.expenses().save(expense("e1").copy(logo = "image:i1"))
        join(a, b)
        // Just picked on the other phone, its expense not saved yet.
        b.database.images().insert(Image("draft", byteArrayOf(2)))

        // A picture arrives for an expense the other phone has deleted.
        b.database.expenses().delete("e1")
        a.database.images().insert(Image("i2", byteArrayOf(3)))
        a.database.expenses().save(expense("e1").copy(logo = "image:i2"))
        sync(a, b)

        assertNull(a.database.images().find("i2"))
        assertNull(b.database.images().find("i2"))
        assertNotNull(b.database.images().find("draft"))
    }

    @Test
    fun changesGoBothWays() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        a.database.expenses().save(expense("e1"))
        join(a, b)

        a.database.expenses().save(expense("e1", amount = 1800))
        b.database.expenses().save(expense("e2", "Bread"))
        sync(a, b)

        assertEquals(1800L, b.expense("e1")?.amountMinor)
        assertEquals("Bread", a.expense("e2")?.name)
    }

    @Test
    fun theWholeRecordFromTheLaterEditWins() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        a.database.expenses().save(expense("e1"))
        join(a, b)

        a.database.expenses().save(expense("e1", "Renamed"))
        Thread.sleep(5)
        b.database.expenses().save(expense("e1", amount = 1800))
        sync(a, b)

        listOf(a, b).forEach {
            assertEquals("Coffee", it.expense("e1")?.name)
            assertEquals(1800L, it.expense("e1")?.amountMinor)
        }
    }

    @Test
    fun aDeletionBeatsAnEditAndThenIsForgotten() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        a.database.expenses().save(expense("e1"))
        join(a, b)

        a.database.expenses().delete("e1")
        Thread.sleep(5)
        b.database.expenses().save(expense("e1", "Edited after"))
        sync(a, b)
        sync(a, b)

        assertNull(a.expense("e1"))
        assertNull(b.expense("e1"))
        assertEquals(emptyList<Pair<String, String>>(), a.deletions())
        assertEquals(emptyList<Pair<String, String>>(), b.deletions())
    }

    @Test
    fun whatUndoBringsBackComesBackEverywhere() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        a.database.expenses().save(expense("e1"))
        join(a, b)

        a.database.expenses().delete("e1")
        sync(a, b)
        assertNull(b.expense("e1"))
        a.database.expenses().save(expense("e1"))
        sync(a, b)

        assertEquals("Coffee", a.expense("e1")?.name)
        assertEquals("Coffee", b.expense("e1")?.name)
    }

    @Test
    fun aSecondDeleteReachesAPhoneThatKnewOnlyOfTheFirst() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        val c = phone("c")
        a.starts()
        a.database.expenses().save(expense("e1"))
        join(a, b)
        join(a, c)
        sync(a, b)
        // Two delete it apart from the first, which then deletes it, brings it back and deletes it again.
        b.database.expenses().delete("e1")
        sync(b, c)
        a.database.expenses().delete("e1")
        Thread.sleep(5)
        a.database.expenses().save(expense("e1"))
        sync(a, c)
        assertNotNull(c.expense("e1"))
        a.database.expenses().delete("e1")
        sync(a, b)
        // The third has yet to hear of the second delete, so it can't be forgotten.
        sync(c, a)

        repeat(2) {
            sync(a, b)
            sync(b, c)
            sync(a, c)
        }
        listOf(a, b, c).forEach {
            assertNull(it.member.name, it.expense("e1"))
            assertEquals(it.member.name, emptyList<Pair<String, String>>(), it.deletions())
        }
    }

    @Test
    fun aBatchThatWasOvertakenBringsNothingBack() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        a.database.expenses().save(expense("e1"))
        join(a, b)
        sync(a, b)
        b.database.expenses().save(expense("e1", "Renamed"))
        val slow = b.store.batch(a.store.got(b.id))

        b.database.expenses().delete("e1")
        sync(b, a)
        a.store.apply(slow, b.id)

        assertNull(a.expense("e1"))
        // Nor does one that was only level with what is here.
        b.database.expenses().save(expense("e2"))
        val level = b.store.batch(a.store.got(b.id))
        sync(b, a)
        a.database.expenses().delete("e2")
        sync(a, b)
        a.store.apply(level, b.id)
        assertNull(a.expense("e2"))
    }

    @Test
    fun aPhoneFilledFromAnotherPairsWithIt() = runBlocking {
        val a = phone("a")
        a.starts()
        DatabaseFile(context, "b.db").open(null).run {
            sync().save(sync().state().copy(phone = a.id))
            SyncStore(this, "Other").renew()
            close()
        }
        val b = phone("b")
        assertTrue(a.id != b.id)
        handOver(a, b) { b.store.take(it.inputStream, it.outputStream, a.id) }.getOrThrow()
        assertEquals(setOf(a.id, b.id), b.store.members().map { it.id }.toSet())

        // In a group, the others know it by its id.
        b.store.renew()
        assertEquals(b.id, b.store.phone())
    }

    @Test
    fun anExpenseAddedToADeletedCategoryFollowsTheOthers() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        a.database.categories().insert(listOf(Category("fun", "Fun", "icon:c", 2, 1, 1)))
        join(a, b)

        a.database.categories().deleteAndMove("fun", "home", 2)
        b.database.expenses().save(expense("e1", category = "fun"))
        sync(a, b)
        sync(a, b)

        assertEquals("home", a.expense("e1")?.categoryId)
        assertEquals("home", b.expense("e1")?.categoryId)
    }

    @Test
    fun aRateArrivingIsNotSent() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        val waiting = expense("e1").copy(currency = "USD", amountMinor = 0, ratePending = true)
        a.database.expenses().save(waiting)
        join(a, b)
        val before = a.database.sync().change("expense", "e1")

        a.database.expenses().save(waiting.copy(amountMinor = 5500, rate = "3.6", ratePending = false, updatedAt = 9))

        assertEquals(before, a.database.sync().change("expense", "e1"))
    }

    @Test
    fun theSameChargePaidOnTwoPhonesIsOneExpense() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        val sub = Subscription("s1", "home", "Music", null, "ILS", 2000, "month", 1, 20_000, 0, false, null, null, 1, 1)
        a.database.subscriptions().save(sub)
        join(a, b)

        listOf(a, b).forEach {
            it.database.subscriptions().pay(
                expense("paid:s1:20000", "Music").copy(subscriptionId = "s1"),
                sub.copy(settled = 1, updatedAt = 2),
            )
        }
        sync(a, b)

        listOf(a, b).forEach {
            assertEquals(1, it.database.backup().counts().expenses)
            assertEquals(1, it.database.subscriptions().find("s1")?.settled)
        }
    }

    @Test
    fun aThirdPhoneHearsThroughTheSecond() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        val c = phone("c")
        a.starts()
        a.database.expenses().save(expense("e1"))
        join(a, b)
        // Through any member: here the second brings the third in.
        b.store.admit(b.member, c.member, emptyMap())
        val toC = b.store.batch(0)
        c.store.adopt(toC, b.id)
        b.store.finishHandover(c.id, toC.upto, c.store.seq())
        sync(b, a)
        assertEquals(3, a.store.members().size)

        a.database.expenses().delete("e1")
        sync(a, b)
        sync(b, c)
        assertNull(c.expense("e1"))
        // Once each has it, the mark goes.
        sync(b, c)
        sync(a, b)
        sync(a, c)
        sync(a, b)
        sync(b, c)
        listOf(a, b, c).forEach { assertEquals(it.member.name, emptyList<Pair<String, String>>(), it.deletions()) }
    }

    @Test
    fun aChangeToWhatABudgetCountsArrives() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        val budget = Budget("b1", 5000, "month", 1, 1)
        a.database.budgets().put(budget, listOf(BudgetCategory("b1", "food")), emptyList())
        join(a, b)

        b.database.budgets().insertCategories(listOf(BudgetCategory("b1", "home")))
        sync(a, b)

        assertEquals(
            setOf("food", "home"),
            a.database.budgets().categoriesOf("b1").map { it.categoryId }.toSet(),
        )
    }

    @Test
    fun aSharedSettingFollows() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        join(a, b)

        b.database.sync().save(Shared("preserveHistory", "false"))
        sync(a, b)

        assertEquals("false", a.store.shared()["preserveHistory"])
        assertEquals("ILS", a.store.shared()["currency"])
    }

    @Test
    fun aRestoreReachesTheOthers() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        a.database.expenses().save(expense("e1", "As saved"))
        join(a, b)
        val saved = Tables(
            categories = a.database.categories().all(),
            expenses = listOf(expense("e1", "As saved")),
        )
        b.database.expenses().save(expense("e1", "Renamed since"))
        b.database.expenses().save(expense("e2", "Added since"))
        sync(a, b)

        Thread.sleep(5)
        a.database.backup().replace(saved)
        sync(a, b)

        listOf(a, b).forEach {
            assertEquals("As saved", it.expense("e1")?.name)
            assertNull(it.expense("e2"))
        }
    }

    @Test
    fun aPhoneToldItIsOutOfAPairForgetsTheGroup() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        a.database.expenses().save(expense("e1"))
        join(a, b)

        a.store.remove(b.id)
        assertTrue(a.store.members().isEmpty())
        coroutineScope {
            ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
                val answer = async(Dispatchers.IO) {
                    server.accept().use { b.store.exchange(it.inputStream, it.outputStream, a.id, false) }
                }
                async(Dispatchers.IO) {
                    Socket(server.inetAddress, server.localPort).use { dismiss(it.inputStream, it.outputStream) }
                }.await()
                answer.await()
            }
        }

        assertTrue(b.store.members().isEmpty())
        assertEquals("Coffee", b.expense("e1")?.name)
    }

    @Test
    fun aPhoneTakenOutForgetsTheGroupAndKeepsItsRecords() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        val c = phone("c")
        a.starts()
        a.database.expenses().save(expense("e1"))
        join(a, b)
        join(a, c)
        sync(a, b)

        // Told of it while it is in reach.
        a.store.remove(c.id)
        sync(a, c)

        assertTrue(c.store.members().isEmpty())
        assertEquals("Coffee", c.expense("e1")?.name)
        sync(a, b)
        assertEquals(setOf(a.id, b.id), b.store.members().map { it.id }.toSet())
    }

    @Test
    fun aRestoreAlsoRemovesWhatPhonesThatWereAwayAddedBefore() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        val c = phone("c")
        a.starts()
        a.database.expenses().save(expense("kept", "In the backup"))
        join(a, b)
        join(a, c)
        sync(a, b)
        sync(a, c)
        val saved = Tables(categories = a.database.categories().all(), expenses = listOf(expense("kept", "In the backup")))
        // Both are away, and log things the restoring phone never hears of.
        b.database.expenses().save(expense("onB"))
        c.database.expenses().save(expense("onC"))
        Thread.sleep(5)
        a.restores(saved)
        Thread.sleep(5)
        // Added after the restore, by a phone yet to hear of it.
        b.database.expenses().save(expense("later"))
        sync(a, b)
        // The third only meets the second.
        sync(c, b)
        sync(a, b)

        listOf(a, b, c).forEach { assertEquals(it.member.name, setOf("kept", "later"), it.ids()) }

        // And a second restore on top of the first.
        Thread.sleep(5)
        b.restores(saved)
        sync(b, a)
        sync(a, c)
        listOf(a, b, c).forEach { assertEquals(it.member.name, setOf("kept"), it.ids()) }
    }

    @Test
    fun aHandCorrectedAmountReachesTheOtherPhone() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        val waiting = expense("e1").copy(currency = "USD", amountMinor = 3000, rate = "3", ratePending = true)
        a.database.expenses().save(waiting)
        join(a, b)

        // What the sheet saves for "the bank took 37.42": a figure with no rate, waiting for none.
        a.database.expenses().save(waiting.copy(amountMinor = 3742, rate = null, ratePending = false, updatedAt = 9))
        sync(a, b)

        assertEquals(3742L, b.expense("e1")?.amountMinor)
        assertEquals(false, b.expense("e1")?.ratePending)
    }

    @Test
    fun aPhoneThatLostItsKeyLeavesTheGroupItCanNoLongerProveItselfTo() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        a.database.expenses().save(expense("e1"))
        join(a, b)

        assertEquals(false, b.store.forgetUnlessMine(b.member.key))
        assertEquals(2, b.store.members().size)
        // As on a phone filled from a backup of the whole of another.
        assertEquals(true, b.store.forgetUnlessMine("a new key".toByteArray()))

        assertTrue(b.store.members().isEmpty())
        assertEquals("Coffee", b.expense("e1")?.name)
        assertTrue(b.store.phone() != b.id)
    }

    @Test
    fun anAdmittedMemberCutOffBeforeHandoverIsRemovedOnOpening() = runBlocking {
        val name = "ghost.db"
        val before = DatabaseFile(context, name).open(null)
        val store = SyncStore(before, "Other")
        val me = Member(store.phone(), "Phone", "a".toByteArray(), false)
        val other = Member("otherphone", "Tablet", "b".toByteArray(), false)
        before.categories().save(Category("food", "Food", "icon:a", 0, 1, 1))
        before.expenses().save(expense("e1"))
        store.admit(me, other, mapOf("currency" to "ILS"))
        assertEquals(setOf(me.id, other.id), store.members().map { it.id }.toSet())
        before.close()

        val after = DatabaseFile(context, name).open(null)
        try {
            val reopened = SyncStore(after, "Other")
            assertTrue(reopened.members().isEmpty())
            assertTrue(reopened.peers().isEmpty())
            assertTrue(reopened.shared().isEmpty())
            assertEquals("Coffee", after.expenses().find("e1")?.name)
        } finally {
            after.close()
        }
    }

    @Test
    fun aSuccessfulHandoverSurvivesOpeningTheDatabaseAgain() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        handOver(a, b) { b.store.take(it.inputStream, it.outputStream, a.id) }.getOrThrow()
        a.database.close()

        val reopened = DatabaseFile(context, "a.db").open(null)
        try {
            val store = SyncStore(reopened, "Other")
            assertEquals(setOf(a.id, b.id), store.members().map { it.id }.toSet())
            assertEquals(listOf(b.id), store.peers().map { it.id })
        } finally {
            reopened.close()
        }
    }

    @Test
    fun aMemberAlreadyPairedIsNotMarkedForRemovalByALaterPairing() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        handOver(a, b) { b.store.take(it.inputStream, it.outputStream, a.id) }.getOrThrow()

        assertFalse(a.store.admit(a.member, b.member, emptyMap()))
        assertTrue(a.store.members().any { it.id == b.id })
        assertEquals(listOf(b.id), a.store.peers().map { it.id })
    }

    @Test
    fun leavingTheGroupClearsAPendingMarker() = runBlocking {
        val a = phone("a")
        val b = phone("b")
        a.starts()
        assertTrue(a.store.admit(a.member, b.member, emptyMap()))

        a.store.leave()
        assertTrue(a.store.members().isEmpty())
        assertTrue(a.store.peers().isEmpty())
    }
}
