package com.qashyapp.qashy.subs

import com.qashyapp.qashy.db.Rate
import com.qashyapp.qashy.db.RateDao
import com.qashyapp.qashy.money.MOST_MINOR
import com.qashyapp.qashy.rates.Rates
import java.time.LocalDate
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val stored = mutableListOf<Rate>()

    private val rates = Rates(
        dao = {
            object : RateDao {
                override suspend fun find(currency: String, home: String, day: Long) =
                    stored.lastOrNull { it.currency == currency && it.home == home && it.day == day }

                override suspend fun latest(currency: String, home: String) =
                    stored.filter { it.currency == currency && it.home == home }.maxByOrNull { it.day }

                override suspend fun save(rate: Rate) {
                    stored.add(rate)
                }

                override suspend fun deleteUnused() = Unit

                override fun watchAll() = emptyFlow<List<String>>()

                override suspend fun lastHome(): String? = null
            }
        },
        // Paying never waits for the network.
        fetch = { _, _, _ -> error("Asked for a rate") },
        today = { today },
    )

    private fun payment(sub: com.qashyapp.qashy.db.Subscription) = runBlocking { sub.payment(today, rates, "ILS") }

    @Test
    fun aMissedChargeIsDatedTheDayItWasDue() {
        val expense = payment(subscription(LocalDate.of(2026, 12, 18)))

        assertEquals(LocalDate.of(2026, 12, 18).toEpochDay(), expense.day)
        assertEquals(5_000, expense.amountMinor)
        assertEquals("2026-12-18", expense.subscriptionId)
        assertFalse(expense.ratePending)
        assertNull(expense.rate)
    }

    @Test
    fun onePaidEarlyIsDatedToday() {
        assertEquals(today.toEpochDay(), payment(subscription(LocalDate.of(2026, 12, 28))).day)
    }

    @Test
    fun aForeignChargeTakesTheKeptRate() {
        stored.add(Rate("USD", "ILS", today.toEpochDay(), "3.5", settled = true))

        val expense = payment(subscription(today, currency = "USD", priceMinor = 1_000))

        assertEquals(3_500, expense.amountMinor)
        assertEquals(1_000, expense.originalMinor)
        assertEquals("3.5", expense.rate)
        assertFalse(expense.ratePending)
    }

    @Test
    fun withNoRateYetTheAmountWaitsForOne() {
        val expense = payment(subscription(today, currency = "USD", priceMinor = 1_000))

        assertEquals(0, expense.amountMinor)
        assertEquals(1_000, expense.originalMinor)
        assertTrue(expense.ratePending)
    }

    @Test
    fun aChargeThatComesToTooMuchIsRefused() {
        stored.add(Rate("USD", "ILS", today.toEpochDay(), "1000000000000", settled = true))

        assertThrows(IllegalStateException::class.java) {
            payment(subscription(today, currency = "USD", priceMinor = MOST_MINOR))
        }
    }
}
