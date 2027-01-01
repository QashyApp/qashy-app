package com.qashyapp.qashy.lock

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import com.qashyapp.qashy.R
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.cast
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.ui.PasswordField
import com.qashyapp.qashy.ui.PrimaryButton
import com.qashyapp.qashy.ui.Problem
import com.qashyapp.qashy.ui.QuietButton
import com.qashyapp.qashy.ui.openingFocus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val overshoot = CubicBezierEasing(0.2f, 1.4f, 0.3f, 1f)

/** What a locked app shows: the mark, and the way in that matches the lock. */
@Composable
fun UnlockScreen(locker: Locker, gate: Gate, biometrics: Biometrics, onOpen: () -> Unit, onErase: () -> Unit) {
    val password by locker.passwordOn.collectAsStateWithLifecycle()
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 24.dp)
            .padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            // With the keyboard up there is little room, so the mark shrinks before the title is cut off.
            val mark = min(if (password) 196.dp else 270.dp, (maxHeight - 72.dp).coerceAtLeast(0.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Mark(Modifier.size(mark))
                Text(
                    stringResource(R.string.locked_title),
                    style = QashyText.title,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
            }
        }
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (password) PasswordUnlock(locker, gate, biometrics, onOpen, onErase) else DeviceUnlock(gate, biometrics, onOpen)
        }
    }
}

/** The logo turns into place. */
@Composable
private fun Mark(modifier: Modifier) {
    val entry = remember { Animatable(0f) }
    LaunchedEffect(Unit) { entry.animateTo(1f, tween(800, easing = overshoot)) }
    val logo = stringResource(R.string.logo)
    Icon(
        painterResource(R.drawable.ic_mark),
        contentDescription = logo,
        tint = Qashy.colors.accent,
        modifier = modifier.graphicsLayer {
            val t = entry.value
            alpha = t.coerceIn(0f, 1f)
            translationY = -26.dp.toPx() * (1 - t)
            rotationZ = -30f * (1 - t)
            scaleX = 0.85f + 0.15f * t
            scaleY = scaleX
        },
    )
}

/**
 * Runs [ask] each time the app comes back still locked, so that the way in is ready again. Leaving
 * doesn't end it: the phone's PIN screen may cover the app while its prompt is being answered.
 */
@Composable
private fun OnReturn(gate: Gate, ask: suspend () -> Unit) {
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latest by rememberUpdatedState(ask)
    var left by remember { mutableStateOf(false) }
    LifecycleStartEffect(Unit) {
        if (left) {
            scope.launch {
                lifecycle.withResumed {}
                if (gate.locked == true) latest()
            }
        }
        onStopOrDispose { left = true }
    }
}

/** The Standard lock: one large button that opens the phone's prompt. */
@Composable
private fun DeviceUnlock(gate: Gate, biometrics: Biometrics, onOpen: () -> Unit) {
    val scope = rememberCoroutineScope()
    val title = stringResource(R.string.unlock_prompt)
    val accent = Qashy.colors.accent
    val ring = Qashy.colors.mark
    // Nothing beats behind the phone's own prompt.
    val beat = if (!LocalWindowInfo.current.isWindowFocused) null else rememberInfiniteTransition(label = "beat")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(2400), RepeatMode.Restart), label = "beat")

    suspend fun ask() {
        try {
            if (biometrics.hasScreenLock && biometrics.confirm(title)) onOpen()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // A prompt the phone could not show leaves the button to try again.
        }
    }

    // The prompt comes up by itself. Dismissed, it stays away, and the button or a return brings it back.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Unit) {
        lifecycle.withResumed {}
        ask()
    }
    OnReturn(gate) { ask() }

    val corner = Qashy.corner(34.dp)
    val shape = RoundedCornerShape(corner)
    Box(
        Modifier
            .size(96.dp)
            .drawBehind {
                // A ring grows out of the button and fades, then rests.
                val t = (beat ?: return@drawBehind).value * 2
                if (t < 1f) {
                    val spread = 14.dp.toPx() * t
                    drawRoundRect(
                        color = ring.copy(alpha = 0.45f * (1 - t)),
                        topLeft = Offset(-spread, -spread),
                        size = Size(size.width + 2 * spread, size.height + 2 * spread),
                        cornerRadius = CornerRadius(corner.toPx() + spread),
                    )
                }
            }
            .cast(accent, shape)
            .clickable(role = Role.Button) {
                // With no screen lock on the phone there is nothing to ask for.
                if (!biometrics.hasScreenLock) onOpen() else scope.launch { ask() }
            }
            .pane(accent, shape, filled = true),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.ic_fingerprint),
            contentDescription = stringResource(R.string.unlock),
            tint = Qashy.colors.onAccent,
            modifier = Modifier.size(54.dp),
        )
    }
    Text(
        stringResource(R.string.touch_to_unlock),
        color = Qashy.colors.muted,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 2.dp, bottom = 40.dp),
    )
}

