package com.qashyapp.qashy

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.qashyapp.qashy.category.CategoriesViewModel
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.db.DatabaseFile
import com.qashyapp.qashy.db.Rate
import com.qashyapp.qashy.db.Subscription
import com.qashyapp.qashy.home.HomeViewModel
import com.qashyapp.qashy.lock.Argon2Hasher
import com.qashyapp.qashy.lock.DeviceKey
import com.qashyapp.qashy.lock.KeyVault
import com.qashyapp.qashy.lock.Locker
import com.qashyapp.qashy.rates.Published
import com.qashyapp.qashy.rates.Rates
import com.qashyapp.qashy.subs.ReminderCopy
import com.qashyapp.qashy.subs.Reminders
import com.qashyapp.qashy.subs.SubsViewModel
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** What the screens do with the records. */
@RunWith(AndroidJUnit4::class)
class ScreenModelsTest {
    private val context = Sandbox(InstrumentationRegistry.getInstrumentation().targetContext)
    private val locker = Locker(context, DatabaseFile(context), KeyVault(Argon2Hasher()), DeviceKey("test"))
    private val ledger = Ledger(locker)
    private val settings = SettingsStore(context)
    private val today = LocalDate.now()

    @After
    fun cleanUp() {
        runBlocking {
            settings.clear()
            locker.erase()
        }
        context.root.deleteRecursively()
    }

    private suspend fun categories(): Map<String, String> {
        ledger.open(listOf("Food" to "icon:restaurant", "Fun" to "icon:home"))
        return ledger.categories.first().associate { it.name to it.id }
    }

    private fun sub(category: String, currency: String = "ILS") =
        Subscription("s", category, "Music", null, currency, 1_000, "month", 1, today.toEpochDay(), 0, false, null, null, 1, 1)

    @Test
    fun aSaveThatFailsBringsTheSheetBackWithWhatWasTyped() = runBlocking {
        val food = categories().getValue("Food")
        // Reading a rate fails, which stands for any failure on the way to saving.
        val gate = CompletableDeferred<Unit>()
        val rates = Rates({
            gate.await()
            error("The disk is full")
        })
        val model = HomeViewModel(ledger, rates, settings, flowOf(true), "ILS")
        model.add()
        val draft = model.draft!!
        draft.chooseCurrency("USD")
        "12".forEach(draft::press)
        draft.name.edit { append("Lunch") }
        draft.category = food

        model.save(draft, "Food")
        assertNull(model.draft)
        gate.complete(Unit)

        withTimeout(20_000) { while (model.draft == null) kotlinx.coroutines.delay(50) }
        assertEquals(draft, model.draft)
        assertEquals(1, draft.failures)
        assertEquals("Lunch", draft.name.text.toString())
        assertEquals("12", draft.expression)
    }

    @Test
    fun anOldRateShowsAtOnceAndTodaysFollows() = runBlocking {
        val food = categories().getValue("Food")
        ledger.saveSubscription(sub(food, "USD"))
        locker.database().rates().save(Rate("USD", "ILS", today.toEpochDay() - 10, "3", settled = false))
        val rates = Rates({ locker.database().rates() }, fetch = { _, _, day -> Published(day, "4".toBigDecimal()) })
        val reminders = Reminders(context, ledger, settings, ReminderCopy(context, "test-reminders"), { false })
        val model = SubsViewModel(ledger, rates, reminders, flowOf(true), MutableStateFlow(false), "ILS")

        val shown = withTimeout(20_000) { model.state(today).take(2).toList() }

        assertEquals(listOf(3_000L), shown[0].items.map { it.home })
        assertEquals(listOf(4_000L), shown[1].items.map { it.home })
        // The widgets hear of it from here.
        assertEquals(2, ledger.rates.first().size)
    }

    @Test
    fun deletingACategoryMovesItsSubscriptionsWhereTheyWereSent() = runBlocking {
        val ids = categories()
        ledger.saveSubscription(sub(ids.getValue("Fun")))
        val model = CategoriesViewModel(ledger)
        // What has the sheet ask, though the category has no expenses.
        assertEquals(mapOf(ids.getValue("Fun") to 1), model.subscriptionCounts.first { it.isNotEmpty() })

        model.delete(ids.getValue("Fun"), moveTo = ids.getValue("Food"))

        val moved = withTimeout(20_000) { ledger.subscriptions.first { it.single().categoryId == ids.getValue("Food") } }
        assertEquals("s", moved.single().id)
    }
}
