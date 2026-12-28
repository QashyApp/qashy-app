package com.qashyapp.qashy.subs

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.qashyapp.qashy.Sandbox
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.db.DatabaseFile
import com.qashyapp.qashy.db.Subscription
import com.qashyapp.qashy.lock.Argon2Hasher
import com.qashyapp.qashy.lock.DeviceKey
import com.qashyapp.qashy.lock.KeyVault
import com.qashyapp.qashy.lock.Locker
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** A reminder from start to finish, with the database open and with a password keeping it closed. */
@RunWith(AndroidJUnit4::class)
class RemindersTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = Sandbox(instrumentation.targetContext)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val settings = SettingsStore(context)
    private val locker = Locker(context, DatabaseFile(context), KeyVault(Argon2Hasher()), DeviceKey("test"))
    private val ledger = Ledger(locker)
    private var allowed = true
    private val reminders = Reminders(
        context,
        ledger,
        settings,
        ReminderCopy(context, "test-reminders"),
        { locker.passwordOn.value },
        allowed = { allowed },
    )
    private val copy = File(context.noBackupFilesDir, "reminders")

    @Before
    fun setUp() {
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        notifications.cancelAll()
        runBlocking { settings.clear() }
    }

    @After
    fun cleanUp() {
        notifications.cancelAll()
        runBlocking {
            settings.clear()
            // Takes down the alarm, and the key of the copy.
            reminders.schedule()
            locker.erase()
        }
        context.root.deleteRecursively()
    }

    @Test
    fun aReminderComesFromTheCopyWhileTheDatabaseIsLocked() = runBlocking {
        settings.finishSetup("ILS", biometricLock = false, lockedReminders = true, lockedWidgets = false)
        ledger.open(listOf("Food" to "icon:restaurant"))
        val food = ledger.categories.first().single().id
        val today = LocalDate.now().toEpochDay()
        ledger.saveSubscription(Subscription("s", food, "", null, "ILS", 5_000, "month", 1, today, 0, false, 3, null, 1, 1))
        locker.setPassword("correct horse")
        reminders.schedule()
        assertTrue(copy.exists())
        locker.lock()

        reminders.fire()

        // Unnamed, so it goes by its category.
        assertEquals(listOf("Food"), shown())
        notifications.cancelAll()
        // Once a day is enough.
        reminders.fire()
        assertEquals(emptyList<String>(), shown(wait = false))

        settings.setLockedReminders(false)
        reminders.schedule()
        assertFalse(copy.exists())
    }

    @Test
    fun anUnpaidChargeDoesNotSilenceTheNext() = runBlocking {
        settings.finishSetup("ILS", biometricLock = false, lockedReminders = true, lockedWidgets = false)
        ledger.open(listOf("Food" to "icon:restaurant"))
        val food = ledger.categories.first().single().id
        val lastWeek = LocalDate.now().toEpochDay() - 7
        ledger.saveSubscription(Subscription("s", food, "Gym", null, "ILS", 5_000, "week", 1, lastWeek, 0, false, 3, null, 1, 1))
        locker.setPassword("correct horse")
        reminders.schedule()
        locker.lock()

        // Last week's was never paid, and this week's is due today.
        reminders.fire()

        assertEquals(listOf("Gym"), shown())
        // What is kept for later is still the unpaid one.
        assertEquals(lastWeek, ReminderCopy(context, "test-reminders").read().single().due.toEpochDay())
    }

    @Test
    fun aReminderAlreadyOutDoesNotHoldBackAnother() = runBlocking {
        settings.finishSetup("ILS", biometricLock = false, lockedReminders = true, lockedWidgets = false)
        ledger.open(listOf("Food" to "icon:restaurant"))
        val food = ledger.categories.first().single().id
        val today = LocalDate.now().toEpochDay()
        fun sub(name: String) =
            Subscription(name, food, name, null, "ILS", 5_000, "month", 1, today, 0, false, 3, null, 1, 1)
        ledger.saveSubscription(sub("First"))
        reminders.fire()
        assertEquals(listOf("First"), shown())
        clear()

        // Added later the same day, after the first has gone out.
        ledger.saveSubscription(sub("Second"))
        reminders.fire()
        assertEquals(listOf("Second"), shown())
        clear()
        reminders.fire()
        assertEquals(emptyList<String>(), shown(wait = false))
    }

    @Test
    fun aReminderThatCannotBeShownIsNotCountedAsSaid() = runBlocking {
        settings.finishSetup("ILS", biometricLock = false, lockedReminders = true, lockedWidgets = false)
        ledger.open(listOf("Food" to "icon:restaurant"))
        val food = ledger.categories.first().single().id
        val today = LocalDate.now().toEpochDay()
        ledger.saveSubscription(Subscription("s", food, "Rent", null, "ILS", 5_000, "month", 1, today, 0, false, 3, null, 1, 1))

        // Notifications are off.
        allowed = false
        reminders.fire()
        assertEquals(emptyList<String>(), shown(wait = false))
        assertEquals(emptySet<String>(), settings.settings.first().reminded)

        // Turned on later the same day, it still comes.
        allowed = true
        reminders.fire()
        assertEquals(listOf("Rent"), shown())
    }

    @Test
    fun aReminderGoesOnceItsChargeIsSettledElsewhere() = runBlocking {
        settings.finishSetup("ILS", biometricLock = false, lockedReminders = true, lockedWidgets = false)
        ledger.open(listOf("Food" to "icon:restaurant"))
        val food = ledger.categories.first().single().id
        val today = LocalDate.now().toEpochDay()
        val sub = Subscription("s", food, "Rent", null, "ILS", 5_000, "month", 1, today, 0, false, 3, null, 1, 1)
        ledger.saveSubscription(sub)
        reminders.fire()
        assertEquals(listOf("Rent"), shown())

        // Another price is still the same charge.
        ledger.saveSubscription(sub.copy(priceMinor = 6_000))
        reminders.schedule()
        assertEquals(listOf("Rent"), shown(wait = false))

        // As when another phone's payment arrives.
        ledger.saveSubscription(sub.copy(settled = 1))
        reminders.schedule()
        assertEquals(emptyList<String>(), shown(wait = false))
    }

    private suspend fun clear() {
        notifications.cancelAll()
        while (notifications.activeNotifications.isNotEmpty()) delay(100)
    }

    /** The titles of what is showing. Posting takes a moment, more on a slow phone. */
    private suspend fun shown(wait: Boolean = true): List<String> {
        var tries = if (wait) 300 else 10
        while (tries-- > 0 && !(wait && notifications.activeNotifications.isNotEmpty())) delay(100)
        return notifications.activeNotifications.map { it.notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString() }
    }
}
