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

class MainActivity : ComponentActivity() {

    private val container get() = (application as QashyApp).container

    private val viewModel: AppViewModel by viewModels {
        viewModelFactory { initializer { AppViewModel(container.settings) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        holdSplashUntil { viewModel.settings.value != null }
        setContent { QashyRoot(container, viewModel) }
    }

    /** Keeps the splash screen up until the saved theme is known, so nothing flashes. */
    private fun holdSplashUntil(ready: () -> Boolean) {
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean = ready().also { done ->
                if (done) content.viewTreeObserver.removeOnPreDrawListener(this)
            }
        })
    }
}
