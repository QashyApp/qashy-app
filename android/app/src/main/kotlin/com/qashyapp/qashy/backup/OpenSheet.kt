package com.qashyapp.qashy.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.ui.PasswordField
import com.qashyapp.qashy.ui.QuietButton
import com.qashyapp.qashy.ui.Sheet
import com.qashyapp.qashy.ui.SheetButton
import com.qashyapp.qashy.ui.openingFocus
import kotlinx.coroutines.flow.drop

/** Asks for a protected backup's password. Shows nothing while there is none to ask for. */
@Composable
fun OpenBackupSheet(opener: BackupOpener) {
    if (opener.waiting == null) return
    Sheet(stringResource(R.string.restore), opener::forget) { close ->
        LaunchedEffect(opener) { snapshotFlow { opener.password.text.toString() }.drop(1).collect { opener.typing() } }
        Text(stringResource(R.string.restore_password_detail), color = Qashy.colors.muted)
        PasswordField(
            opener.password,
            stringResource(R.string.password_hint),
            show = false,
            ImeAction.Done,
            modifier = Modifier.focusRequester(openingFocus()),
            error = opener.wrong,
            onDone = opener::unlock,
        )
        if (opener.wrong) {
            Text(stringResource(R.string.wrong_password), color = Qashy.colors.over, fontWeight = FontWeight.Bold)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SheetButton(
                stringResource(if (opener.busy) R.string.working else R.string.open_backup),
                opener::unlock,
                Modifier.fillMaxWidth(),
                filled = true,
                enabled = !opener.busy && opener.password.text.isNotEmpty(),
            )
            QuietButton(stringResource(R.string.cancel), onClick = { close(opener::forget) })
        }
    }
}
