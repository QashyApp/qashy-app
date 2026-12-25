package com.qashyapp.qashy

import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.qashyapp.qashy.lock.Biometrics

class MainActivity : ComponentActivity() {

    private val container get() = (application as QashyApp).container

    private val viewModel: AppViewModel by viewModels {
        viewModelFactory { initializer { AppViewModel(container.settings, container.gate) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        holdSplashUntil { viewModel.settings.value != null && container.gate.locked != null }
        val biometrics = Biometrics(this, container.gate)
        setContent { QashyRoot(container, viewModel, biometrics) }
    }

    override fun onStart() {
        super.onStart()
        viewModel.settings.value?.let(container.gate::comeBack)
    }

    override fun onStop() {
        // Turning the phone rebuilds the screen without anyone leaving.
        if (!isChangingConfigurations) container.gate.leave()
        super.onStop()
    }

    /** Keeps the splash screen up until the theme and the lock are known, so nothing flashes. */
    private fun holdSplashUntil(ready: () -> Boolean) {
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean = ready().also { done ->
                if (done) content.viewTreeObserver.removeOnPreDrawListener(this)
            }
        })
    }
}
