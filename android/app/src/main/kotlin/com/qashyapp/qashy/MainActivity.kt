package com.qashyapp.qashy

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.savedstate.SavedStateRegistry
import com.qashyapp.qashy.lock.Biometrics
import com.qashyapp.qashy.sync.SyncService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val container get() = (application as QashyApp).container

    private val viewModel: AppViewModel by viewModels {
        viewModelFactory {
            initializer { AppViewModel(container.settings, container.gate, container::prepare, container::erase) }
        }
    }

    private lateinit var biometrics: Biometrics

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            // A screen reopened from the recent apps was already asked.
            if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) ask(intent)
        } else {
            // The process may have gone while a request waited behind the lock; one already shown is gone.
            container.request.value = AppRequest.named(savedInstanceState.getString(REQUEST))
        }
        val restoredDrafts = savedStateRegistry.consumeRestoredStateForKey(DRAFTS)
        val model = viewModel
        model.attach(restoredDrafts)
        savedStateRegistry.registerSavedStateProvider(DRAFTS, object : SavedStateRegistry.SavedStateProvider {
            override fun saveState(): Bundle = model.saveState()
        })
        enableEdgeToEdge()
        holdSplashUntil { viewModel.settings.value != null && container.gate.locked != null }
        biometrics = container.biometrics(this)
        setContent { QashyRoot(container, viewModel, biometrics) }
        syncWhileShown()
    }

    /** The group's phones hear of changes within moments while Qashy is on screen. */
    private fun syncWhileShown() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Android may have stopped it, as after closing Qashy by force.
                if (container.settings.settings.first().instantSync) SyncService.set(this@MainActivity, true)
                container.sync.keepRunning()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        ask(intent)
    }

    private fun ask(intent: Intent) {
        // Opened plainly, the app forgets what a widget asked for before.
        container.request.value = AppRequest.of(intent.action)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        container.request.value?.let { outState.putString(REQUEST, it.name) }
    }

    override fun onStart() {
        super.onStart()
        container.gate.comeBack()
        // Notifications may just have been allowed, which brings today's reminders out.
        container.inBackground { container.reminders.schedule() }
    }

    override fun onStop() {
        // Turning the phone rebuilds the screen without anyone leaving.
        if (!isChangingConfigurations) {
            container.gate.leave()
            // Catches what nothing else announces, such as an exchange rate that has just arrived.
            container.inBackground { container.widgets.refresh() }
        }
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

    private companion object {
        const val REQUEST = "request"
        const val DRAFTS = "drafts"
    }
}
