package com.qashyapp.qashy

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.setup.SetupScreen
import com.qashyapp.qashy.setup.SetupViewModel
import com.qashyapp.qashy.shell.MainShell
import com.qashyapp.qashy.theme.QashyTheme

@Composable
fun QashyRoot(container: AppContainer, app: AppViewModel) {
    val state by app.settings.collectAsStateWithLifecycle()
    val settings = state ?: return

    SystemBars(settings.theme)
    QashyTheme(settings.theme, settings.accent) {
        Surface(Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = settings.setupDone,
                transitionSpec = {
                    (fadeIn(tween(350)) + scaleIn(tween(350), initialScale = 0.96f)) togetherWith fadeOut(tween(150))
                },
                label = "setup",
            ) { done ->
                if (done) {
                    MainShell(settings, app::setTheme, app::setAccent)
                } else {
                    SetupScreen(viewModel { SetupViewModel(container.settings) })
                }
            }
        }
    }
}

/** Matches the status bar icons, and the next launch's splash screen, to the chosen theme. */
@Composable
private fun SystemBars(theme: ThemeMode) {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    LaunchedEffect(theme) {
        val dark = theme == ThemeMode.Dark
        val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
        activity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        activity.splashScreen.setSplashScreenTheme(if (dark) R.style.Theme_Qashy else R.style.Theme_Qashy_Light)
    }
}
