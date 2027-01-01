package com.qashyapp.qashy

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.qashyapp.qashy.data.paints
import com.qashyapp.qashy.backup.BackupFile
import com.qashyapp.qashy.backup.Backups
import com.qashyapp.qashy.backup.Documents
import com.qashyapp.qashy.backup.finishRestore
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.data.SHARED_CURRENCY
import com.qashyapp.qashy.data.SHARED_HISTORY
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.db.DatabaseFile
import com.qashyapp.qashy.db.QashyDatabase
import com.qashyapp.qashy.lock.Argon2Hasher
import com.qashyapp.qashy.lock.Biometrics
import com.qashyapp.qashy.lock.Gate
import com.qashyapp.qashy.lock.KeyVault
import com.qashyapp.qashy.lock.Locker
import com.qashyapp.qashy.logo.Art
import com.qashyapp.qashy.logo.LogoLibrary
import com.qashyapp.qashy.rates.Rates
import com.qashyapp.qashy.subs.ReminderCopy
import com.qashyapp.qashy.subs.Reminders
import com.qashyapp.qashy.sync.Identity
import com.qashyapp.qashy.sync.SyncHub
import com.qashyapp.qashy.sync.SyncJob
import com.qashyapp.qashy.sync.SyncService
import com.qashyapp.qashy.sync.SyncStore
import com.qashyapp.qashy.ui.noticeMillis
import com.qashyapp.qashy.widget.Widgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.view.accessibility.AccessibilityManager

/** Every shared part of the app is created here and handed to whoever needs it. */
class AppContainer(context: Context) {
    /** For work that belongs to no screen. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val settings = SettingsStore(context)
    val locker = Locker(context, DatabaseFile(context), KeyVault(Argon2Hasher()), opening = ::opening)

    /** True while records are here without the settings they were kept with: see [prepare]. */
    var damaged by mutableStateOf(false)
        private set

    val gate = Gate({ locker.passwordOn.value }, locker::lock, scope, unsure = { damaged })
    val ledger = Ledger(locker)
    val backups = Backups(locker, ledger, settings, BackupFile(Argon2Hasher()))
    val documents = Documents(context.contentResolver)
    val art = Art(LogoLibrary { context.assets.open("logos.bin") }, ledger::image)
    val rates = Rates({ locker.database().rates() })
    val reminders = Reminders(context, ledger, settings, ReminderCopy(context), { locker.passwordOn.value })
    val widgets = Widgets(context, ledger, settings, rates, art, { locker.passwordOn.value })

    val sync by lazy { SyncHub(context, locker, ledger, ::lockIfDue) }

    /** One prompt helper for the process: a turned phone gets a new activity, not a new helper. */
    private var heldBiometrics: Biometrics? = null

    fun biometrics(activity: Activity): Biometrics {
        val held = heldBiometrics
        if (held != null) {
            held.attach(activity)
            return held
        }
        return Biometrics(activity, gate).also { heldBiometrics = it }
    }

