package com.qashyapp.qashy.widget

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.util.SizeF
import android.widget.ImageView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.qashyapp.qashy.R
import com.qashyapp.qashy.Sandbox
import com.qashyapp.qashy.budget.Plan
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.data.SealedFile
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.db.DatabaseFile
import com.qashyapp.qashy.db.Expense
import com.qashyapp.qashy.db.Subscription
import com.qashyapp.qashy.lock.Argon2Hasher
import com.qashyapp.qashy.lock.DeviceKey
import com.qashyapp.qashy.lock.KeyVault
import com.qashyapp.qashy.lock.Locker
import com.qashyapp.qashy.logo.Art
import com.qashyapp.qashy.logo.LogoLibrary
import com.qashyapp.qashy.rates.Rates
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The widgets from start to finish, held by the test the way a home screen holds them. */
@RunWith(AndroidJUnit4::class)
class WidgetsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext
    private val context = Sandbox(app)
    private val settings = SettingsStore(context)
    private val locker = Locker(context, DatabaseFile(context), KeyVault(Argon2Hasher()), DeviceKey("test"))
    private val ledger = Ledger(locker)
    private val kept = SealedFile(context, "widgets", "test-widgets")
    private val widgets = Widgets(
        context,
        ledger,
        settings,
        Rates({ locker.database().rates() }, { _, _, _ -> null }),
        Art(LogoLibrary { context.assets.open("logos.bin") }, ledger::image),
        { locker.passwordOn.value },
        copy = kept,
    )
    private val copy = File(context.noBackupFilesDir, "widgets")
    private val manager = AppWidgetManager.getInstance(app)
    private val host = AppWidgetHost(app, 1)

    @Before
    fun setUp() {
        shell("appwidget grantbind --package ${app.packageName}")
        instrumentation.runOnMainSync { host.startListening() }
        runBlocking { settings.clear() }
    }

    @After
    fun cleanUp() {
        host.deleteHost()
        shell("appwidget revokebind --package ${app.packageName}")
        runBlocking {
            settings.clear()
            kept.erase()
            locker.erase()
        }
        context.root.deleteRecursively()
    }

    @Test
    fun aPasswordKeepsWidgetsClosedUnlessTheyAreLetIn() = runBlocking {
        settings.finishSetup("ILS", biometricLock = false, lockedReminders = true, lockedWidgets = false)
        ledger.open(listOf("Food" to "icon:restaurant"))
        val food = ledger.categories.first().single().id
        val today = LocalDate.now().toEpochDay()
        ledger.saveBudget(Plan(Budget("b", 300_000, "month", 1, 1)))
        ledger.save(Expense("e", food, "", null, 152_000, "ILS", 152_000, null, false, today, 1, 1))
        ledger.saveSubscription(
            Subscription("s", food, "Netflix", null, "ILS", 5_490, "month", 1, today, 0, false, null, null, 1, 1),
        )

        val budget = place(BudgetWidget::class.java)
        val subs = place(SubsWidget::class.java)
        budget.says("1,480")
        subs.says("Netflix")
        // Without a password there is nothing to keep outside one.
        assertFalse(copy.exists())

        locker.setPassword("correct horse")
        budget.says("locked")
        subs.says("locked")
        assertFalse(copy.exists())

        settings.setLockedWidgets(true)
        budget.says("1,480")
        assertTrue(copy.exists())
        assertFalse("Netflix" in copy.readBytes().decodeToString())

        locker.lock()
        budget.says("1,480")
        subs.says("Netflix")

        locker.unlock("correct horse")
        ledger.deleteSubscription("s")
        subs.says("No subscriptions")
        locker.lock()
        // Deleted is deleted: the copy has moved on too.
        subs.says("No subscriptions")

        settings.setLockedWidgets(false)
        budget.says("locked")
        assertFalse(copy.exists())
    }

    @Test
    fun aWidgetThatFollowsThePhoneShowsOnItsHomeScreen() = runBlocking {
        settings.finishSetup("ILS", biometricLock = false, lockedReminders = true, lockedWidgets = false)
        settings.setTheme(ThemeMode.System)
        settings.setAccent(Accent.Wallpaper, null)
        ledger.open(listOf("Food" to "icon:restaurant"))
        val food = ledger.categories.first().single().id
        val today = LocalDate.now().toEpochDay()
        ledger.saveSubscription(
            Subscription("s", food, "Netflix", null, "ILS", 5_490, "month", 1, today, 0, false, null, null, 1, 1),
        )

        val subs = place(SubsWidget::class.java)

        // The light and dark pictures travel together, and the phone picks one.
        subs.says("Netflix")
        instrumentation.runOnMainSync { assertNotNull(subs.findViewById<ImageView>(R.id.picture).drawable) }
    }

    @Test
    fun theLookCanBePickedForAPlacedWidgetOnly() {
        val id = place(BudgetWidget::class.java).appWidgetId

        val shown = lookAt(id)
        instrumentation.runOnMainSync { assertFalse(shown.isFinishing) }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync { shown.finish() }

        val stray = lookAt(id + 999)
        instrumentation.runOnMainSync { assertTrue(stray.isFinishing) }
    }

    /** Opens the look screen as a long press would. A first screen can take minutes on a slow virtual phone. */
    private fun lookAt(id: Int): Activity {
        val monitor = instrumentation.addMonitor(LookActivity::class.java.name, null, false)
        app.startActivity(
            Intent(app, LookActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
        )
        val activity = instrumentation.waitForMonitorWithTimeout(monitor, 300_000)
        instrumentation.removeMonitor(monitor)
        return checkNotNull(activity) { "The look screen didn't open" }
    }

    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .use { it.readBytes() }
    }

    private fun place(widget: Class<*>): AppWidgetHostView {
        val id = host.allocateAppWidgetId()
        val sizes = Bundle().apply {
            putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(320f, 160f), SizeF(180f, 200f)))
        }
        assertTrue(manager.bindAppWidgetIdIfAllowed(id, ComponentName(app, widget), sizes))
        lateinit var view: AppWidgetHostView
        instrumentation.runOnMainSync {
            view = host.createView(app, id, manager.getAppWidgetInfo(id))
            view.updateAppWidgetSize(Bundle(), listOf(SizeF(320f, 160f)))
        }
        return view
    }

    /** Waits for the widget to tell a screen reader [expected]. */
    private suspend fun AppWidgetHostView.says(expected: String) {
        var said = ""
        repeat(120) {
            widgets.refresh()
            delay(500)
            instrumentation.runOnMainSync { said = findViewById<ImageView>(R.id.picture)?.contentDescription?.toString().orEmpty() }
            if (said.contains(expected, ignoreCase = true)) return
        }
        fail("Expected \"$expected\", but it said \"$said\"")
    }
}
