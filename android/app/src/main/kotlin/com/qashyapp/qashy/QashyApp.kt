package com.qashyapp.qashy

import android.app.Application
import android.content.Context
import com.qashyapp.qashy.data.SettingsStore

/** Every shared part of the app is created here and handed to whoever needs it. */
class AppContainer(context: Context) {
    val settings = SettingsStore(context)
}

class QashyApp : Application() {
    val container by lazy { AppContainer(this) }
}
