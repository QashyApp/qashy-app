package com.qashyapp.qashy.settings

import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.lock.Biometrics
import com.qashyapp.qashy.lock.MIN_PASSWORD
import com.qashyapp.qashy.lock.passwordStrength
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.ui.NoResetWarning
import com.qashyapp.qashy.ui.PasswordField
import com.qashyapp.qashy.ui.PrimaryButton
import com.qashyapp.qashy.ui.Problem
import com.qashyapp.qashy.ui.QuietButton
import com.qashyapp.qashy.ui.Sheet
import com.qashyapp.qashy.ui.StrengthMeter
import com.qashyapp.qashy.ui.SwitchRow
import com.qashyapp.qashy.ui.Warning
import kotlinx.coroutines.flow.drop

/** Which password change is being made. */
enum class PasswordChange(val title: Int, val action: Int, val asksCurrent: Boolean, val asksNew: Boolean) {
    Add(R.string.password_title, R.string.lock_with_password, asksCurrent = false, asksNew = true),
    Change(R.string.change_password, R.string.change_password, asksCurrent = true, asksNew = true),
    Remove(R.string.remove_password, R.string.remove_password, asksCurrent = true, asksNew = false),
}

@Composable
fun PasswordSheet(change: PasswordChange, security: SecurityViewModel, biometrics: Biometrics, onDismiss: () -> Unit) {
    // Closed halfway, it would look called off, and the change would still go through.
    Sheet(stringResource(change.title), onDismiss, held = security.busy) {
        // Plain remembered state, so locking the app or closing the sheet forgets what was typed.
        val current = remember { TextFieldState() }
        val new = remember { TextFieldState() }
        val repeated = remember { TextFieldState() }
        var show by remember { mutableStateOf(false) }
        var fingerprint by remember { mutableStateOf(false) }
        val unlockTitle = stringResource(R.string.unlock_prompt)
        val cancel = stringResource(R.string.cancel)
        val matches = new.text.length >= MIN_PASSWORD && new.text.contentEquals(repeated.text)
        val ready = !security.busy &&
            (!change.asksCurrent || current.text.isNotEmpty()) &&
            (!change.asksNew || matches)

        // Typing again takes the error away.
        LaunchedEffect(current) { snapshotFlow { current.text.toString() }.drop(1).collect { security.problem = null } }

        fun submit() {
            if (!ready) return
            when (change) {
                PasswordChange.Add ->
                    security.setPassword(new.text, biometrics.takeIf { fingerprint }, unlockTitle, cancel, onDismiss)
                PasswordChange.Change -> security.changePassword(current.text, new.text, onDismiss)
                PasswordChange.Remove -> security.removePassword(current.text, onDismiss)
            }
        }

        if (change == PasswordChange.Remove) Text(stringResource(R.string.remove_password_detail), color = Qashy.colors.muted)
        if (change.asksCurrent) {
            PasswordField(
                current,
                stringResource(R.string.current_password),
                show,
                if (change.asksNew) ImeAction.Next else ImeAction.Done,
                error = security.problem == SecurityProblem.WrongPassword,
                onDone = if (change.asksNew) null else ::submit,
            )
        }
        if (change.asksNew) {
            PasswordField(new, stringResource(R.string.new_password), show, ImeAction.Next)
            StrengthMeter(passwordStrength(new.text), empty = new.text.isEmpty())
            PasswordField(repeated, stringResource(R.string.password_repeat_hint), show, ImeAction.Done, onDone = ::submit)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val message = when {
                security.problem == SecurityProblem.WrongPassword -> stringResource(R.string.wrong_password)
                security.problem == SecurityProblem.Failed -> stringResource(R.string.failed)
                change.asksNew && repeated.text.isNotEmpty() && !new.text.startsWith(repeated.text) ->
                    stringResource(R.string.password_mismatch)
                else -> ""
            }
            Problem(message, Modifier.weight(1f))
            QuietButton(
                stringResource(if (show) R.string.password_hide else R.string.password_show),
                onClick = { show = !show },
                modifier = Modifier.widthIn(min = 88.dp).width(IntrinsicSize.Max),
            )
        }
        if (change == PasswordChange.Add) {
            if (biometrics.hasBiometrics) {
                SwitchRow(
                    title = stringResource(R.string.biometric_unlock),
                    detail = stringResource(R.string.biometric_unlock_detail),
                    checked = fingerprint,
                    onChange = { fingerprint = it },
                )
            }
            NoResetWarning()
            Warning(stringResource(R.string.kept_outside_offer))
        }
        PrimaryButton(stringResource(if (security.busy) R.string.working else change.action), ::submit, enabled = ready)
    }
}
