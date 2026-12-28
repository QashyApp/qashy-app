package com.qashyapp.qashy.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.qashyapp.qashy.Sandbox
import com.qashyapp.qashy.db.DatabaseFile
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.Subscription
import com.qashyapp.qashy.lock.Argon2Hasher
import com.qashyapp.qashy.lock.DeviceKey
import com.qashyapp.qashy.lock.KeyVault
import com.qashyapp.qashy.lock.Locker
import com.qashyapp.qashy.logo.PickedImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Writes that must not undo or lose one another. */
@RunWith(AndroidJUnit4::class)
class LedgerTest {
    private val context = Sandbox(InstrumentationRegistry.getInstrumentation().targetContext)
    private val locker = Locker(context, DatabaseFile(context), KeyVault(Argon2Hasher()), DeviceKey("test"))
    private val ledger = Ledger(locker)

    @After
    fun cleanUp() {
        runBlocking { locker.erase() }
        context.root.deleteRecursively()
    }

    private fun expense(id: String, logo: String? = null) =
        Expense(id, "food", "Coffee", logo, 1500, "ILS", 1500, null, false, 20_000, 1, 1)

    @Test
    fun aRateArrivingLateChangesOnlyAnExpenseThatIsStillAsItWas() = runBlocking {
        val database = locker.database()
        val waiting = Expense("f", "food", "Hotel", null, 3000, "USD", 1000, "3", true, 20_000, 1, 1)

        // Deleted while the rate was on its way: it stays deleted.
        database.expenses().save(waiting)
        database.expenses().delete("f")
        ledger.fillRate(waiting, 3500, "3.5", pending = false)
        assertNull(database.expenses().find("f"))

        // Corrected by hand meanwhile: the typed figure stays.
        val corrected = waiting.copy(amountMinor = 3742, rate = null, ratePending = false)
        database.expenses().save(corrected)
        ledger.fillRate(waiting, 3500, "3.5", pending = false)
        assertEquals(corrected, database.expenses().find("f"))

        // Untouched: the rate goes in.
        database.expenses().save(waiting)
        ledger.fillRate(waiting, 3500, "3.5", pending = false)
        assertEquals(3500L, database.expenses().find("f")?.amountMinor)
    }

    @Test
    fun payingAChargeAgainKeepsTheExpenseItMadeTheFirstTime() = runBlocking {
        val database = locker.database()
        val sub = Subscription("s", "food", "Music", null, "ILS", 2000, "month", 1, 20_000, 0, false, null, null, 1, 1)
        database.subscriptions().save(sub)
        val paid = Expense("paid:s:20000", "food", "Music", null, 2000, "ILS", 2000, null, false, 20_000, 1, 1, "s")
        assertTrue(ledger.pay(paid, sub.copy(settled = 1)))
        val fixed = paid.copy(amountMinor = 2500, originalMinor = 2500, name = "Music, with a fee")
        database.expenses().save(fixed)

        // The dates were moved back, and the same charge is paid again.
        database.subscriptions().save(sub)
        assertFalse(ledger.pay(paid, sub.copy(settled = 1)))

        assertEquals(fixed, database.expenses().find(paid.id))
        assertEquals(1, database.subscriptions().find("s")?.settled)
    }

    @Test
    fun whatUndoBringsBackFollowsItsDeletedCategory() = runBlocking {
        ledger.open(listOf("Food" to "a", "Fun" to "b", "Home" to "c"))
        val ids = ledger.allCategories().associate { it.name to it.id }
        val lost = expense("e").copy(categoryId = ids.getValue("Fun"))
        ledger.save(lost)
        ledger.delete("e")
        ledger.deleteCategory(ids.getValue("Fun"), moveTo = ids.getValue("Home"))

        // Undo, and the clean-up that follows it.
        ledger.save(lost)
        ledger.clean()
        assertEquals(ids["Home"], ledger.expense("e")?.categoryId)

        // After a restart nothing says where it went, so it goes to the first.
        ledger.save(lost)
        Ledger(locker).clean()
        assertEquals(ids["Food"], ledger.expense("e")?.categoryId)
    }

    @Test
    fun deletingASubscriptionSaysWhichExpensesItPaid() = runBlocking {
        val sub = Subscription("s", "food", "Music", null, "ILS", 2000, "month", 1, 20_000, 0, false, null, null, 1, 1)
        ledger.saveSubscription(sub)
        ledger.save(expense("e").copy(subscriptionId = "s"))

        val payments = ledger.deleteSubscription("s")
        assertEquals(listOf("e"), payments)
        assertEquals("", ledger.expense("e")?.subscriptionId)

        ledger.restoreSubscription(sub, payments)
        assertEquals("s", ledger.expense("e")?.subscriptionId)
    }

    @Test
    fun aNewPictureSurvivesACleanUpAtTheSameTime() = runBlocking {
        val database = locker.database()
        coroutineScope {
            launch(Dispatchers.IO) { repeat(30) { ledger.clean() } }
            repeat(30) {
                ledger.save(expense("e$it", logo = "image:p$it"), PickedImage("image:p$it", byteArrayOf(it.toByte())))
            }
        }
        ledger.clean()
        repeat(30) { assertArrayEquals("picture $it", byteArrayOf(it.toByte()), database.images().find("p$it")?.bytes) }
    }

    @Test
    fun settingsMadeUpForLostOnesLeaveOnesThatAreThereAlone() = runBlocking {
        val settings = SettingsStore(context)
        settings.clear()
        settings.finishSetup("JPY", biometricLock = false, lockedReminders = true, lockedWidgets = true)
        assertTrue(settings.wasSetUp)
        settings.recover("ILS", biometricLock = true)
        assertEquals("JPY", settings.settings.first().currency)

        // The settings are lost, and the mark that setup had finished is not.
        settings.clear()
        assertTrue(settings.wasSetUp)
        settings.recover("EUR", biometricLock = true)
        val made = settings.settings.first()
        assertEquals("EUR", made.currency)
        assertTrue(made.setupDone && made.biometricLock)
        // Neither keeps a copy outside the password until it is chosen again.
        assertFalse(made.lockedReminders || made.lockedWidgets)

        settings.clear()
        settings.forgetSetUp()
        assertFalse(settings.wasSetUp)
    }
}
