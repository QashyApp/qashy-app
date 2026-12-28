package com.qashyapp.qashy.ui

import androidx.compose.ui.semantics.error
import com.qashyapp.qashy.theme.pane
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.rounded

@Composable
fun PasswordField(
    state: TextFieldState,
    hint: String,
    show: Boolean,
    action: ImeAction,
    modifier: Modifier = Modifier,
    /** The password in it was wrong. */
    error: Boolean = false,
    onDone: (() -> Unit)? = null,
) {
    val wrong = stringResource(R.string.wrong_password)
    val ring = if (error) Qashy.colors.over else Color.Transparent
    BasicSecureTextField(
        state = state,
        modifier = modifier.fillMaxWidth().semantics {
            contentDescription = hint
            if (error) error(wrong)
            // Compose would hand accessibility services the password as typed, dots on screen or not.
            if (!show) editableText = AnnotatedString("•".repeat(state.text.length))
        },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Qashy.colors.ink, fontSize = 17.sp),
        keyboardOptions = KeyboardOptions(
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Password,
            imeAction = action,
        ),
        onKeyboardAction = onDone?.let { done -> KeyboardActionHandler { done() } },
        textObfuscationMode = if (show) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
        cursorBrush = SolidColor(Qashy.colors.accent),
        decorator = { field ->
            Box(
                Modifier
                    // Grows for a hint that large text wraps onto a second line.
                    .heightIn(min = 56.dp)
                    .pane(Qashy.colors.well, rounded(18.dp))
                    .border(2.dp, ring, rounded(18.dp))
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (state.text.isEmpty()) Text(hint, color = Qashy.colors.muted, fontSize = 17.sp)
                field()
            }
        },
    )
}

@Composable
fun StrengthMeter(strength: Int, empty: Boolean) {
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
            Modifier.widthIn(min = 72.dp),
            color = Qashy.colors.muted,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

@Composable
fun NoResetWarning() {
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
            .pane(Qashy.colors.well, rounded(22.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp),
        style = MaterialTheme.typography.bodyMedium,
    )
}
