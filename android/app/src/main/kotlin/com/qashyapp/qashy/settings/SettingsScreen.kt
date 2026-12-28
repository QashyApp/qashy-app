package com.qashyapp.qashy.settings

import android.content.pm.PackageManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qashyapp.qashy.R
import com.qashyapp.qashy.backup.BackupViewModel
import com.qashyapp.qashy.backup.DataSection
import com.qashyapp.qashy.budget.BudgetViewModel
import com.qashyapp.qashy.category.CategoriesViewModel
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.StartTab
import com.qashyapp.qashy.db.UNCATEGORIZED
import com.qashyapp.qashy.lock.Biometrics
import com.qashyapp.qashy.sync.SyncSection
import com.qashyapp.qashy.sync.SyncViewModel
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.held
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.DialogButton
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.Segmented
import com.qashyapp.qashy.ui.SwitchRow
import com.qashyapp.qashy.ui.TabScreen
import com.qashyapp.qashy.ui.rememberConfirm

@Composable
fun SettingsScreen(
    settings: Settings,
    security: SecurityViewModel,
    biometrics: Biometrics,
    categories: CategoriesViewModel,
    budgets: BudgetViewModel,
    backup: BackupViewModel,
    sync: SyncViewModel?,
    passwordOn: Boolean,
    onStartTab: (StartTab) -> Unit,
    onCategories: () -> Unit,
    onAppearance: () -> Unit,
) {
    val all by categories.categories.collectAsStateWithLifecycle(null)
    var credits by rememberSaveable { mutableStateOf(false) }
    TabScreen(stringResource(R.string.tab_settings)) {
        LinkRow(stringResource(R.string.appearance), "", onAppearance, above = 0.dp)
        StartCard(settings.startTab, onStartTab)
        HistoryCard(settings.preserveHistory, budgets)
        LinkRow(stringResource(R.string.categories), all?.count { it.id != UNCATEGORIZED }?.toString().orEmpty(), onCategories)
        SecuritySection(settings, security, biometrics)
        SyncSection(sync, backup, settings.backgroundSync, settings.instantSync, passwordOn, settings.pairAgain)
        DataSection(backup)
        LinkRow(stringResource(R.string.credits), "", { credits = true })
        AppVersion()
    }
    if (credits) CreditsSheet(onDismiss = { credits = false })
}

/** The tab Qashy opens on. */
@Composable
private fun StartCard(start: StartTab, onStart: (StartTab) -> Unit) {
    Column(
        Modifier
            .padding(top = Qashy.room.between)
            .fillMaxWidth()
            .pane(Qashy.colors.card, rounded(28.dp))
            .padding(Qashy.room.inside),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.open_on), fontWeight = FontWeight.SemiBold)
        Segmented(
            options = StartTab.entries,
            selected = start,
            label = { stringResource(it.label) },
            onSelect = onStart,
        )
        Text(
            stringResource(R.string.open_on_note, stringResource(start.label)),
            color = Qashy.colors.muted,
            fontSize = 13.sp,
            lineHeight = 18.sp,
        )
    }
}

private val StartTab.label
    get() = when (this) {
        StartTab.Home -> R.string.tab_home
        StartTab.Budget -> R.string.tab_budget
        StartTab.Subs -> R.string.tab_subs
    }

/** Which Qashy this is, for telling one build from another. */
@Composable
private fun AppVersion() {
    val context = LocalContext.current
    val version = remember {
        context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0)).versionName.orEmpty()
    }
    Text(
        stringResource(R.string.app_version, version),
        Modifier.fillMaxWidth().padding(top = Qashy.room.between),
        color = Qashy.colors.muted,
        fontSize = 13.sp,
        textAlign = TextAlign.Center,
    )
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
            .padding(top = Qashy.room.between)
            .pane(Qashy.colors.card, rounded(24.dp))
            .padding(horizontal = Qashy.room.inside),
    )
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.forget_title)) },
            text = { Text(stringResource(R.string.forget_detail)) },
            confirmButton = {
                DialogButton(stringResource(R.string.delete), {
                    asking = false
                    confirm()
                    budgets.setPreserveHistory(false)
                })
            },
            dismissButton = { DialogButton(stringResource(R.string.cancel), { asking = false }) },
            containerColor = Qashy.colors.sheet,
        )
    }
}

/** A card that opens something. */
@Composable
private fun LinkRow(title: String, value: String, onClick: () -> Unit, above: Dp = Qashy.room.between) {
    Row(
        Modifier
            .padding(top = above)
            .fillMaxWidth()
            .held(rounded(24.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .pane(Qashy.colors.card, rounded(24.dp))
            .heightIn(min = (Qashy.room.row - 8.dp).coerceAtLeast(48.dp))
            .padding(horizontal = Qashy.room.inside),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
        Text(value, color = Qashy.colors.muted)
        Icon(Icons.forward, contentDescription = null, Modifier.size(18.dp), tint = Qashy.colors.muted)
    }
}
