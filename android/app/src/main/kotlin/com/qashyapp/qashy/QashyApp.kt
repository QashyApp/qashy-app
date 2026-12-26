package com.qashyapp.qashy

import android.app.Application
import android.content.Context
import com.qashyapp.qashy.backup.BackupFile
import com.qashyapp.qashy.backup.Backups
import com.qashyapp.qashy.backup.Documents
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.db.DatabaseFile
import com.qashyapp.qashy.lock.Argon2Hasher
import com.qashyapp.qashy.lock.Gate
import com.qashyapp.qashy.lock.KeyVault
import com.qashyapp.qashy.lock.Locker
import com.qashyapp.qashy.logo.Art
import com.qashyapp.qashy.logo.LogoLibrary
import com.qashyapp.qashy.rates.Rates
import com.qashyapp.qashy.subs.ReminderCopy
import com.qashyapp.qashy.subs.Reminders
import com.qashyapp.qashy.widget.Widgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/** Every shared part of the app is created here and handed to whoever needs it. */
class AppContainer(context: Context) {
    /** For work that belongs to no screen. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val settings = SettingsStore(context)
    val locker = Locker(context, DatabaseFile(context), KeyVault(Argon2Hasher()))
    val gate = Gate({ locker.passwordOn.value }, locker::lock, scope)
    val ledger = Ledger(locker)
    val backups = Backups(locker, ledger, settings, BackupFile(Argon2Hasher()))
    val documents = Documents(context.contentResolver)
    val art = Art(LogoLibrary { context.assets.open("logos.bin") }, ledger::image)
    val rates = Rates({ locker.database().rates() })
    val reminders = Reminders(context, ledger, settings, ReminderCopy(context), { locker.passwordOn.value })
    val widgets = Widgets(context, ledger, settings, rates, art, { locker.passwordOn.value })

    init {
        scope.launch { locker.opened.collect { if (it == null) art.forgetOwn() } }
        // Reminders follow whatever they are made from, the first time as soon as the app starts.
        // Nothing arrives from a closed database, so the alarm booked before stays.
        scope.launch {
            merge(
                locker.passwordOn,
                settings.settings.map { it.setupDone to it.lockedReminders }.distinctUntilChanged(),
                ledger.subscriptions,
                ledger.categories,
            ).conflate().collect { reminders.schedule() }
        }
        // Widgets follow what they show in the same way.
        scope.launch {
            merge(
                locker.passwordOn,
                settings.settings.map {
                    listOf(it.setupDone, it.currency, it.theme, it.accent, it.homeBudget, it.budgetLook, it.lockedWidgets, it.widgetLooks)
                }.distinctUntilChanged(),
                ledger.budgets,
                ledger.totals,
                ledger.subscriptions,
                ledger.categories,
            ).conflate().collect { widgets.refresh() }
        }
    }

    /** For work that must finish though no screen is there, as when Android wakes a receiver. */
    fun inBackground(work: suspend () -> Unit) {
        scope.launch { work() }
    }

    /** Set when setup ends on "Add your first expense", and read once by Home. */
    var addFirstExpense = false

    /** What a widget's tap asked for, until the app has shown it. */
    val request = MutableStateFlow<AppRequest?>(null)
}

class QashyApp : Application() {
    val container by lazy { AppContainer(this) }
}
