package com.qashyapp.qashy

import android.app.Application
import android.content.Context
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.db.DatabaseFile
import com.qashyapp.qashy.lock.Argon2Hasher
import com.qashyapp.qashy.lock.Gate
import com.qashyapp.qashy.lock.KeyVault
import com.qashyapp.qashy.lock.Locker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Every shared part of the app is created here and handed to whoever needs it. */
class AppContainer(context: Context) {
    /** For work that belongs to no screen. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val settings = SettingsStore(context)
    val locker = Locker(context, DatabaseFile(context), KeyVault(Argon2Hasher()))
    val gate = Gate({ locker.passwordOn.value }, locker::lock, scope)
}

class QashyApp : Application() {
    val container by lazy { AppContainer(this) }
}
