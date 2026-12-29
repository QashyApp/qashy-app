package com.qashyapp.qashy

import com.qashyapp.qashy.ui.centered
import androidx.compose.foundation.layout.Box
import android.graphics.Color
import android.os.Build
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.Paints
import com.qashyapp.qashy.data.paints
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.lock.Biometrics
import com.qashyapp.qashy.lock.UnlockScreen
import com.qashyapp.qashy.logo.LocalArt
import com.qashyapp.qashy.settings.SecurityViewModel
import com.qashyapp.qashy.setup.RecoverScreen
import com.qashyapp.qashy.setup.OfferScreen
import com.qashyapp.qashy.setup.SetupScreen
import com.qashyapp.qashy.setup.SetupViewModel
import com.qashyapp.qashy.shell.MainShell
import com.qashyapp.qashy.sync.SYNC_ANDROID
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyTheme
import com.qashyapp.qashy.theme.ambient
import com.qashyapp.qashy.theme.isDark
import com.qashyapp.qashy.ui.LocalRecentCurrencies

private enum class Screen { Locked, Recover, Setup, Offer, Main }

@Composable
fun QashyRoot(container: AppContainer, app: AppViewModel, biometrics: Biometrics) {
    val state by app.settings.collectAsStateWithLifecycle()
    val settings = state ?: return
    val locked = container.gate.locked ?: return
    val passwordOn by container.locker.passwordOn.collectAsStateWithLifecycle()

    SystemBars(settings.theme, settings.paints)
    Privacy(
        hideRecents = settings.hideRecents ?: (passwordOn || settings.biometricLock || container.damaged),
        blockScreenshots = settings.blockScreenshots,
    )
    CompositionLocalProvider(
        LocalArt provides container.art,
        LocalRecentCurrencies provides container.ledger.recentCurrencies,
    ) {
    QashyTheme(settings.theme, settings.paints, settings.look) {
        Surface(Modifier.fillMaxSize()) {
            // Keeps the chosen tab through a lock.
            val kept = rememberSaveableStateHolder()
            val screen = when {
                locked -> Screen.Locked
                !settings.setupDone && container.damaged -> Screen.Recover
                !settings.setupDone -> Screen.Setup
                !settings.lookOffered -> Screen.Offer
                else -> Screen.Main
            }
            // A look tried in setup and not kept, say before restoring a backup, ends here.
            LaunchedEffect(screen == Screen.Main) { if (screen == Screen.Main) app.dropTried() }
            // The screens keep their state apart from the activity's, so that erasing can drop it.
            CompositionLocalProvider(LocalViewModelStoreOwner provides app.screens.owner) {
                AnimatedContent(
                    targetState = screen,
                    transitionSpec = {
                        if (targetState == Screen.Locked) {
                            // At once: nothing may be seen on its way out.
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            (fadeIn(tween(350)) + scaleIn(tween(350), initialScale = 0.96f)) togetherWith fadeOut(tween(150))
                        }
                    },
                    label = "screen",
                ) { shown ->
                    // Glass wants its lights behind it. The main screens bring their own.
                    val glass = Qashy.glass
                    val behind = if (glass == null || shown == Screen.Main) {
                        Modifier
                    } else {
                        Modifier.fillMaxSize().ambient(Qashy.colors.background, glass)
                    }
                    Box(behind, propagateMinConstraints = true) { when (shown) {
                        Screen.Locked -> UnlockScreen(
                            locker = container.locker,
                            gate = container.gate,
                            biometrics = biometrics,
                            onOpen = app::enter,
                            onErase = {
                                kept.removeState(Screen.Main)
                                app.erase()
                            },
                        )
                        Screen.Recover -> Box(Modifier.centered()) {
                            RecoverScreen(
                                locker = container.locker,
                                lostSettings = container.settings.wasSetUp,
                                screenLock = biometrics.hasScreenLock,
                                onContinue = { currency ->
                                    app.recover(
                                        currency,
                                        biometricLock = !passwordOn && biometrics.hasScreenLock,
                                        recovered = container::recovered,
                                    )
                                },
                            )
                        }
                        Screen.Setup -> Box(Modifier.centered()) {
                            SetupScreen(
                                viewModel {
                                    SetupViewModel(
                                        container.settings,
                                        container.locker,
                                        container.backups,
                                        container.documents,
                                        pairUp = if (Build.VERSION.SDK_INT >= SYNC_ANDROID) {
                                            { container.sync.pairing(fresh = true) { emptyMap() } }
                                        } else {
                                            null
                                        },
                                    ) {
                                        container.addFirstExpense = true
                                    }
                                },
                                biometrics,
                                settings,
                                app,
                            )
                        }
                        Screen.Offer -> Box(Modifier.centered()) { OfferScreen(settings, app) }
                        Screen.Main -> kept.SaveableStateProvider(Screen.Main) {
                            MainShell(
                                settings,
                                app::setTheme,
                                app::setAccent,
                                app::setBackground,
                                app::setLook,
                                app::setStartTab,
                                viewModel { SecurityViewModel(container.locker, container.settings) },
                                biometrics,
                                container,
                            )
                        }
                    } }
                }
            }
        }
    }
    }
}

/** What others may see of the app: its picture among recent apps, and screenshots. */
@Composable
private fun Privacy(hideRecents: Boolean, blockScreenshots: Boolean) {
    val activity = LocalActivity.current ?: return
    LaunchedEffect(hideRecents, blockScreenshots) {
        activity.setRecentsScreenshotEnabled(!hideRecents)
        if (blockScreenshots) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

/** Matches the status bar icons, and the next launch's splash screen, to the chosen theme. */
@Composable
internal fun SystemBars(theme: ThemeMode, paints: Paints) {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    LocalConfiguration.current
    val dark = theme.isDark(activity)
    LaunchedEffect(theme, paints, dark) {
        // Not the automatic one, which has Android lay a strip behind three-button navigation.
        val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        activity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        val wallpaper = paints == Paints(Accent.Wallpaper)
        activity.splashScreen.setSplashScreenTheme(
            when (theme) {
                ThemeMode.Dark -> if (wallpaper) R.style.Theme_Qashy_Wallpaper else R.style.Theme_Qashy
                ThemeMode.Light -> if (wallpaper) R.style.Theme_Qashy_Wallpaper_Light else R.style.Theme_Qashy_Light
                ThemeMode.System -> if (wallpaper) R.style.Theme_Qashy_Wallpaper_System else R.style.Theme_Qashy_System
            },
        )
    }
}
