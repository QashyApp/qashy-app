package com.qashyapp.qashy.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.ui.Sheet

/** Starting over, which the person has to spell out. */
@Composable
fun EraseSheet(onDismiss: () -> Unit, onErase: () -> Unit) {
    Sheet(stringResource(R.string.erase_title), onDismiss) {
        val typed = rememberTextFieldState()
        val hint = stringResource(R.string.erase_hint)
        val ready = typed.text.trim().toString().equals(stringResource(R.string.erase_word), ignoreCase = true)

        Text(stringResource(R.string.erase_detail), color = Qashy.colors.muted)
        BasicTextField(
            state = typed,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Qashy.colors.ink, fontSize = 17.sp),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
            lineLimits = TextFieldLineLimits.SingleLine,
            cursorBrush = SolidColor(Qashy.colors.accent),
            decorator = { field ->
                Box(
                    Modifier
                        .heightIn(min = 56.dp)
                        .background(Qashy.colors.card, RoundedCornerShape(18.dp))
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (typed.text.isEmpty()) Text(hint, color = Qashy.colors.muted, fontSize = 17.sp)
                    field()
                }
            },
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .alpha(if (ready) 1f else 0.4f)
                    .clickable(enabled = ready, role = Role.Button, onClick = onErase)
                    .background(Qashy.colors.over, RoundedCornerShape(28.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.erase_button), color = Qashy.colors.background, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        }
    }
}
