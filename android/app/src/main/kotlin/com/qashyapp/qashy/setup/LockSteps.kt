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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.PrimaryButton
import com.qashyapp.qashy.ui.QuietButton
import com.qashyapp.qashy.ui.SwitchRow

@Composable
internal fun LockStep(setup: SetupViewModel, onNext: () -> Unit) {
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
                            onChange = { setup.biometricLock = it },
                        )
                    }
                }
            }
            LockCard(
                icon = Icons.lock,
                title = stringResource(R.string.lock_password),
                detail = stringResource(R.string.lock_password_detail),
                selected = setup.lock == LockChoice.Password,
                onClick = { setup.lock = LockChoice.Password },
            )
        }
    }
}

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
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .background(Qashy.colors.card, shape)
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
                Modifier.size(44.dp).background(tile, RoundedCornerShape(16.dp)),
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
internal fun PasswordStep(setup: SetupViewModel, onNext: () -> Unit) {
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
        PasswordField(setup.repeated, stringResource(R.string.password_repeat_hint), show, ImeAction.Done)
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
                modifier = Modifier.width(88.dp),
            )
        }
        Box(Modifier.background(Qashy.colors.card, RoundedCornerShape(22.dp)).padding(horizontal = 18.dp)) {
            SwitchRow(
                title = stringResource(R.string.biometric_unlock),
                detail = stringResource(R.string.biometric_unlock_detail),
                checked = setup.biometricUnlock,
                onChange = { setup.biometricUnlock = it },
            )
        }
        val warning = stringResource(R.string.no_reset_title)
        val consequence = stringResource(R.string.no_reset_detail)
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(warning) }
                append(' ')
                append(consequence)
            },
            Modifier
                .fillMaxWidth()
                .background(Qashy.colors.well, RoundedCornerShape(22.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun PasswordField(state: TextFieldState, hint: String, show: Boolean, action: ImeAction) {
    BasicSecureTextField(
        state = state,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Qashy.colors.ink, fontSize = 17.sp),
        keyboardOptions = KeyboardOptions(
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Password,
            imeAction = action,
        ),
        textObfuscationMode = if (show) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
        cursorBrush = SolidColor(Qashy.colors.accent),
        decorator = { field ->
            Box(
                Modifier
                    .height(56.dp)
                    .background(Qashy.colors.card, RoundedCornerShape(18.dp))
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (state.text.isEmpty()) Text(hint, color = Qashy.colors.muted, fontSize = 17.sp)
                field()
            }
        },
    )
}

@Composable
private fun StrengthMeter(strength: Int, empty: Boolean) {
    val word = when {
        empty -> ""
        else -> stringResource(
            when (strength) {
                0 -> R.string.strength_short
                1 -> R.string.strength_weak
                2 -> R.string.strength_good
                else -> R.string.strength_strong
            },
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (segment in 1..3) {
            val color by animateColorAsState(
                if (segment <= strength) Qashy.colors.accent else Qashy.colors.line,
                label = "strength",
            )
            Box(Modifier.weight(1f).height(6.dp).background(color, RoundedCornerShape(3.dp)))
        }
        Text(
            word,
            Modifier.width(72.dp),
            color = Qashy.colors.muted,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.End,
        )
    }
}
