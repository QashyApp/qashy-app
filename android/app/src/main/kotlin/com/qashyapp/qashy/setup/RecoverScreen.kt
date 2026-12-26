package com.qashyapp.qashy.setup

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.SHARED_CURRENCY
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.lock.Locker
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.ui.PrimaryButton
import kotlinx.coroutines.CancellationException

/**
 * For records that are here without their settings: they were lost, or setup was cut off after the
 * password was chosen. Only the currency can't be guessed safely, so it is the one thing asked.
 */
@Composable
fun RecoverScreen(locker: Locker, lostSettings: Boolean, screenLock: Boolean, onContinue: (String) -> Unit) {
    var currency by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        if (currency == null) currency = likelyCurrency(locker)
    }
    val chosen = currency ?: return

    SetupPage(
        title = stringResource(R.string.recover_title),
        detail = stringResource(if (lostSettings) R.string.recover_detail else R.string.recover_setup_detail),
        actions = { PrimaryButton(stringResource(R.string.next), { onContinue(chosen) }) },
    ) {
        CurrencyChoice(chosen) { currency = it }
        val password = locker.passwordOn.value
        if (password || screenLock) {
            Text(
                stringResource(if (password) R.string.recover_password else R.string.recover_lock),
                color = Qashy.colors.muted,
            )
        }
    }
}

/** The sync group's, else what rates were last fetched for, else the usual first choice. */
private suspend fun likelyCurrency(locker: Locker): String {
    val found = try {
        val database = locker.database()
        database.sync().shared().firstOrNull { it.name == SHARED_CURRENCY }?.value ?: database.rates().lastHome()
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }
    return found ?: Settings().currency
}
