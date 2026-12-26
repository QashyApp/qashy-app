package com.qashyapp.qashy.lock

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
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
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import com.qashyapp.qashy.R
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.ui.PasswordField
import com.qashyapp.qashy.ui.PrimaryButton
import com.qashyapp.qashy.ui.QuietButton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val overshoot = CubicBezierEasing(0.2f, 1.4f, 0.3f, 1f)

/** What a locked app shows: the mark, and the way in that matches the lock. */
@Composable
fun UnlockScreen(locker: Locker, biometrics: Biometrics, onOpen: () -> Unit, onErase: () -> Unit) {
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
            if (password) PasswordUnlock(locker, biometrics, onOpen, onErase) else DeviceUnlock(biometrics, onOpen)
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

/** The Standard lock: one large button that opens the phone's prompt. */
@Composable
private fun DeviceUnlock(biometrics: Biometrics, onOpen: () -> Unit) {
    val scope = rememberCoroutineScope()
    val title = stringResource(R.string.unlock_prompt)
    val accent = Qashy.colors.accent
    val beat by rememberInfiniteTransition(label = "beat")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(2400), RepeatMode.Restart), label = "beat")

    // The prompt comes up by itself. Dismissed, it stays away, and the button brings it back.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Unit) {
        lifecycle.withResumed {}
        if (biometrics.hasScreenLock && biometrics.confirm(title)) onOpen()
    }

    Box(
        Modifier
            .size(96.dp)
            .drawBehind {
                // A ring grows out of the button and fades, then rests.
                val t = beat * 2
                if (t < 1f) {
                    val spread = 14.dp.toPx() * t
                    drawRoundRect(
                        color = accent.copy(alpha = 0.45f * (1 - t)),
                        topLeft = Offset(-spread, -spread),
                        size = Size(size.width + 2 * spread, size.height + 2 * spread),
                        cornerRadius = CornerRadius(34.dp.toPx() + spread),
                    )
                }
            }
            .clickable(role = Role.Button) {
                // With no screen lock on the phone there is nothing to ask for.
                if (!biometrics.hasScreenLock) onOpen() else scope.launch { if (biometrics.confirm(title)) onOpen() }
            }
            .background(accent, RoundedCornerShape(34.dp)),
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
private fun PasswordUnlock(locker: Locker, biometrics: Biometrics, onOpen: () -> Unit, onErase: () -> Unit) {
    val scope = rememberCoroutineScope()
    // Not saved across recreation on purpose: a typed password stays in memory only.
    val password = remember { TextFieldState() }
    var wrong by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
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
        scope.launch {
            if (locker.unlock(password.text)) {
                password.clearText()
                onOpen()
            } else {
                wrong++
                busy = false
            }
        }
    }

    suspend fun fingerprint(): Boolean {
        val cipher = locker.shortcutCipher() ?: return false
        val ready = biometrics.unlock(title, usePassword, cipher) ?: return false
        return locker.unlock(ready).also { if (it) onOpen() }
    }

    // Ready without a tap: the fingerprint prompt where there is one, else the keyboard.
    val field = remember { FocusRequester() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val window = LocalWindowInfo.current
    LaunchedEffect(Unit) {
        lifecycle.withResumed {}
        if (shortcut && fingerprint()) return@LaunchedEffect
        // The keyboard only opens for a window that has focus again.
        snapshotFlow { window.isWindowFocused }.first { it }
        field.requestFocus()
    }

    val hint = stringResource(R.string.password_hint)
    // Typing again takes the error away.
    LaunchedEffect(password) { snapshotFlow { password.text }.collect { wrong = 0 } }

    PasswordField(
        password,
        hint,
        show = false,
        ImeAction.Done,
        modifier = Modifier.focusRequester(field).graphicsLayer { translationX = shake.value.dp.toPx() },
        error = wrong > 0,
        onDone = ::submit,
    )
    Text(
        if (wrong > 0) stringResource(R.string.wrong_password) else "",
        color = Qashy.colors.over,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.heightIn(min = 20.dp),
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
