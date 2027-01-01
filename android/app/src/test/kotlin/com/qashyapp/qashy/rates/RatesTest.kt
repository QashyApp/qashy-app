package com.qashyapp.qashy.rates

import com.qashyapp.qashy.db.Rate
import com.qashyapp.qashy.db.RateDao
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RatesTest {
    private val today = LocalDate.of(2026, 12, 18)

    private class Kept : RateDao {
        val rates = mutableListOf<Rate>()
        var closed = false

        override suspend fun find(currency: String, home: String, day: Long) =
            rates.lastOrNull { it.currency == currency && it.home == home && it.day == day }

        override suspend fun latest(currency: String, home: String) =
            rates.filter { it.currency == currency && it.home == home }.maxByOrNull { it.day }

        override suspend fun save(rate: Rate) {
            check(!closed)
            rates.removeAll { it.currency == rate.currency && it.home == rate.home && it.day == rate.day }
            rates.add(rate)
        }

        /** Only the widgets follow these. */
        override fun watchAll() = emptyFlow<List<String>>()

        /** Never asked for by [Rates]; the ledger's clean-up does that. */
        override suspend fun deleteUnused() = Unit

        /** Only for records whose settings were lost. */
        override suspend fun lastHome(): String? = null
    }

    private val kept = Kept()
    private var asked = 0
    private var online = true
    private var publishedUpTo = today

    private val rates = Rates(
        dao = { kept },
        fetch = { _, _, day ->
            asked++
            if (online) Published(minOf(day, publishedUpTo), BigDecimal("3.2")) else null
        },
        today = { today },
    )

    private fun rate(day: LocalDate, currency: String = "USD") = runBlocking { rates.rate(currency, "ILS", day) }

    @Test
    fun aDayIsAskedForOnce() {
        assertEquals(Found(BigDecimal("3.2"), settled = true), rate(today))
        assertEquals(Found(BigDecimal("3.2"), settled = true), rate(today))
        assertEquals(1, asked)
    }

    @Test
    fun todayBeforeItIsPublishedIsAskedForAgain() {
        publishedUpTo = today.minusDays(1)
        assertEquals(false, rate(today)!!.settled)
        publishedUpTo = today
        assertEquals(true, rate(today)!!.settled)
        assertEquals(2, asked)
    }

    @Test
    fun aPastWeekendKeepsTheDayBeforeItForGood() {
        publishedUpTo = today.minusDays(9)
        assertEquals(true, rate(today.minusDays(6))!!.settled)
    }

    @Test
    fun offlineTheLastRateStandsIn() {
        rate(today.minusDays(3))
        online = false
        assertEquals(Found(BigDecimal("3.2"), settled = false), rate(today))
        assertNull(rate(today, "GBP"))
    }

    @Test
    fun aRateThatCanNotBeKeptIsStillUsed() {
        // Qashy locked while it was on its way.
        kept.closed = true
        assertEquals(Found(BigDecimal("3.2"), settled = true), rate(today))
        assertEquals(emptyList<Rate>(), kept.rates)
    }

    @Test
    fun theSameCurrencyNeedsNoRate() {
        assertEquals(BigDecimal.ONE, rate(today, "ILS")!!.rate)
        assertEquals(0, asked)
    }

    @Test
    fun onlyCurrenciesAndTheDayAreSent() {
        assertEquals(
            "https://api.frankfurter.dev/v2/rates?base=EUR&quotes=ILS,USD&date=2026-12-18",
            Frankfurter.url("USD", "ILS", today),
        )
        assertEquals(
            "https://api.frankfurter.dev/v2/rates?base=EUR&quotes=ILS&date=2026-12-18",
            Frankfurter.url("EUR", "ILS", today),
        )
    }

    @Test
    fun aPairIsPricedThroughTheEuro() {
        val body = """[
            {"date":"2026-12-18","base":"EUR","quote":"ILS","rate":3.6},
            {"date":"2026-12-17","base":"EUR","quote":"USD","rate":1.2}
        ]"""
        val published = Frankfurter.parse(body, "USD", "ILS")!!
        assertEquals(0, BigDecimal("3").compareTo(published.rate))
        // The older of the two days.
        assertEquals(LocalDate.of(2026, 12, 17), published.date)
        assertEquals(0, BigDecimal("3.6").compareTo(Frankfurter.parse(body, "EUR", "ILS")!!.rate))
    }

    @Test
    fun anAnswerWithoutBothCurrenciesIsNoAnswer() {
        assertNull(Frankfurter.parse("[]", "USD", "ILS"))
        assertNull(
            Frankfurter.parse("""[{"date":"2026-12-18","base":"EUR","quote":"ILS","rate":3.6}]""", "USD", "ILS"),
        )
        assertNull(
            Frankfurter.parse("""[{"date":"2026-12-18","base":"EUR","quote":"ILS","rate":-1}]""", "EUR", "ILS"),
        )
        assertNull(
            Frankfurter.parse(
                """[{"date":"2026-12-18","base":"EUR","quote":"ILS","rate":1.${"0".repeat(50)}1}]""",
                "EUR",
                "ILS",
            ),
        )
    }

    @Test
    fun aRatePublishedLateIsStillAskedFor() {
        // Three days behind, as when the source is late.
        publishedUpTo = today.minusDays(3)
        assertEquals(false, rate(today.minusDays(1))!!.settled)
        publishedUpTo = today
        assertEquals(true, rate(today.minusDays(1))!!.settled)
        assertEquals(2, asked)
    }

    @Test
    fun aWeekendJustPastIsSettledOnlyWithFridaysRate() {
        val sunday = LocalDate.of(2026, 12, 13)
        publishedUpTo = LocalDate.of(2026, 12, 10)
        assertEquals(false, rate(sunday)!!.settled)
        publishedUpTo = LocalDate.of(2026, 12, 11)
        assertEquals(true, rate(sunday)!!.settled)
    }
}
