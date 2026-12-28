package com.qashyapp.qashy.setup

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.qashyapp.qashy.AppViewModel
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.Look
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.backup.OpenBackupSheet
import com.qashyapp.qashy.lock.Biometrics
import com.qashyapp.qashy.sync.PairingSheet
import com.qashyapp.qashy.sync.SYNC_ANDROID
import com.qashyapp.qashy.sync.rememberNearby
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.fadedEdges
import kotlinx.coroutines.delay

private val springy = CubicBezierEasing(0.2f, 1.2f, 0.4f, 1f)

private fun slide(direction: Int): ContentTransform =
    (slideInHorizontally(tween(450, easing = springy)) { direction * it / 10 } + fadeIn(tween(300))) togetherWith
        fadeOut(tween(120))

@Composable
fun SetupScreen(setup: SetupViewModel, biometrics: Biometrics, settings: Settings, app: AppViewModel) {
    val backStack = setup.steps
    val current = backStack.last()
    val go = setup::go

    val back: AnimatedContentTransitionScope<*>.() -> ContentTransform = { slide(-1) }

    var note by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(note) {
        if (note != null) {
            delay(3500)
            note = null
        }
    }
    val copy: () -> Unit
    if (Build.VERSION.SDK_INT >= SYNC_ANDROID) {
        val nearby = rememberNearby(onGranted = {}, onDenied = { note = R.string.sync_permission })
        copy = {
            setup.startFresh()
            setup.opener.problem = null
            nearby { setup.openPairing() }
        }
    } else {
        copy = { note = R.string.copy_needs_android }
    }
    // Once copied there is no way back: the records are here, and only the lock is left to choose.
    LaunchedEffect(setup.copied, setup.pairing) {
        if (setup.copied != null && setup.pairing == null && backStack.first() == Step.Welcome) {
            backStack.add(Step.Lock)
            while (backStack.size > 1) backStack.removeAt(0)
        }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { setup.opener.picked(it) }
    // A backup that has just been opened takes setup straight to the lock: it brings the rest.
    LaunchedEffect(setup.restored) {
        if (setup.restored == null) return@LaunchedEffect
        // The backup brings its own look, so one tried on the way here is over.
        app.dropTried()
        if (backStack.last() == Step.Welcome) go(Step.Lock)
    }

    Box(Modifier.fillMaxSize()) {
        NavDisplay(
            backStack = backStack,
            onBack = {
                if (backStack.last() == Step.Custom) app.leaveOwn()
                backStack.removeLastOrNull()
            },
            transitionSpec = { slide(1) },
            popTransitionSpec = back,
            predictivePopTransitionSpec = { back() },
            entryProvider = entryProvider {
                entry<Step> { step ->
                    when (step) {
                        Step.Welcome -> WelcomeStep(
                            problem = note ?: setup.opener.problem,
                            onStart = {
                                setup.startFresh()
                                go(Step.Currency)
                            },
                            onRestore = {
                                setup.startFresh()
                                setup.opener.problem = null
                                pick.launch(arrayOf("*/*"))
                            },
                            onCopy = copy,
                        )
                        Step.Currency -> CurrencyStep(setup, onNext = { go(Step.Lock) })
                        Step.Lock -> LockStep(setup, onNext = {
                            go(
                                when {
                                    setup.lock == LockChoice.Password -> Step.Password
                                    // A backup brings its look. A copy from another phone doesn't.
                                    setup.restored != null -> Step.Done
                                    setup.copied != null -> Step.Look
                                    else -> Step.Budget
                                },
                            )
                        })
                        Step.Password -> PasswordStep(setup, onNext = {
                            go(
                                when {
                                    setup.restored != null -> Step.Done
                                    setup.copied != null -> Step.Look
                                    else -> Step.Budget
                                },
                            )
                        })
                        Step.Budget -> BudgetStep(setup, onNext = { go(Step.Look) })
                        Step.Look -> LookStep(
                            settings,
                            start = Look(),
                            onPick = { change -> app.tryOn { copy(look = change(look)) } },
                            onCustom = {
                                app.openOwn()
                                go(Step.Custom)
                            },
                            onNext = {
                                app.keepLook()
                                go(Step.Done)
                            },
                        )
                        // The page stays up while it slides away, so a second tap must do nothing.
                        Step.Custom -> ChooseLook(
                            settings,
                            app,
                            onBack = {
                                if (backStack.last() == Step.Custom) {
                                    app.leaveOwn()
                                    backStack.removeLastOrNull()
                                }
                            },
                            onSave = {
                                if (backStack.last() == Step.Custom) {
                                    app.keepLook()
                                    backStack.removeLastOrNull()
                                    go(Step.Done)
                                }
                            },
                        )
                        Step.Done -> DoneStep(setup, biometrics)
                    }
                }
            },
        )
        if (current.progress > 0) {
            val goBack: () -> Unit = { backStack.removeLastOrNull() }
            Header(current.progress, onBack = goBack.takeIf { backStack.size > 1 })
        }
    }
    OpenBackupSheet(setup.opener)
    if (Build.VERSION.SDK_INT >= SYNC_ANDROID) {
        setup.pairing?.let { PairingSheet(it, setup::closePairing) }
    }
}

/** Back button and four progress segments, staying put while the steps slide. */
@Composable
private fun Header(progress: Int, onBack: (() -> Unit)?) {
    val backLabel = stringResource(R.string.back)
    val progressLabel = stringResource(R.string.setup_progress, progress)
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (onBack == null) {
            Box(Modifier.size(48.dp))
        } else {
            Box(
                Modifier
                    .size(48.dp)
                    .clickable(role = Role.Button, onClick = onBack)
                    .semantics { contentDescription = backLabel },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.back, contentDescription = null)
            }
        }
        Row(
            Modifier.weight(1f).semantics { contentDescription = progressLabel },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (segment in 1..4) {
                val color by animateColorAsState(
                    if (segment <= progress) Qashy.colors.accent else Qashy.colors.line,
                    label = "progress",
                )
                Box(Modifier.weight(1f).height(6.dp).background(color, RoundedCornerShape(3.dp)))
            }
        }
        Box(Modifier.size(48.dp))
    }
}

/** A title and subtitle, the step's controls, and its buttons pinned to the bottom. */
@Composable
internal fun SetupPage(
    title: String,
    detail: String,
    actions: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(start = 24.dp, end = 24.dp, top = 68.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val scroll = rememberScrollState()
        Column(
            Modifier.weight(1f).fillMaxWidth().fadedEdges(scroll, Qashy.colors.background).verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = QashyText.title, modifier = Modifier.semantics { heading() })
            Text(detail, color = Qashy.colors.muted, fontSize = 16.sp)
            content()
        }
        actions()
    }
}
