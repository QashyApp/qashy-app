package com.qashyapp.qashy.setup

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.lock.Biometrics
import com.qashyapp.qashy.money.currencySymbol
import com.qashyapp.qashy.money.formatWhole
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.PrimaryButton
import com.qashyapp.qashy.ui.QuietButton
import com.qashyapp.qashy.ui.Segmented

@Composable
internal fun BudgetStep(setup: SetupViewModel, onNext: () -> Unit) {
    SetupPage(
        title = stringResource(R.string.budget_title),
        detail = stringResource(R.string.budget_detail),
        actions = {
            PrimaryButton(stringResource(R.string.create_budget), onClick = {
                setup.hasBudget = true
                onNext()
            })
            QuietButton(stringResource(R.string.skip), onClick = {
                setup.hasBudget = false
                onNext()
            })
        },
    ) {
        Segmented(
            options = BudgetPeriod.entries,
            selected = setup.period,
            label = { stringResource(if (it == BudgetPeriod.Week) R.string.period_week else R.string.period_month) },
            onSelect = setup::choosePeriod,
        )
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RoundButton("−", stringResource(R.string.less), onClick = { setup.step(-1) })
            // The number rolls up when it grows and down when it shrinks.
            AnimatedContent(
                targetState = setup.amount,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    val up = if (targetState > initialState) 1 else -1
                    (slideInVertically { up * it / 2 } + fadeIn()) togetherWith
                        (slideOutVertically { -up * it / 2 } + fadeOut())
                },
                label = "amount",
            ) { amount ->
                Text(
                    formatWhole(amount, setup.currency),
                    Modifier.fillMaxWidth(),
                    style = QashyText.number,
                    color = Qashy.colors.ink,
                    autoSize = TextAutoSize.StepBased(maxFontSize = 56.sp),
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
            RoundButton("+", stringResource(R.string.more), onClick = { setup.step(1) })
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            setup.period.presets.forEach { preset ->
                val on = setup.amount == preset
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .selectable(on, role = Role.RadioButton) { setup.amount = preset }
                        .background(if (on) Qashy.colors.accent else Qashy.colors.card, RoundedCornerShape(24.dp))
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        formatWhole(preset, setup.currency),
                        style = QashyText.number,
                        fontSize = 15.sp,
                        color = if (on) Qashy.colors.onAccent else Qashy.colors.ink,
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun RoundButton(symbol: String, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .background(Qashy.colors.card, CircleShape)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun DoneStep(setup: SetupViewModel, biometrics: Biometrics) {
    val promptTitle = stringResource(R.string.unlock_prompt)
    val usePassword = stringResource(R.string.use_password)
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 300f)) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
    ) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterVertically),
        ) {
            Box(
                Modifier
                    .size(112.dp)
                    .graphicsLayer {
                        scaleX = 0.6f + 0.4f * pop.value
                        scaleY = 0.6f + 0.4f * pop.value
                        alpha = pop.value.coerceIn(0f, 1f)
                    }
                    .background(Qashy.colors.accent, RoundedCornerShape(40.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.check, contentDescription = null, Modifier.size(60.dp), tint = Qashy.colors.onAccent)
            }
            Text(
                stringResource(R.string.done_title),
                style = QashyText.title,
                fontSize = 52.sp,
                lineHeight = 56.sp,
                modifier = Modifier.semantics { heading() },
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Qashy.colors.card, RoundedCornerShape(28.dp))
                    .padding(horizontal = 18.dp, vertical = 6.dp),
            ) {
                SummaryRow(R.string.summary_currency, currencyLabel(setup.currency))
                SummaryRow(R.string.summary_lock, stringResource(lockSummary(setup)))
                val count = setup.restored?.expenses?.size ?: setup.copied
                if (count == null) {
                    SummaryRow(R.string.summary_budget, budgetSummary(setup))
                } else {
                    SummaryRow(
                        if (setup.copied == null) R.string.summary_backup else R.string.summary_copied,
                        if (count == 1) {
                            stringResource(R.string.summary_backup_one)
                        } else {
                            stringResource(R.string.summary_backup_many, count.toString())
                        },
                    )
                }
            }
        }
        if (setup.failed) {
            Text(stringResource(R.string.failed), color = Qashy.colors.over, fontWeight = FontWeight.SemiBold)
        }
        PrimaryButton(
            stringResource(
                when {
                    setup.saving -> R.string.setting_up
                    setup.restored != null || setup.copied != null -> R.string.open_qashy_restored
                    else -> R.string.first_expense
                },
            ),
            onClick = { setup.finish(biometrics, promptTitle, usePassword) },
            enabled = !setup.saving,
        )
    }
}

/** "₪ ILS", or just the code for a currency without its own symbol. */
private fun currencyLabel(code: String): String {
    val symbol = currencySymbol(code)
    return if (symbol == code) code else "$symbol $code"
}

private fun lockSummary(setup: SetupViewModel): Int = when (setup.lock) {
    LockChoice.Standard ->
        if (setup.biometricLock) R.string.summary_standard_biometrics else R.string.summary_standard
    LockChoice.Password ->
        if (setup.biometricUnlock) R.string.summary_password_biometrics else R.string.summary_password
}

@Composable
private fun budgetSummary(setup: SetupViewModel): String {
    if (!setup.hasBudget) return stringResource(R.string.summary_none)
    val template = if (setup.period == BudgetPeriod.Week) R.string.summary_week else R.string.summary_month
    return stringResource(template, formatWhole(setup.amount, setup.currency))
}

@Composable
private fun SummaryRow(name: Int, value: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(name), fontWeight = FontWeight.SemiBold)
        Text(value, Modifier.weight(1f), color = Qashy.colors.muted, textAlign = TextAlign.End)
    }
}