    init {
        scope.launch {
            combine(settings.settings, locker.passwordOn) { saved, _ -> saved }.collect { gate.follow(it) }
        }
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
                    listOf(
                        it.setupDone, it.currency, it.theme, it.paints, it.homeBudget, it.budgetLook, it.lockedWidgets,
                        it.widgetLooks, it.look.style, it.look.clarity, it.look.edges,
                    )
                }.distinctUntilChanged(),
                ledger.budgets,
                ledger.totals,
                ledger.subscriptions,
                ledger.categories,
                // Saved again unchanged, a rate is no news: a redraw that asks for one must not go round.
                ledger.rates.distinctUntilChanged(),
            ).conflate().collect { widgets.refresh() }
        }
        scope.launch {
            settings.settings.map { it.backgroundSync }.distinctUntilChanged().collect { SyncJob.schedule(context, it) }
        }
        scope.launch {
            settings.settings.map { it.instantSync }.distinctUntilChanged().collect { if (!it) SyncService.set(context, false) }
        }
        // A group that has ended leaves nothing to stay ready for, and a new one ends the reminder
        // that this phone had left one behind.
        scope.launch {
            ledger.members.map { it.isEmpty() }.distinctUntilChanged().collect { alone ->
                if (alone) {
                    settings.setBackgroundSync(false)
                    settings.setInstantSync(false)
                } else {
                    settings.setPairAgain(false)
                }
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

    /** Run on every opening of the records, before anything sees them. */
    private suspend fun opening(database: QashyDatabase) {
        finishRestore(database, settings)
        // Records moved over from another phone keep its group, but not the key it was joined with.
        if (database.sync().members().isNotEmpty()) {
            // A key store that can't answer now proves nothing.
            val key = runCatching { Identity().publicKey().encoded }.getOrNull()
            if (key == null) {
                // The store could not answer: ask to pair again rather than skip the check.
                settings.setPairAgain(true)
                return
            }
            if (SyncStore(database, "").forgetUnlessMine(key)) settings.setPairAgain(true)
        }
    }

    /**
     * Run before anything is shown. It tells a new install apart from one whose settings are lost,
     * so that records are never shown, or set up over, without a check.
     */
    suspend fun prepare() {
        if (settings.settings.first().setupDone) {
            settings.noteSetUp()
            return
        }
        // A restore cut off during setup finishes as the records open, and finishes setup with it.
        if (!locker.passwordOn.value && locker.hasRecords) runCatching { locker.database() }
        damaged = !settings.settings.first().setupDone &&
            (settings.wasSetUp || locker.passwordOn.value || settings.unreadable)
    }

    /** Lost settings have been replaced. */
    fun recovered() {
        damaged = false
    }

    /** Everything goes, so that the app starts as on a new phone. */
    suspend fun erase() {
        // Settings first: with setup undone, nothing reads or remakes the data.
        settings.clear()
        locker.erase()
        settings.forgetSetUp()
        // The key this phone synced with goes too.
        Identity().erase()
        reminders.eraseCopy()
        widgets.eraseCopy()
        damaged = false
        addFirstExpense = false
        request.value = null
    }

    /** Shuts a password's records once their time is up, which a frozen app's timer may miss. */
    suspend fun lockIfDue() {
        withContext(Dispatchers.Main.immediate) { gate.expire() }?.join()
    }

    /** Opens the records for a sync in the background. A password keeps them shut. */
    suspend fun openForSync(): Boolean {
        lockIfDue()
        if (locker.opened.value != null) return true
        if (locker.passwordOn.value || !settings.settings.first().setupDone) return false
        locker.database()
        return true
    }

    /** For work that must finish though no screen is there, as when Android wakes a receiver. */
    fun inBackground(work: suspend () -> Unit) {
        scope.launch {
            lockIfDue()
            work()
        }
    }

    /** Set when setup ends on "Add your first expense", and read once by Home. */
    var addFirstExpense = false

    /** What a widget's tap asked for, until the app has shown it. */
    val request = MutableStateFlow<AppRequest?>(null)
}

class QashyApp : Application() {
    val container by lazy { AppContainer(this) }

    private var phone: List<Any> = emptyList()

    override fun onCreate() {
        super.onCreate()
        phone = phoneLook(resources.configuration)
        val accessibility = getSystemService(AccessibilityManager::class.java)
        noticeMillis = { plain, tappable ->
            val holds = AccessibilityManager.FLAG_CONTENT_TEXT or if (tappable) AccessibilityManager.FLAG_CONTENT_CONTROLS else 0
            accessibility.getRecommendedTimeoutMillis(plain.toInt(), holds).toLong()
        }
    }

    /** Widgets follow the phone's dark theme, wallpaper, text size and language, and are redrawn when those change. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val now = phoneLook(newConfig)
        if (now == phone) return
        phone = now
        container.inBackground { container.widgets.refresh() }
    }

    private fun phoneLook(configuration: Configuration): List<Any> = listOf(
        configuration.isNightModeActive,
        configuration.fontScale,
        configuration.densityDpi,
        configuration.locales,
        getColor(android.R.color.system_accent1_500),
        getColor(android.R.color.system_neutral1_500),
    )
}
