package com.qashyapp.qashy.expense

import com.qashyapp.qashy.theme.pane
import androidx.compose.ui.unit.min
import androidx.compose.ui.platform.LocalDensity
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.money.currencySymbol
import com.qashyapp.qashy.money.formatMoney
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.Icons

private const val KEYS = "123<456+789-.0%="

/** The calculator under the amount. Digits run left to right in every language. */
@Composable
fun Keypad(decimals: Int, onKey: (Char) -> Unit, modifier: Modifier = Modifier, keyHeight: Dp = 48.dp) {
    val view = LocalView.current
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            KEYS.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { key ->
                        val name = when (key) {
                            Calculator.DELETE -> stringResource(R.string.key_delete)
                            Calculator.EQUALS -> stringResource(R.string.key_equals)
                            '.' -> stringResource(R.string.key_point)
                            '+' -> stringResource(R.string.key_plus)
                            '-' -> stringResource(R.string.key_minus)
                            '%' -> stringResource(R.string.key_percent)
                            else -> key.toString()
                        }
                        val enabled = key != '.' || decimals > 0
                        val clear = if (key == Calculator.DELETE) stringResource(R.string.key_clear) else null
                        val operation = !key.isDigit() && key != '.'
                        Box(
                            Modifier
                                .weight(1f)
                                .height(keyHeight)
                                .alpha(if (enabled) 1f else 0.35f)
                                .combinedClickable(
                                    enabled = enabled,
                                    role = Role.Button,
                                    // Holding delete clears the lot.
                                    onLongClickLabel = clear,
                                    onLongClick = clear?.let { { onKey(Calculator.CLEAR) } },
                                ) {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    onKey(key)
                                }
                                .pane(if (operation) Qashy.colors.line else Qashy.colors.well, rounded(24.dp))
                                .semantics { contentDescription = name },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (key == Calculator.DELETE) {
                                Icon(Icons.backspace, contentDescription = null, Modifier.size(24.dp))
                            } else {
                                // Large text stops growing where it would no longer sit in the middle.
                                val size = with(LocalDensity.current) { min(22.sp.toDp(), keyHeight * 0.55f).toSp() }
                                Text(
                                    if (key == '-') "\u2212" else key.toString(),
                                    style = QashyText.number,
                                    fontSize = size,
                                    lineHeight = size * 1.2f,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The amount as typed, and what it comes to when it is a sum. */
@Composable
fun TypedAmount(expression: String, currency: String, totalMinor: Long) {
    val typed = Calculator.grouped(expression)
        .replace("+", " + ")
        .replace("-", " \u2212 ")
        .ifEmpty { "0" }
    val written = currencySymbol(currency) + typed
    val size = when {
        // A sum breaks between its terms. One number has to fit a narrow phone whole.
        typed.length > 16 || written.split(' ').maxOf { it.length } > 13 -> 30.sp
        typed.length > 9 -> 40.sp
        else -> 56.sp
    }
    Text(
        written,
        Modifier.alpha(if (expression.isEmpty()) 0.4f else 1f),
        style = QashyText.number,
        fontSize = size,
        lineHeight = size * 1.15f,
        textAlign = TextAlign.Center,
    )
    if (Calculator.isSum(expression)) {
        Text(
            "= " + formatMoney(totalMinor.coerceAtLeast(0), currency),
            style = QashyText.number,
            fontSize = 20.sp,
        )
    }
}
