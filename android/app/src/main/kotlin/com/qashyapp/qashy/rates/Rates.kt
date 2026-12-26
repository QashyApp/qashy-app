package com.qashyapp.qashy.rates

import com.qashyapp.qashy.db.Rate
import com.qashyapp.qashy.db.RateDao
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** A rate to use. Not [settled] means the day's own may still turn up. */
data class Found(val rate: BigDecimal, val settled: Boolean)

/** How long a past day's rate may turn up late. */
private const val LATE_DAYS = 5L

/** Rates for the day of a purchase, each asked for once and then kept in the database. */
class Rates(
    private val dao: suspend () -> RateDao,
    private val fetch: suspend (currency: String, home: String, day: LocalDate) -> Published? = Frankfurter::fetch,
    private val today: () -> LocalDate = LocalDate::now,
) {

    /** What is already on the phone, without asking anyone. */
    suspend fun kept(currency: String, home: String, day: LocalDate): Found? {
        if (currency == home) return Found(BigDecimal.ONE, settled = true)
        val rates = dao()
        rates.find(currency, home, day.toEpochDay())?.let { return it.found() }
        return rates.latest(currency, home)?.let { Found(it.rate.toBigDecimal(), settled = false) }
    }

    /** Null when there has never been a rate for this pair and none can be fetched now. */
    suspend fun rate(currency: String, home: String, day: LocalDate): Found? {
        if (currency == home) return Found(BigDecimal.ONE, settled = true)
        val rates = dao()
        val kept = rates.find(currency, home, day.toEpochDay())
        if (kept?.settled == true) return kept.found()

        val published = fetch(currency, home, day)
        if (published != null) {
            val settled = isFinal(day, published.date)
            val rate = Rate(currency, home, day.toEpochDay(), published.rate.toPlainString(), settled)
            rates.save(rate)
            return rate.found()
        }
        // Offline: the last one there was.
        return (kept ?: rates.latest(currency, home))?.let { Found(it.rate.toBigDecimal(), settled = false) }
    }

    /**
     * Whether what was published for [day] can still change. An earlier date than asked for is that
     * of a weekend or holiday, or of a rate not published yet, which only time tells apart.
     */
    private fun isFinal(day: LocalDate, published: LocalDate): Boolean {
        if (published == day || day.isBefore(today().minusDays(LATE_DAYS))) return true
        // Nothing is published on a weekend, so a past one that has Friday's rate has all it will get.
        val weekend = day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY
        return weekend && day.isBefore(today()) && published == day.with(TemporalAdjusters.previous(DayOfWeek.FRIDAY))
    }

    private fun Rate.found() = Found(rate.toBigDecimal(), settled)
}
