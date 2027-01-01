package com.qashyapp.qashy.subs

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qashyapp.qashy.DRAFT_SUBSCRIPTION
import com.qashyapp.qashy.Drafts
import com.qashyapp.qashy.R
import com.qashyapp.qashy.editId
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.DaySum
import com.qashyapp.qashy.db.Subscription
import com.qashyapp.qashy.logo.PickedImage
import com.qashyapp.qashy.money.addCapped
import com.qashyapp.qashy.money.convert
import com.qashyapp.qashy.money.timesCapped
import com.qashyapp.qashy.rates.Found
import com.qashyapp.qashy.rates.Rates
import com.qashyapp.qashy.rates.fillPending
import com.qashyapp.qashy.ui.Notice
import com.qashyapp.qashy.ui.Notices
import com.qashyapp.qashy.ui.dropNotice
import com.qashyapp.qashy.ui.write
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

/** How long before a rate that was not today's own is asked for again. */
private const val ASK_AGAIN_MILLIS = 15 * 60_000L

/** A second tap this soon after a payment is part of the first, not the next charge paid as well. */
private const val TWO_TAPS_MILLIS = 800L

/** How many months the comparison shows at most, this one included. */
internal const val MONTHS = 6

/** How many charges to come Home shows. */
private const val UPCOMING = 2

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
    /** How many the totals leave out, for want of any rate. */
    val unpriced: Int = items.count { !it.sub.paused && it.home == null }

    fun due(today: LocalDate): List<SubItem> = items.filter { it.sub.isDue(today) }.sortedBy { it.sub.due }

    /** The next charges to come this month, soonest first. */
    fun upcoming(today: LocalDate): List<SubItem> =
        items
            .filter {
                !it.sub.paused && !it.sub.isDue(today) && YearMonth.from(it.sub.due) == YearMonth.from(today)
            }
            .sortedBy { it.sub.due }
            .take(UPCOMING)
}

private data class Stored(
    val subscriptions: List<Subscription>,
    val totals: List<DaySum>,
    val categories: List<Category>,
    val firstDay: Long?,
)

