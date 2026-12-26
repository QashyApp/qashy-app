package com.qashyapp.qashy

import android.app.Application
import android.content.Context
import androidx.annotation.RequiresApi
import com.qashyapp.qashy.backup.BackupFile
import com.qashyapp.qashy.backup.Backups
import com.qashyapp.qashy.backup.Documents
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.data.SHARED_CURRENCY
import com.qashyapp.qashy.data.SHARED_HISTORY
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
import com.qashyapp.qashy.sync.SYNC_ANDROID
import com.qashyapp.qashy.sync.SyncHub
import com.qashyapp.qashy.sync.SyncJob
import com.qashyapp.qashy.sync.SyncService
import com.qashyapp.qashy.widget.Widgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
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

    /** Only used where Android is new enough to sync. */
    @delegate:RequiresApi(SYNC_ANDROID)
    val sync by lazy { SyncHub(context, locker, ledger) }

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
        scope.launch {
            settings.settings.map { it.backgroundSync }.distinctUntilChanged().collect { SyncJob.schedule(context, it) }
        }
        scope.launch {
            settings.settings.map { it.instantSync }.distinctUntilChanged().collect { if (!it) SyncService.set(context, false) }
        }
        // A group that has ended leaves nothing to stay ready for.
        scope.launch {
            ledger.members.map { it.isEmpty() }.distinctUntilChanged().filter { it }.collect {
                settings.setBackgroundSync(false)
                settings.setInstantSync(false)
            }
        }
        // What the sync group holds in common wins over what this phone had.
        scope.launch { ledger.sharedSettings.collect { shared -> follow(shared.associate { it.name to it.value }) } }
    }

    private suspend fun follow(shared: Map<String, String>) {
        val here = settings.settings.first()
        shared[SHARED_CURRENCY]?.let { if (it != here.currency) settings.setCurrency(it) }
        shared[SHARED_HISTORY]?.toBoolean()?.let { on ->
            if (on != here.preserveHistory) {
                settings.setPreserveHistory(on)
                if (!on && ledger.isOpen) ledger.forgetLimits()
            }
        }
    }

    /** Opens the records for a sync in the background. A password keeps them shut. */
    suspend fun openForSync(): Boolean {
        if (locker.opened.value != null) return true
        if (locker.passwordOn.value || !settings.settings.first().setupDone) return false
        locker.database()
        return true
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