@Composable
private fun PasswordUnlock(
    locker: Locker,
    gate: Gate,
    biometrics: Biometrics,
    onOpen: () -> Unit,
    onErase: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    // Not saved across recreation on purpose: a typed password stays in memory only.
    val password = remember { TextFieldState() }
    var wrong by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    // Locked again in the middle of opening, it starts over.
    val locks by gate.locks.collectAsStateWithLifecycle()
    var busy by remember(locks) { mutableStateOf(false) }
    var erasing by remember { mutableStateOf(false) }
    val shortcut by locker.shortcutOn.collectAsStateWithLifecycle()
    val shake = remember { Animatable(0f) }
    val title = stringResource(R.string.unlock_prompt)
    val usePassword = stringResource(R.string.use_password)

    LaunchedEffect(wrong) {
        if (wrong > 0) {
            shake.animateTo(0f, keyframes {
                durationMillis = 400
                -12f at 80
                10f at 160
                -7f at 240
                4f at 320
            })
        }
    }

    fun submit() {
        if (busy || password.text.isEmpty()) return
        busy = true
        failed = false
        val before = gate.locks.value
        scope.launch {
            try {
                if (locker.unlock(password.text)) {
                    password.clearText()
                    // Left meanwhile, with the time up: the records are shut again.
                    if (gate.locks.value == before) onOpen() else locker.lock()
                } else {
                    wrong++
                    busy = false
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                failed = true
                busy = false
            }
        }
    }

    suspend fun fingerprint(): Boolean = try {
        if (busy) return false
        busy = true
        val cipher = locker.shortcutCipher()
        val ready = cipher?.let { biometrics.unlock(title, usePassword, it) }
        val before = gate.locks.value
        val opened = ready != null && locker.unlock(ready)
        if (opened && gate.locks.value == before) onOpen()
        else if (opened) locker.lock()
        opened
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        // A shortcut that can't be used must not stand in the password's way.
        false
    } finally {
        busy = false
    }

    // Ready without a tap: the fingerprint prompt where there is one, else the keyboard.
    val field = openingFocus { shortcut && fingerprint() }
    OnReturn(gate) { if (shortcut && !busy && !erasing) fingerprint() }

    val hint = stringResource(R.string.password_hint)
    // Typing again takes the error away.
    LaunchedEffect(password) {
        snapshotFlow { password.text }.collect {
            wrong = 0
            failed = false
        }
    }

    PasswordField(
        password,
        hint,
        show = false,
        ImeAction.Done,
        modifier = Modifier.focusRequester(field).graphicsLayer { translationX = shake.value.dp.toPx() },
        error = wrong > 0,
        onDone = ::submit,
    )
    Problem(
        when {
            wrong > 0 -> stringResource(R.string.wrong_password)
            failed -> stringResource(R.string.unlock_failed)
            else -> ""
        },
        Modifier.heightIn(min = 20.dp),
    )
    PrimaryButton(
        stringResource(if (busy) R.string.unlocking else R.string.unlock),
        onClick = ::submit,
        enabled = !busy && password.text.isNotEmpty(),
    )
    if (shortcut) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button) { scope.launch { fingerprint() } },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_fingerprint), contentDescription = null, tint = Qashy.colors.muted)
            Text(
                stringResource(R.string.unlock_fingerprint),
                color = Qashy.colors.muted,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
    QuietButton(stringResource(R.string.forgot_password), onClick = { erasing = true })

    if (erasing) EraseSheet(onDismiss = { erasing = false }, onErase = onErase)
}
