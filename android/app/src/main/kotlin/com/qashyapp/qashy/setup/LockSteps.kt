package com.qashyapp.qashy.setup

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.lock.Biometrics
import com.qashyapp.qashy.lock.MIN_PASSWORD
import com.qashyapp.qashy.lock.passwordStrength
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.NoResetWarning
import com.qashyapp.qashy.ui.PasswordField
import com.qashyapp.qashy.ui.PrimaryButton
import com.qashyapp.qashy.ui.QuietButton
import com.qashyapp.qashy.ui.StrengthMeter
import com.qashyapp.qashy.ui.SwitchRow
import com.qashyapp.qashy.ui.Warning

@Composable
internal fun LockStep(setup: SetupViewModel, biometrics: Biometrics, onNext: () -> Unit) {
    var noScreenLock by remember { mutableStateOf(false) }
    SetupPage(
        title = stringResource(R.string.lock_title),
        detail = stringResource(R.string.lock_detail),
        actions = { PrimaryButton(stringResource(R.string.next), onNext) },
    ) {
        val group = stringResource(R.string.lock_group)
        Column(
            Modifier.selectableGroup().semantics { contentDescription = group },
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LockCard(
                icon = Icons.phone,
                title = stringResource(R.string.lock_standard),
                detail = stringResource(R.string.lock_standard_detail),
                selected = setup.lock == LockChoice.Standard,
                onClick = { setup.lock = LockChoice.Standard },
            ) {
                AnimatedVisibility(
                    visible = setup.lock == LockChoice.Standard,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column {
                        HorizontalDivider()
                        SwitchRow(
                            title = stringResource(R.string.biometric_lock),
                            detail = stringResource(R.string.biometric_lock_detail),
                            checked = setup.biometricLock,
                            onChange = {
                                noScreenLock = it && !biometrics.hasScreenLock
                                setup.biometricLock = it && !noScreenLock
                            },
                        )
                        if (noScreenLock) Problem(R.string.no_screen_lock)
                    }
                }
            }
            LockCard(
                icon = Icons.lock,
                title = stringResource(R.string.lock_password),
                detail = stringResource(R.string.lock_password_detail),
                selected = setup.lock == LockChoice.Password,
                onClick = { setup.lock = LockChoice.Password },
            ) {
                AnimatedVisibility(
                    visible = setup.lock == LockChoice.Password,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column {
                        HorizontalDivider()
                        SwitchRow(
                            title = stringResource(R.string.locked_reminders),
                            detail = stringResource(R.string.locked_reminders_short),
                            checked = setup.lockedReminders,
                            onChange = { setup.lockedReminders = it },
                        )
                    }
                }
                // Said before the choice is made: it is the price of the reminders, or of going without.
                Warning(
                    stringResource(if (setup.lockedReminders) R.string.kept_outside else R.string.no_reminders_password),
                    Modifier.padding(bottom = 14.dp),
                    if (setup.lockedReminders) Icons.warning else Icons.bellOff,
                )
                AnimatedVisibility(
                    visible = setup.lock == LockChoice.Password,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column {
                        SwitchRow(
                            title = stringResource(R.string.locked_widgets),
                            detail = stringResource(R.string.locked_widgets_short),
                            checked = setup.lockedWidgets,
                            onChange = { setup.lockedWidgets = it },
                        )
                        AnimatedVisibility(setup.lockedWidgets) {
                            Warning(stringResource(R.string.widgets_show_locked_short), Modifier.padding(bottom = 14.dp))
                        }
                    }
                }
            }
        }
    }
}

/** Why a switch stayed off. */
@Composable
private fun Problem(text: Int) = Text(
    stringResource(text),
    Modifier.padding(bottom = 14.dp),
    color = Qashy.colors.over,
    fontWeight = FontWeight.SemiBold,
)

@Composable
private fun LockCard(
    icon: ImageVector,
    title: String,
    detail: String,
    selected: Boolean,
    onClick: () -> Unit,
    extra: @Composable () -> Unit = {},
) {
    val ring by animateColorAsState(if (selected) Qashy.colors.accent else Color.Transparent, label = "ring")
    val tile by animateColorAsState(if (selected) Qashy.colors.accent else Qashy.colors.well, label = "tile")
    val shape = rounded(28.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .pane(Qashy.colors.card, shape)
            .border(2.dp, ring, shape)
            .padding(horizontal = 18.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .selectable(selected, role = Role.RadioButton, onClick = onClick)
                .padding(vertical = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(44.dp).background(tile, rounded(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = if (selected) Qashy.colors.onAccent else Qashy.colors.ink)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(detail, color = Qashy.colors.muted, modifier = Modifier.padding(top = 2.dp))
            }
        }
        extra()
    }
}

@Composable
internal fun PasswordStep(setup: SetupViewModel, biometrics: Biometrics, onNext: () -> Unit) {
    var noBiometrics by remember { mutableStateOf(false) }
    var show by rememberSaveable { mutableStateOf(false) }
    val password = setup.password.text
    val repeated = setup.repeated.text
    val strength = passwordStrength(password)
    val ready = password.length >= MIN_PASSWORD && password.contentEquals(repeated)

    SetupPage(
        title = stringResource(R.string.password_title),
        detail = stringResource(R.string.password_detail),
        actions = { PrimaryButton(stringResource(R.string.next), onNext, enabled = ready) },
    ) {
        PasswordField(setup.password, stringResource(R.string.password_hint), show, ImeAction.Next)
        StrengthMeter(strength, empty = password.isEmpty())
        PasswordField(
            setup.repeated,
            stringResource(R.string.password_repeat_hint),
            show,
            ImeAction.Done,
            onDone = { if (ready) onNext() },
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val mismatch = repeated.isNotEmpty() && !password.startsWith(repeated)
            Text(
                if (mismatch) stringResource(R.string.password_mismatch) else "",
                Modifier.weight(1f),
                color = Qashy.colors.over,
                fontWeight = FontWeight.SemiBold,
            )
            QuietButton(
                stringResource(if (show) R.string.password_hide else R.string.password_show),
                onClick = { show = !show },
                modifier = Modifier.widthIn(min = 88.dp).width(IntrinsicSize.Max),
            )
        }
        Column(Modifier.pane(Qashy.colors.card, rounded(22.dp)).padding(horizontal = 18.dp)) {
            SwitchRow(
                title = stringResource(R.string.biometric_unlock),
                detail = stringResource(R.string.biometric_unlock_detail),
                checked = setup.biometricUnlock,
                onChange = {
                    noBiometrics = it && !biometrics.hasBiometrics
                    setup.biometricUnlock = it && !noBiometrics
                },
            )
            if (noBiometrics) Problem(R.string.no_biometrics)
        }
        NoResetWarning()
    }
}
