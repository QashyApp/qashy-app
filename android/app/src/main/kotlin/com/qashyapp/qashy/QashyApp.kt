package com.qashyapp.qashy

import android.app.Application
import android.content.Context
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Every shared part of the app is created here and handed to whoever needs it. */
class AppContainer(context: Context) {
    /** For work that belongs to no screen. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val settings = SettingsStore(context)
    val locker = Locker(context, DatabaseFile(context), KeyVault(Argon2Hasher()))
    val gate = Gate({ locker.passwordOn.value }, locker::lock, scope)
    val ledger = Ledger(locker)
    val art = Art(LogoLibrary { context.assets.open("logos.bin") }, ledger::image)
    val rates = Rates({ locker.database().rates() })

    init {
        scope.launch { locker.opened.collect { if (it == null) art.forgetOwn() } }
    }

    /** Set when setup ends on "Add your first expense", and read once by Home. */
    var addFirstExpense = false
}

class QashyApp : Application() {
    val container by lazy { AppContainer(this) }
}