class SubsViewModel(
    private val ledger: Ledger,
    private val rates: Rates,
    private val reminders: Reminders,
    opened: Flow<Boolean>,
    val passwordOn: StateFlow<Boolean>,
    /** The currency totals are in. */
    val home: String,
    private val drafts: Drafts = Drafts(),
) : ViewModel() {

    var today by mutableStateOf(LocalDate.now())
        private set

    /** The subscription being added or edited, or null. */
    var draft: SubDraft?
        get() = drafts.subscription
        private set(value) {
            drafts.subscription = value
            drafts.save(DRAFT_SUBSCRIPTION, null)
        }

    /** Counts returns to the tab, after which missing rates are worth asking for again. */
    private val returns = MutableStateFlow(0)

    /** When each currency's rate was last asked for, so that changes on screen don't ask again. */
    private val asked = mutableMapOf<Pair<String, LocalDate>, Long>()

    val notices = Notices(viewModelScope) { ledger.clean() }

    /** Those with a payment or a skip on its way, so that a second tap can't count twice. */
    private val busy = mutableSetOf<String>()

    /** The one paid last, and when. */
    private var lastPaid: Pair<String, Long>? = null
    private var restoring = false

    init {
        useCurrency(home)
        restoreSub()
        viewModelScope.launch {
            opened.drop(1).collect { open ->
                if (open) {
                    restoreSub()
                } else {
                    drafts.park()
                    notices.clear()
                }
            }
        }
    }

    /** A home-currency change drops an edit, keeping new drafts; otherwise the day follows today. */
    fun useCurrency(value: String) {
        drafts.subscription?.let { if (it.changeHome(value)) it.follow(today) else draft = null }
    }

    private fun restoreSub() {
        if (draft != null || restoring) return
        val json = drafts.take(DRAFT_SUBSCRIPTION) ?: return
        val id = editId(json)
        if (id == null) {
            val restored = SubDraft.restore(json, null, home, today)
            if (restored != null) {
                draft = restored
                checkLogo(restored)
            } else {
                drafts.save(DRAFT_SUBSCRIPTION, null)
            }
            return
        }
        restoring = true
        viewModelScope.launch {
            val current = try {
                ledger.allSubscriptions().firstOrNull { it.id == id }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
            if (current == null) {
                if (ledger.isOpen) drafts.save(DRAFT_SUBSCRIPTION, null)
                restoring = false
                return@launch
            }
            val restored = SubDraft.restore(json, current, home, LocalDate.now())
            if (ledger.isOpen) {
                if (restored == null) {
                    drafts.save(DRAFT_SUBSCRIPTION, null)
                } else if (draft == null) {
                    restored.paid = try {
                        ledger.paymentIds(current.id).toSet()
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        emptySet()
                    }
                    if (ledger.isOpen) {
                        draft = restored
                        checkLogo(restored)
                    }
                }
            }
            restoring = false
        }
    }

    private fun checkLogo(draft: SubDraft) {
        val logo = draft.logo?.takeIf { it.startsWith("image:") } ?: return
        viewModelScope.launch {
            val exists = try {
                ledger.image(logo.substringAfter(':')) != null
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                true
            }
            if (!exists && drafts.subscription === draft && draft.logo == logo) draft.logo = null
        }
    }

    fun resume() {
        today = LocalDate.now()
        draft?.follow(today)
        returns.value++
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun state(today: LocalDate): Flow<SubsState> =
        combine(
            ledger.subscriptions,
            ledger.subscriptionTotals,
            ledger.categories,
            ledger.firstDay,
            returns,
        ) { subscriptions, totals, categories, firstDay, _ -> Stored(subscriptions, totals, categories, firstDay) }
        .transformLatest { (subscriptions, totals, categories, firstDay) ->
            val byDay = totals.associate { LocalDate.ofEpochDay(it.day) to it.total }
            val currencies = subscriptions.map { it.currency }.distinct()
            fun summary(found: Map<String, Found?>) = summarize(
                subscriptions.map { sub ->
                    SubItem(sub, found[sub.currency]?.let { convert(sub.priceMinor, sub.currency, home, it.rate) })
                },
                byDay,
                categories,
                today,
                firstDay,
            )

            // What is on the phone shows at once. Rates that are missing or not today's own follow.
            val kept = currencies.associateWith { rate(it, today, ask = false) }
            emit(summary(kept))
            val stale = currencies.filter {
                kept[it]?.settled != true && System.currentTimeMillis() - (asked[it to today] ?: 0) >= ASK_AGAIN_MILLIS
            }
            if (stale.isEmpty()) return@transformLatest
            emit(summary(kept + stale.associateWith { ask(it, today) }))
        }

    /** Notes when it was asked for, unless nothing came back: that is tried again as soon as there may be a connection. */
    private suspend fun ask(currency: String, day: LocalDate): Found? =
        rate(currency, day, ask = true)?.also { asked[currency to day] = System.currentTimeMillis() }

    private suspend fun rate(currency: String, day: LocalDate, ask: Boolean): Found? = try {
        if (ask) rates.rate(currency, home, day) else rates.kept(currency, home, day)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        // Locking closes the database, perhaps while a rate was on its way.
        if (ledger.isOpen) throw error
        null
    }

    private fun summarize(
        items: List<SubItem>,
        totals: Map<LocalDate, Long>,
        categories: List<Category>,
        today: LocalDate,
        firstDay: Long?,
    ): SubsState {
        val active = items.filter { !it.sub.paused }
        val year = active.sumOf { yearly(it.home ?: 0, it.sub.unit, it.sub.every) }
        val month = YearMonth.from(today)
        val byMonth = totals.entries.groupBy { YearMonth.from(it.key) }.mapValues { (_, days) -> days.sumOf { it.value } }
        val paid = byMonth[month] ?: 0
        val toPay = active.fold(0L) { sum, item ->
            addCapped(sum, timesCapped(item.home ?: 0, item.sub.chargesThrough(month.atEndOfMonth())))
        }
        // From the first month the app was used: months of nothing before it say nothing.
        val used = items.map { Instant.ofEpochMilli(it.sub.createdAt).atZone(ZoneId.systemDefault()).toLocalDate() } +
            listOfNotNull(firstDay?.let(LocalDate::ofEpochDay))
        val start = used.minOrNull()?.let(YearMonth::from) ?: month
        val months = (MONTHS - 1 downTo 1).map { month.minusMonths(it.toLong()) }
            .filter { it >= start }
            .map { it to (byMonth[it] ?: 0) } + (month to paid + toPay)
        return SubsState(items, categories, (year / 12).roundToLong(), year.roundToLong(), paid, toPay, months)
    }

    fun add() {
        today = LocalDate.now()
        draft = SubDraft(null, home, today)
    }

    fun edit(sub: Subscription) {
        today = LocalDate.now()
        val opened = SubDraft(sub, home, today)
        draft = opened
        // For saying what a day chosen in the past would add.
        viewModelScope.write(ledger, notices) { opened.paid = ledger.paymentIds(sub.id).toSet() }
    }

    /** A new subscription's sheet, filled in as this one: nothing is added until it is saved. */
    fun duplicate(sub: Subscription) {
        today = LocalDate.now()
        draft = SubDraft(null, home, today).apply { copy(sub, today) }
    }

    fun close() {
        draft = null
    }

    fun save(draft: SubDraft) {
        if (this.draft !== draft) return
        this.draft = null
        viewModelScope.launch {
            try {
                val today = LocalDate.now()
                this@SubsViewModel.today = today
                draft.follow(today)
                val sub = draft.build(today) ?: run {
                    if (this@SubsViewModel.draft == null) this@SubsViewModel.draft = draft
                    return@launch
                }
                val picture = draft.picture?.takeIf { it.id == sub.logo }
                val past = draft.past(today)
                if (past.isEmpty()) {
                    ledger.saveSubscription(sub, picture)
                    reminders.dismiss(sub.id)
                    dropNotice(sub.id)
                    // What an edit replaced is gone for good.
                    ledger.clean()
                } else {
                    saveWithPast(sub, past.size, draft.editing, picture)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // The sheet comes back with everything in it. A lock that closed the records clears it.
                if (ledger.isOpen) {
                    if (this@SubsViewModel.draft == null) {
                        this@SubsViewModel.draft = draft.apply { failures++ }
                    } else {
                        // Another is being typed by now, and stays.
                        notices.show(Notice(R.string.failed))
                    }
                }
            }
        }
    }

    /**
     * Saves [sub] with its first [count] charges, which are in the past, marked paid. Undo takes it all
     * back. [paused] is its title when this was done by pausing it, which is then what is said.
     */
    private suspend fun saveWithPast(
        sub: Subscription,
        count: Int,
        before: Subscription?,
        picture: PickedImage?,
        paused: String? = null,
    ) {
        val today = LocalDate.now()
        val payments = List(count) { sub.copy(settled = it).payment(today, rates, home) }
        val title = paused ?: sub.name.ifEmpty { ledger.categoryName(sub.categoryId) }
        // Undo gives back what it was, picture and all.
        val kept = before?.let { picture(it) }
        val added = ledger.saveWithPayments(sub.copy(settled = count), payments, picture)
        reminders.dismiss(sub.id)
        dropNotice(sub.id)
        if (added.isEmpty() && paused == null) return ledger.clean()
        val said = if (paused == null) R.string.past_added_notice else R.string.paused_notice
        notices.show(
            Notice(said, title, about = setOf(sub.id) + added, undo = {
                ledger.unsaveSubscription(sub.id, before, added, kept)
            }),
        )
        if (payments.any { it.ratePending }) viewModelScope.launch { rates.fillPending(ledger, home) }
    }

    fun delete(sub: Subscription, title: String) {
        viewModelScope.write(ledger, notices) {
            // Its picture too: a clean-up before Undo would take that from under it.
            val kept = picture(sub)
            // Gone from the database at once; only this screen keeps it, for as long as Undo shows.
            val payments = ledger.deleteSubscription(sub.id)
            reminders.dismiss(sub.id)
            notices.show(Notice(R.string.deleted, title, undo = { ledger.restoreSubscription(sub, payments, kept) }))
        }
    }

    /** From its own sheet: what was changed there is kept too, if it adds up. */
    fun togglePause(draft: SubDraft, title: String) {
        val saved = draft.editing ?: return
        if (this.draft !== draft) return
        this.draft = null
        val today = LocalDate.now()
        val built = draft.build(today)
        val edited = built ?: saved
        val picture = draft.picture?.takeIf { it.id == edited.logo }
        val past = draft.past(today)
        // Pausing saves too, so the charges the sheet said it would add are added.
        if (built != null && !saved.paused && past.isNotEmpty()) {
            change(saved) {
                try {
                    saveWithPast(built.copy(paused = true), past.size, saved, picture, title)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    if (ledger.isOpen && this.draft == null) this.draft = draft
                    throw error
                }
            }
        } else {
            togglePause(saved, title, edited, picture)
        }
    }

    fun togglePause(sub: Subscription, title: String, edited: Subscription = sub, picture: PickedImage? = null) {
        change(sub) {
            val flipped = edited.copy(paused = !sub.paused, updatedAt = System.currentTimeMillis())
            // What went unpaid up to today is not asked for on resume. Undo brings it all back.
            val next = if (flipped.paused) flipped else flipped.from(LocalDate.now())
            // One replaced from the sheet is kept for Undo, as for a delete.
            val before = if (edited.logo != sub.logo) picture(sub) else null
            ledger.saveSubscription(next, picture)
            notices.show(
                Notice(if (next.paused) R.string.paused_notice else R.string.resumed_notice, title, about = setOf(sub.id), undo = {
                    ledger.saveSubscription(sub, before)
                }),
            )
        }
    }

    /** The bytes of [sub]'s own picture, to put back once it is gone. */
    private suspend fun picture(sub: Subscription): PickedImage? {
        val id = sub.logo?.takeIf { it.startsWith("image:") }?.substringAfter(':') ?: return null
        return ledger.image(id)?.let { PickedImage("image:$id", it) }
    }

    /** The charge becomes an expense, and the next one comes up. [into] says where Undo shows. */
    fun pay(sub: Subscription, title: String, into: Notices = notices) {
        if (lastPaid?.let { (id, at) -> id == sub.id && SystemClock.elapsedRealtime() - at < TWO_TAPS_MILLIS } == true) return
        change(sub) {
            val expense = sub.payment(LocalDate.now(), rates, home)
            val fresh = ledger.pay(expense, sub.advanced())
            lastPaid = sub.id to SystemClock.elapsedRealtime()
            if (!fresh) {
                // Paid before, as after moving the dates back: Undo must leave that expense be.
                into.show(
                    Notice(R.string.paid_before_notice, title, about = setOf(sub.id), undo = { ledger.saveSubscription(sub) }),
                )
                return@change
            }
            into.show(
                Notice(R.string.paid_notice, title, about = setOf(sub.id, expense.id), undo = {
                    lastPaid = null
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
                Notice(R.string.skipped_notice, title, about = setOf(sub.id), undo = {
                    ledger.saveSubscription(sub)
                }),
            )
        }
    }

    private fun Subscription.advanced() = copy(settled = settled + 1, updatedAt = System.currentTimeMillis())

    /** One change to a subscription at a time, after which a reminder that is showing goes. */
    private fun change(sub: Subscription, work: suspend () -> Unit) {
        if (!busy.add(sub.id)) return
        viewModelScope.write(ledger, notices) {
            try {
                work()
                reminders.dismiss(sub.id)
            } finally {
                busy.remove(sub.id)
            }
        }
    }
}
