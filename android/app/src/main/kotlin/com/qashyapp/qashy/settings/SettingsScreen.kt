package com.qashyapp.qashy.settings

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qashyapp.qashy.R
import com.qashyapp.qashy.backup.BackupViewModel
import com.qashyapp.qashy.backup.DataSection
import com.qashyapp.qashy.budget.BudgetViewModel
import com.qashyapp.qashy.category.CategoriesViewModel
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.BudgetLook
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.lock.Biometrics
import com.qashyapp.qashy.sync.SyncSection
import com.qashyapp.qashy.sync.SyncViewModel
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.color
import com.qashyapp.qashy.theme.colorsFor
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.NoticeBar
import com.qashyapp.qashy.ui.Segmented
import com.qashyapp.qashy.ui.SwitchRow
import com.qashyapp.qashy.ui.TabScreen
import com.qashyapp.qashy.ui.rememberConfirm

@Composable
fun SettingsScreen(
    settings: Settings,
    onTheme: (ThemeMode) -> Unit,
    onAccent: (Accent) -> Unit,
    security: SecurityViewModel,
    biometrics: Biometrics,
    categories: CategoriesViewModel,
    budgets: BudgetViewModel,
    backup: BackupViewModel,
    sync: SyncViewModel?,
    passwordOn: Boolean,
    onCategories: () -> Unit,
) {
    val all by categories.categories.collectAsStateWithLifecycle(null)
    var credits by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        TabScreen(stringResource(R.string.tab_settings)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Qashy.colors.card, RoundedCornerShape(28.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.theme), fontWeight = FontWeight.SemiBold)
                    Segmented(
                        options = ThemeMode.entries,
                        selected = settings.theme,
                        label = {
                            stringResource(
                                when (it) {
                                    ThemeMode.Light -> R.string.theme_light
                                    ThemeMode.Dark -> R.string.theme_dark
                                    ThemeMode.System -> R.string.theme_system
                                },
                            )
                        },
                        onSelect = onTheme,
                        // The longest of the three by far.
                        weight = { if (it == ThemeMode.System) 1.8f else 1f },
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.accent), fontWeight = FontWeight.SemiBold)
                    AccentPicker(settings.accent, onAccent)
                    if (settings.accent == Accent.Wallpaper) {
                        Text(stringResource(R.string.wallpaper_note), color = Qashy.colors.muted, fontSize = 13.sp)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.budget_look), fontWeight = FontWeight.SemiBold)
                    Segmented(
                        options = BudgetLook.entries,
                        selected = settings.budgetLook,
                        label = {
                            stringResource(
                                when (it) {
                                    BudgetLook.Ring -> R.string.look_ring
                                    BudgetLook.Tank -> R.string.look_tank
                                    BudgetLook.Days -> R.string.look_days
                                },
                            )
                        },
                        onSelect = budgets::setLook,
                    )
                }
            }
            HistoryCard(settings.preserveHistory, budgets)
            LinkRow(stringResource(R.string.categories), all?.size?.toString().orEmpty(), onCategories)
            SecuritySection(settings, security, biometrics)
            SyncSection(sync, backup, settings.backgroundSync, settings.instantSync, passwordOn, settings.pairAgain)
            DataSection(backup)
            LinkRow(stringResource(R.string.credits), "", { credits = true })
        }
        NoticeBar(backup.notices, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }
    if (credits) CreditsSheet(onDismiss = { credits = false })
}

/** Whether finished periods keep their amounts. Switching it off asks first, if it would lose any. */
@Composable
private fun HistoryCard(preserve: Boolean, budgets: BudgetViewModel) {
    val hasHistory by budgets.hasHistory.collectAsStateWithLifecycle(false)
    var asking by rememberSaveable { mutableStateOf(false) }
    val confirm = rememberConfirm()
    SwitchRow(
        stringResource(R.string.preserve_history),
        stringResource(R.string.preserve_history_detail),
        preserve,
        { on -> if (!on && hasHistory) asking = true else budgets.setPreserveHistory(on) },
        Modifier
            .padding(top = 12.dp)
            .background(Qashy.colors.card, RoundedCornerShape(24.dp))
            .padding(horizontal = 18.dp),
    )
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.forget_title)) },
            text = { Text(stringResource(R.string.forget_detail)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        asking = false
                        confirm()
                        budgets.setPreserveHistory(false)
                    },
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.cancel)) } },
            containerColor = Qashy.colors.sheet,
        )
    }
}

/** A card that opens something. */
@Composable
private fun LinkRow(title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .background(Qashy.colors.card)
            .heightIn(min = 60.dp)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
        Text(value, color = Qashy.colors.muted)
        Icon(Icons.forward, contentDescription = null, Modifier.size(18.dp), tint = Qashy.colors.muted)
    }
}

/** Two rows of swatches. The chosen one squares off and gets a ring. */
@Composable
private fun AccentPicker(selected: Accent, onSelect: (Accent) -> Unit) {
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Accent.entries.chunked(ACCENTS_A_ROW).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { Swatch(it, it == selected) { onSelect(it) } }
            }
        }
    }
}

@Composable
private fun Swatch(accent: Accent, on: Boolean, onSelect: () -> Unit) {
    val ink = Qashy.colors.ink
    val corner by animateDpAsState(
        if (on) 16.dp else 24.dp,
        spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium),
        label = "corner",
    )
    val shape = RoundedCornerShape(corner.coerceAtLeast(0.dp))
    val name = stringResource(accent.label)
    // The wallpaper's swatch is in the phone's own colors, whatever is chosen now.
    val phone = if (accent == Accent.Wallpaper) {
        val context = LocalContext.current
        LocalConfiguration.current
        colorsFor(context, ThemeMode.Dark, accent)
    } else {
        null
    }
    Box(
        Modifier
            .size(48.dp)
            // Ahead of what is drawn, so that a press dips the whole swatch.
            .selectable(on, role = Role.RadioButton, onClick = onSelect)
            // Outside the swatch, which keeps its full size. The corners share their centres.
            .drawBehind {
                if (!on) return@drawBehind
                val out = 4.dp.toPx()
                drawRoundRect(
                    color = ink,
                    topLeft = Offset(-out, -out),
                    size = Size(size.width + 2 * out, size.height + 2 * out),
                    cornerRadius = CornerRadius(corner.toPx() + out),
                    style = Stroke(2.dp.toPx()),
                )
            }
            .clip(shape)
            .background(phone?.accent ?: accent.color)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        if (phone != null) Icon(Icons.image, contentDescription = null, Modifier.size(22.dp), tint = phone.onAccent)
    }
}

private const val ACCENTS_A_ROW = 5

private val Accent.label: Int
    get() = when (this) {
        Accent.Blue -> R.string.accent_blue
        Accent.Marigold -> R.string.accent_marigold
        Accent.Jade -> R.string.accent_jade
        Accent.Orchid -> R.string.accent_orchid
        Accent.Aqua -> R.string.accent_aqua
        Accent.Lime -> R.string.accent_lime
        Accent.Tangerine -> R.string.accent_tangerine
        Accent.Rose -> R.string.accent_rose
        Accent.Sand -> R.string.accent_sand
        Accent.Wallpaper -> R.string.accent_wallpaper
    }
