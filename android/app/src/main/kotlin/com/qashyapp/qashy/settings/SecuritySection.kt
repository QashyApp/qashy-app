package com.qashyapp.qashy.settings

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.lock.Biometrics
import com.qashyapp.qashy.lock.LockDelay
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.Problem
import com.qashyapp.qashy.ui.Segmented
import com.qashyapp.qashy.ui.SwitchRow
import com.qashyapp.qashy.ui.Warning

@Composable
fun SecuritySection(settings: Settings, security: SecurityViewModel, biometrics: Biometrics) {
    val passwordOn by security.passwordOn.collectAsStateWithLifecycle()
    val shortcutOn by security.shortcutOn.collectAsStateWithLifecycle()
    var sheet by rememberSaveable { mutableStateOf<PasswordChange?>(null) }
    val unlockTitle = stringResource(R.string.unlock_prompt)
    val confirmTitle = stringResource(R.string.confirm_change)
    val cancel = stringResource(R.string.cancel)

    fun open(change: PasswordChange) {
        security.problem = null
        sheet = change
    }

    Text(
        stringResource(R.string.security),
        color = Qashy.colors.muted,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 4.dp, top = Qashy.room.section, bottom = Qashy.room.gap).semantics { heading() },
    )
    Column(
        Modifier
            .fillMaxWidth()
            .pane(Qashy.colors.card, rounded(28.dp))
            .animateContentSize()
            .padding(start = Qashy.room.inside, end = Qashy.room.inside, top = Qashy.room.inside, bottom = 6.dp),
    ) {
        Text(stringResource(R.string.lock), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
        Segmented(
            options = listOf(false, true),
            selected = passwordOn,
            label = { stringResource(if (it) R.string.lock_password else R.string.lock_standard) },
            onSelect = { wanted -> if (wanted != passwordOn) open(if (wanted) PasswordChange.Add else PasswordChange.Remove) },
        )
        Text(
            stringResource(if (passwordOn) R.string.lock_password_line else R.string.lock_standard_line),
            color = Qashy.colors.muted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 2.dp, top = 8.dp, bottom = 4.dp),
        )
        if (passwordOn) {
            SwitchRow(
                title = stringResource(R.string.biometric_unlock),
                detail = stringResource(R.string.biometric_unlock_detail),
                checked = shortcutOn,
                onChange = { security.setShortcut(it, biometrics, unlockTitle, cancel) },
            )
            SwitchRow(
                title = stringResource(R.string.locked_reminders),
                detail = stringResource(R.string.locked_reminders_detail),
                checked = settings.lockedReminders,
                onChange = security::setLockedReminders,
            )
            SwitchRow(
                title = stringResource(R.string.locked_widgets),
                detail = stringResource(R.string.locked_widgets_detail),
                checked = settings.lockedWidgets,
                onChange = security::setLockedWidgets,
            )
            Warning(
                stringResource(if (settings.lockedReminders) R.string.kept_outside else R.string.no_locked_reminders),
                Modifier.padding(bottom = 12.dp),
                if (settings.lockedReminders) Icons.warning else Icons.bellOff,
            )
            if (settings.lockedWidgets) {
                Warning(stringResource(R.string.widgets_show_locked), Modifier.padding(bottom = 12.dp))
            }
        } else {
            SwitchRow(
                title = stringResource(R.string.biometric_lock),
                detail = stringResource(R.string.biometric_lock_pin),
                checked = settings.biometricLock,
                onChange = { security.setBiometricLock(it, biometrics, confirmTitle) },
            )
            // Only something to know here; it warns in red when Password lock is being chosen.
            Text(
                stringResource(R.string.kept_outside_offer),
                color = Qashy.colors.muted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 2.dp, bottom = 12.dp),
            )
        }
        // A sheet shows its own problems; these are the ones the switches can run into.
        val problem = when (security.problem) {
            SecurityProblem.NoScreenLock -> R.string.no_screen_lock
            SecurityProblem.NoBiometrics -> R.string.no_biometrics
            SecurityProblem.Failed -> if (sheet == null) R.string.failed else null
            else -> null
        }
        if (problem != null) {
            Problem(stringResource(problem), Modifier.padding(bottom = 10.dp))
        }
        if (passwordOn) {
            HorizontalDivider()
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable(role = Role.Button) { open(PasswordChange.Change) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(stringResource(R.string.change_password), fontWeight = FontWeight.SemiBold)
                Icon(Icons.forward, contentDescription = null)
            }
        }
        // The card's own change of size is the one animation here; a second would fight it.
        if (passwordOn || settings.biometricLock) {
            Column {
                HorizontalDivider()
                Text(
                    stringResource(R.string.lock_after),
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 14.dp, bottom = 8.dp),
                )
                Segmented(
                    options = LockDelay.entries,
                    selected = settings.lockDelay,
                    label = {
                        stringResource(
                            when (it) {
                                LockDelay.Now -> R.string.delay_now
                                LockDelay.OneMinute -> R.string.delay_one
                                LockDelay.FiveMinutes -> R.string.delay_five
                            },
                        )
                    },
                    onSelect = security::setLockDelay,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
        }
        HorizontalDivider()
        SwitchRow(
            title = stringResource(R.string.hide_recents),
            detail = stringResource(R.string.hide_recents_detail),
            checked = settings.hideRecents ?: (passwordOn || settings.biometricLock),
            onChange = security::setHideRecents,
        )
        SwitchRow(
            title = stringResource(R.string.block_screenshots),
            detail = stringResource(R.string.block_screenshots_detail),
            checked = settings.blockScreenshots,
            onChange = security::setBlockScreenshots,
        )
    }

    sheet?.let { change -> PasswordSheet(change, security, biometrics, onDismiss = { sheet = null }) }
}
