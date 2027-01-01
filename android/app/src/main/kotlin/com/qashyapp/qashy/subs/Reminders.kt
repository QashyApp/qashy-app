package com.qashyapp.qashy.subs

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.qashyapp.qashy.AppRequest
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.db.Subscription
import com.qashyapp.qashy.db.uncategorized
import com.qashyapp.qashy.money.formatMoney
import com.qashyapp.qashy.opening
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** When in the day reminders go out. Android may run a little late to save battery. */
private val AT = LocalTime.of(9, 0)
private const val CHANNEL = "reminders"

/** Kept with a reminder that is showing: the due day it is about. */
private const val DUE = "due"
const val ACTION_REMIND = "com.qashyapp.qashy.REMIND"

/** Whether a reminder would show: notifications can be off for all of Qashy, or for reminders alone. */
fun remindersAllowed(context: Context): Boolean = context.getSystemService(NotificationManager::class.java).run {
    areNotificationsEnabled() && getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
}

/**
 * Subscription reminders. One alarm is booked at a time, for the next day that has something to
 * say, and nothing runs in between. While a password keeps the database closed they are made from
 * [copy], unless the user has switched that off.
 */
class Reminders(
    private val context: Context,
    private val ledger: Ledger,
    private val settings: SettingsStore,
    private val copy: ReminderCopy,
    private val passwordOn: () -> Boolean,
    private val today: () -> LocalDate = LocalDate::now,
    /** A test's way to stand for notifications being off, which it can't switch off itself. */
    private val allowed: () -> Boolean = { true },
) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)

    /** Booking and showing take turns, so a day is never shown twice. */
    private val turn = Mutex()

    /** Books the next reminder, or takes the alarm down when there is none to come. */
    suspend fun schedule() = inTurn {
        val subscriptions = reminding()
        takeDownSettled(subscriptions)
        book(subscriptions.upcoming())
    }

    /** Shows what is to be said today and hasn't been, then books the next. */
    suspend fun fire() = inTurn {
        val subscriptions = reminding().upcoming()
        val day = today()
        val said = said(subscriptions, day)
        val shown = subscriptions.filter { day in it.reminderDays() && key(it, day) !in said && show(it, day) }
        if (shown.isNotEmpty()) settings.setReminded(said + shown.map { key(it, day) })
        book(subscriptions)
    }

    /** Off the main thread, and never taking the app down. Nothing of the user's is logged. */
    private suspend fun inTurn(work: suspend () -> Unit) = turn.withLock {
        withContext(Dispatchers.IO) {
            try {
                work()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w("Qashy", "Reminders were not updated: ${error.javaClass.name}")
            }
        }
    }

    /**
     * What names one reminder: the day it goes out, and the charge it is about. The charge is only
     * hashed, as settings are not under the password.
     */
    private fun key(subscription: Subscription, day: LocalDate) =
        "${day.toEpochDay()}:${subscription.id}:${subscription.due.toEpochDay()}"

    /** The reminders that have gone out on [day]. Older ones are of no more use. */
    private suspend fun said(subscriptions: List<Subscription>, day: LocalDate): Set<String> {
        val current = settings.settings.first()
        val said = current.reminded.filterTo(HashSet()) { it.substringBefore(':') == day.toEpochDay().toString() }
        // Versions before 0.2.2 noted only the day, for everything said on it.
        if (current.remindedDay == day.toEpochDay()) {
            subscriptions.filter { day in it.reminderDays() }.forEach { said += key(it, day) }
        }
        return said
    }

    /**
     * Each at its next charge: one before it that is still unpaid has had its reminders. The copy
     * keeps the unpaid one, as days go by without the database.
     */
    private fun List<Subscription>.upcoming(): List<Subscription> = today().let { day ->
        flatMap { it.remindedCharges(day) }
    }

    /** One paid, moved or switched off elsewhere, as on another phone, has nothing left to say. */
    private fun takeDownSettled(subscriptions: List<Subscription>) {
        val byId = subscriptions.associateBy { it.id }
        notifications.activeNotifications
            .filter { it.notification.extras.containsKey(DUE) }
            .forEach { shown ->
                // Kept only while it is about a charge that is still to be settled.
                val day = LocalDate.ofEpochDay(shown.notification.extras.getLong(DUE))
                if (byId[shown.tag]?.from(day)?.due != day) dismiss(shown.tag)
            }
    }

    /**
     * The subscriptions there is something to remind of, each under the name to show. Reading them
     * from the database also keeps the copy as it should be.
     */
    private suspend fun reminding(): List<Subscription> {
        val current = settings.settings.first()
        val password = passwordOn()
        // Before setup there is nothing to read, and reading would make a database.
        if (!current.setupDone || (password && !current.lockedReminders)) {
            copy.erase()
            // Whatever is showing says what is no longer to be said.
            notifications.activeNotifications
                .filter { it.notification.channelId == CHANNEL }
                .forEach { notifications.cancel(it.tag, it.id) }
            return emptyList()
        }
        if (!password) copy.erase()
        if (password && !ledger.isOpen) return copy.read()
        val found = try {
            ledger.allSubscriptions()
                .filter { it.remindDays != null && !it.paused }
                .map { it.forReminding(it.name.ifEmpty { ledger.categoryName(it.categoryId) }) }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // Locking, or changing the lock, closes the database, perhaps while it is being read.
            if (ledger.isOpen) throw error
            return copy.read()
        }
        if (password) copy.write(found)
        return found
    }

    /** Takes down the reminder of one that has been paid, skipped, paused or deleted. */
    fun dismiss(id: String) = notifications.cancel(id, 0)

    /** Drops the sealed copy and any reminder still showing, as when the app is erased. */
    fun eraseCopy() {
        copy.erase()
        notifications.activeNotifications
            .filter { it.notification.channelId == CHANNEL }
            .forEach { notifications.cancel(it.tag, it.id) }
    }

    private suspend fun book(subscriptions: List<Subscription>) {
        val operation = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMIND),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val day = today()
        // Today's still go out while one is unsaid and can be shown: else an alarm would ring for
        // nothing, over and over.
        val said = said(subscriptions, day)
        val unsaid = canShow() && subscriptions.any { day in it.reminderDays() && key(it, day) !in said }
        val next = subscriptions.nextReminder(if (unsaid) day else day.plusDays(1))
        if (next == null) {
            alarms.cancel(operation)
        } else {
            // A time already past goes off right away: today's reminder, set up this afternoon.
            val at = next.atTime(AT).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
        }
    }

    /** False while notifications are off, for Qashy or for reminders. */
    private fun canShow() = allowed() && remindersAllowed(context)

    /** False when it could not be shown, so that it is not counted as said. */
    private fun show(subscription: Subscription, day: LocalDate): Boolean {
        if (!canShow()) return false
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.reminders), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val amount = formatMoney(subscription.priceMinor, subscription.currency)
        val left = daysUntil(day, subscription.due)
        val text = when (left) {
            0 -> context.getString(R.string.due_today_notice, amount)
            1 -> context.getString(R.string.due_tomorrow_notice, amount)
            else -> context.getString(R.string.due_in_notice, amount, left)
        }
        notifications.notify(
            subscription.id,
            0,
            android.app.Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_reminder)
                .setContentTitle(subscription.name.ifEmpty { uncategorized.name })
                .setContentText(text)
                .setContentIntent(context.opening(AppRequest.Subs))
                .setAutoCancel(true)
                .addExtras(Bundle().apply { putLong(DUE, subscription.due.toEpochDay()) })
                .setVisibility(android.app.Notification.VISIBILITY_PRIVATE)
                .build(),
        )
        return true
    }
}
