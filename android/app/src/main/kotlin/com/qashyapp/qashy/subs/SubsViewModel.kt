package com.qashyapp.qashy.subs

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.Subscription
import com.qashyapp.qashy.money.convert
import com.qashyapp.qashy.rates.Rates
import com.qashyapp.qashy.rates.fillPending
import com.qashyapp.qashy.ui.Notice
import com.qashyapp.qashy.ui.Notices
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

/** How many months the comparison shows, this one included. */
private const val MONTHS = 6

/** A subscription with its price in the home currency, or null while there is no rate for it. */
class SubItem(val sub: Subscription, val home: Long?)

/** Everything the Subs tab and Home show about subscriptions. */
class SubsState(
    val items: List<SubItem>,
    val categories: List<Category>,
    /** What the active ones come to in a month and in a year, in the home currency. */
    val monthly: Long,
    val yearly: Long,
    /** Of this month: what has been paid, and what is still to pay. */
    val paid: Long,
    val toPay: Long,
    /** What subscriptions took in each of the last months, this one last. */
    val months: List<Pair<YearMonth, Long>>,
) {
    fun due(today: LocalDate): List<SubItem> = items.filter { it.sub.isDue(today) }.sortedBy { it.sub.due }
}

class SubsViewModel(
    private val ledger: Ledger,
    private val rates: Rates,
    private val reminders: Reminders,
    opened: Flow<Boolean>,
    val passwordOn: StateFlow<Boolean>,
    /** The currency totals are in. */
    val home: String,
) : ViewModel() {

    var today by mutableStateOf(LocalDate.now())
        private set

    /** The subscription being added or edited, or null. */
    var draft by mutableStateOf<SubDraft?>(null)
        private set

    val notices = Notices(viewModelScope) { ledger.clean() }

    /** Those with a payment or a skip on its way, so that a second tap can't count twice. */
    private val busy = mutableSetOf<String>()

    init {
        // Locking closes the database, and nothing read from it may linger.
        viewModelScope.launch {
            opened.drop(1).filter { !it }.collect {
                draft = null
                notices.clear()
            }
        }
    }

    fun resume() {
        today = LocalDate.now()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun state(today: LocalDate): Flow<SubsState> =
        combine(ledger.subscriptions, ledger.subscriptionTotals, ledger.categories, ::Triple)
            .transformLatest { (subscriptions, totals, categories) ->
                // What is on the phone shows at once, and rates never asked for follow.
                val kept = subscriptions.map { SubItem(it, inHome(it, today, ask = false)) }
                emit(summarize(kept, totals.associate { LocalDate.ofEpochDay(it.day) to it.total }, categories, today))
                if (kept.any { it.home == null }) {
                    val asked = subscriptions.map { SubItem(it, inHome(it, today, ask = true)) }
                    emit(summarize(asked, totals.associate { LocalDate.ofEpochDay(it.day) to it.total }, categories, today))
                }
            }

    private suspend fun inHome(sub: Subscription, today: LocalDate, ask: Boolean): Long? {
        val found = try {
            if (ask) rates.rate(sub.currency, home, today) else rates.kept(sub.currency, home, today)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // Locking closes the database, perhaps while a rate was on its way.
            if (ledger.isOpen) throw error
            null
        }
        return found?.let { convert(sub.priceMinor, sub.currency, home, it.rate) }
    }

    private fun summarize(
        items: List<SubItem>,
        totals: Map<LocalDate, Long>,
        categories: List<Category>,
        today: LocalDate,
    ): SubsState {
        val active = items.filter { !it.sub.paused }
        val year = active.sumOf { yearly(it.home ?: 0, it.sub.unit, it.sub.every) }
        val month = YearMonth.from(today)
        val byMonth = totals.entries.groupBy { YearMonth.from(it.key) }.mapValues { (_, days) -> days.sumOf { it.value } }
        val paid = byMonth[month] ?: 0
        val toPay = active.sumOf { (it.home ?: 0) * it.sub.chargesThrough(month.atEndOfMonth()) }
        val months = (MONTHS - 1 downTo 1).map { back ->
            val past = month.minusMonths(back.toLong())
            past to (byMonth[past] ?: 0)
        } + (month to paid + toPay)
        return SubsState(items, categories, (year / 12).roundToLong(), year.roundToLong(), paid, toPay, months)
    }

    fun add() {
        today = LocalDate.now()
        draft = SubDraft(null, home, today)
    }

    fun edit(sub: Subscription) {
        today = LocalDate.now()
        draft = SubDraft(sub, home, today)
    }

    fun close() {
        draft = null
    }

    fun save(draft: SubDraft) {
        if (this.draft !== draft) return
        this.draft = null
        viewModelScope.launch {
            val sub = draft.build(ledger) ?: return@launch
            ledger.saveSubscription(sub)
            reminders.dismiss(sub.id)
            // What an edit replaced is gone for good.
            ledger.clean()
        }
    }

    fun delete(sub: Subscription, title: String) {
        viewModelScope.launch {
            // Its picture too: a clean-up before Undo would take that from under it.
            val picture = sub.logo?.takeIf { it.startsWith("image:") }?.substringAfter(':')
            val bytes = picture?.let { ledger.image(it) }
            // Gone from the database at once; only this screen keeps it, for as long as Undo shows.
            val payments = ledger.deleteSubscription(sub.id)
            reminders.dismiss(sub.id)
            notices.show(
                Notice(R.string.deleted, title, undo = {
                    if (picture != null && bytes != null) ledger.addImage(picture, bytes)
                    ledger.restoreSubscription(sub, payments)
                }),
            )
        }
    }

    fun togglePause(sub: Subscription, title: String) {
        change(sub) {
            val next = sub.copy(paused = !sub.paused, updatedAt = System.currentTimeMillis())
            ledger.saveSubscription(next)
            notices.show(
                Notice(if (next.paused) R.string.paused_notice else R.string.resumed_notice, title, undo = {
                    ledger.saveSubscription(sub)
                }),
            )
        }
    }

    /** The charge becomes an expense, and the next one comes up. [into] says where Undo shows. */
    fun pay(sub: Subscription, title: String, into: Notices = notices) {
        change(sub) {
            val expense = sub.payment(LocalDate.now(), rates, home)
            ledger.pay(expense, sub.advanced())
            into.show(
                Notice(R.string.paid_notice, title, undo = {
                    ledger.unpay(expense.id, sub)
                }),
            )
            if (expense.ratePending) viewModelScope.launch { rates.fillPending(ledger, home) }
        }
    }

    /** Drops this one charge. */
    fun skip(sub: Subscription, title: String, into: Notices = notices) {
        change(sub) {
            ledger.saveSubscription(sub.advanced())
            into.show(
                Notice(R.string.skipped_notice, title, undo = {
                    ledger.saveSubscription(sub)
                }),
            )
        }
    }

    private fun Subscription.advanced() = copy(settled = settled + 1, updatedAt = System.currentTimeMillis())

    /** One change to a subscription at a time, after which a reminder that is showing goes. */
    private fun change(sub: Subscription, work: suspend () -> Unit) {
        if (!busy.add(sub.id)) return
        viewModelScope.launch {
            try {
                work()
                reminders.dismiss(sub.id)
            } finally {
                busy.remove(sub.id)
            }
        }
    }
}
