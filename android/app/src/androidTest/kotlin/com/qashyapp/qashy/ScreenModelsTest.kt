package com.qashyapp.qashy

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.qashyapp.qashy.category.CategoriesViewModel
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.db.DatabaseFile
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.Rate
import com.qashyapp.qashy.db.Subscription
import com.qashyapp.qashy.home.HomeViewModel
import com.qashyapp.qashy.lock.Argon2Hasher
import com.qashyapp.qashy.lock.DeviceKey
import com.qashyapp.qashy.lock.KeyVault
import com.qashyapp.qashy.lock.Locker
import com.qashyapp.qashy.rates.Published
import com.qashyapp.qashy.rates.Rates
import com.qashyapp.qashy.rates.fillPending
import com.qashyapp.qashy.subs.ReminderCopy
import com.qashyapp.qashy.subs.Reminders
import com.qashyapp.qashy.subs.SubsViewModel
import com.qashyapp.qashy.subs.due
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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

    private fun subs(rates: Rates) = SubsViewModel(
        ledger,
        rates,
        Reminders(context, ledger, settings, ReminderCopy(context, "test-reminders"), { false }),
        flowOf(true),
        MutableStateFlow(false),
        "ILS",
    )

    private val stored = Rates({ locker.database().rates() }, fetch = { _, _, _ -> null })

    private suspend fun expenses() = ledger.expenses(0, today.toEpochDay() + 1).first()

    /** The view models work on the main thread, a step at a time. */
    private suspend fun until(done: suspend () -> Boolean) = withTimeout(20_000) { while (!done()) delay(20) }

    private fun onMain(work: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(work)

    @Test
    fun aSecondTapDoesNotPayTheNextChargeToo() = runBlocking {
        val sub = sub(categories().getValue("Food"))
        ledger.saveSubscription(sub)
        val model = subs(stored)

        onMain { model.pay(sub, "Music") }
        until { model.notices.current != null }
        // Drawn again by now, the button is about the charge after it.
        onMain { model.pay(sub.copy(settled = 1), "Music") }
        delay(300)
        assertEquals(1, expenses().size)
        assertEquals(1, ledger.allSubscriptions().single().settled)

        onMain { model.notices.undo() }
        until { expenses().isEmpty() }
        assertEquals(0, ledger.allSubscriptions().single().settled)

        // Paid anew right after Undo, and once more when it can't be the same tap.
        onMain { model.pay(sub, "Music") }
        until { expenses().size == 1 }
        delay(1_000)
        onMain { model.pay(sub.copy(settled = 1), "Music") }
        until { ledger.allSubscriptions().single().settled == 2 }
    }

    @Test
    fun editingWhatWasJustChangedTakesItsUndoAway() = runBlocking {
        val sub = sub(categories().getValue("Food"))
        ledger.saveSubscription(sub)
        val home = HomeViewModel(ledger, stored, settings, flowOf(true), "ILS")
        val model = subs(stored)

        // Paid from Home, whose line says so.
        onMain { model.pay(sub, "Music", into = home.notices) }
        until { home.notices.current != null }
        onMain {
            model.edit(sub.copy(settled = 1))
            model.save(model.draft!!)
        }
        until { home.notices.current == null }

        // Paid from Subs, and then the expense it made is edited on Home.
        delay(1_000)
        onMain { model.pay(sub.copy(settled = 1), "Music") }
        until { model.notices.current != null }
        val paid = expenses().maxBy { it.createdAt }
        onMain {
            home.edit(paid)
            home.save(home.draft!!, "Food")
        }
        until { model.notices.current == null }

        // One about something else stays.
        onMain { home.delete(expenses(paid.id), "Music") }
        until { home.notices.current != null }
        onMain {
            home.edit(paid)
            home.draft!!.press('5')
            home.save(home.draft!!, "Food")
        }
        until { ledger.expense(paid.id)?.originalMinor != paid.originalMinor }
        delay(300)
        assertNotNull(home.notices.current?.undo)
    }

    private fun expenses(besides: String) = runBlocking { expenses().first { it.id != besides } }

    @Test
    fun expensesOfOneDayShareOneRequest() = runBlocking {
        val food = categories().getValue("Food")
        fun waiting(id: String, day: Long) =
            Expense(id, food, "", null, 0, "USD", 1_000, null, true, day, 1, 1)
        listOf("a", "b", "c").forEach { ledger.save(waiting(it, today.toEpochDay())) }
        ledger.save(waiting("d", today.toEpochDay() - 20))
        val asked = mutableListOf<LocalDate>()
        val rates = Rates(
            { locker.database().rates() },
            fetch = { _, _, day ->
                asked += day
                Published(day, "3.5".toBigDecimal())
            },
        )

        rates.fillPending(ledger, "ILS")

        assertEquals(setOf(today, today.minusDays(20)), asked.toSet())
        assertEquals(2, asked.size)
        assertEquals(listOf(3_500L, 3_500L, 3_500L, 3_500L), expenses().map { it.amountMinor })
        assertEquals(emptyList<Expense>(), ledger.pendingExpenses())
    }

    @Test
    fun aRateThatDidNotComeIsAskedForOnTheNextVisit() = runBlocking {
        ledger.saveSubscription(sub(categories().getValue("Food"), "USD"))
        var online = false
        val model = subs(
            Rates({ locker.database().rates() }, fetch = { _, _, day -> if (online) Published(day, "4".toBigDecimal()) else null }),
        )
        assertEquals(listOf(1, 1), withTimeout(20_000) { model.state(today).take(2).toList() }.map { it.unpriced })

        online = true
        onMain { model.resume() }

        val shown = withTimeout(20_000) { model.state(today).first { it.unpriced == 0 } }
        assertEquals(4_000L, shown.monthly)
    }

    @Test
    fun resumingSkipsWhatWentUnpaid() = runBlocking {
        val old = sub(categories().getValue("Food")).copy(unit = "week", anchorDay = today.minusWeeks(3).toEpochDay(), paused = true)
        ledger.saveSubscription(old)
        val model = subs(Rates({ locker.database().rates() }))

        onMain { model.togglePause(old, "Music") }
        val resumed = withTimeout(20_000) { ledger.subscriptions.first { !it.single().paused }.single() }

        // Three weeks back to the day: the one due today stays.
        assertEquals(today, resumed.due)
    }

    @Test
    fun pausingFromTheSheetKeepsWhatWasChanged() = runBlocking {
        val due = sub(categories().getValue("Food"))
        ledger.saveSubscription(due)
        val model = subs(Rates({ locker.database().rates() }))

        onMain {
            model.edit(due)
            model.draft!!.run {
                press('0')
                model.togglePause(this, "Music")
            }
        }
        val paused = withTimeout(20_000) { ledger.subscriptions.first { it.single().paused }.single() }

        assertNull(model.draft)
        assertEquals(10_000L, paused.priceMinor)
    }

    @Test
    fun aSaveThatFailsBehindAnotherSheetIsSaid() = runBlocking {
        val food = categories().getValue("Food")
        val hold = CompletableDeferred<Unit>()
        val model = HomeViewModel(
            ledger,
            Rates({
                hold.await()
                error("The disk is full")
            }),
            settings,
            flowOf(true),
            "ILS",
        )
        onMain {
            model.add()
            model.draft!!.run {
                chooseCurrency("USD")
                press('5')
                category = food
            }
            model.save(model.draft!!, "Food")
            model.add()
        }
        val second = model.draft
        hold.complete(Unit)

        until { model.notices.current != null }
        assertEquals(R.string.failed, model.notices.current!!.text)
        assertSame(second, model.draft)
    }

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

        withTimeout(20_000) { while (model.draft == null) delay(50) }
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
