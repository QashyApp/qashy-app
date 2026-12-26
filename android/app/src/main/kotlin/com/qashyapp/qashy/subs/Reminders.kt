package com.qashyapp.qashy.subs

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.qashyapp.qashy.MainActivity
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.db.Subscription
import com.qashyapp.qashy.money.formatMoney
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** When in the day reminders go out. Android may run a little late to save battery. */
private val AT = LocalTime.of(9, 0)
private const val CHANNEL = "reminders"
const val ACTION_REMIND = "com.qashyapp.qashy.REMIND"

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
) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)

    /** Booking and showing take turns, so a day is never shown twice. */
    private val turn = Mutex()

    /** Books the next reminder, or takes the alarm down when there is none to come. */
    suspend fun schedule() = turn.withLock { book(reminding()) }

    /** Shows what is to be said today, then books the next. */
    suspend fun fire() = turn.withLock {
        val subscriptions = reminding()
        val day = today()
        if ((settings.settings.first().remindedDay ?: Long.MIN_VALUE) < day.toEpochDay()) {
            val now = subscriptions.filter { day in it.reminderDays() }
            if (now.isNotEmpty()) {
                now.forEach { show(it, day) }
                settings.setRemindedDay(day.toEpochDay())
            }
        }
        book(subscriptions)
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
            notifications.cancelAll()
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

    private suspend fun book(subscriptions: List<Subscription>) {
        val operation = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMIND),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val day = today()
        val reminded = settings.settings.first().remindedDay
        val from = if (reminded != null && reminded >= day.toEpochDay()) day.plusDays(1) else day
        val next = subscriptions.nextReminder(from)
        if (next == null) {
            alarms.cancel(operation)
        } else {
            // A time already past goes off right away: today's reminder, set up this afternoon.
            val at = next.atTime(AT).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
        }
    }

    private suspend fun show(subscription: Subscription, day: LocalDate) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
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
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        notifications.notify(
            subscription.id,
            0,
            android.app.Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_reminder)
                .setContentTitle(subscription.name)
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setVisibility(android.app.Notification.VISIBILITY_PRIVATE)
                .build(),
        )
    }
}
