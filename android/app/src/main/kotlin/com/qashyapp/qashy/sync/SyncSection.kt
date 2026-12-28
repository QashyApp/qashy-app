package com.qashyapp.qashy.sync

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qashyapp.qashy.R
import com.qashyapp.qashy.backup.BackupViewModel
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.DangerButton
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.Notice
import com.qashyapp.qashy.ui.Sheet
import com.qashyapp.qashy.ui.SheetButton
import com.qashyapp.qashy.ui.SheetField
import com.qashyapp.qashy.ui.SwitchRow
import kotlinx.coroutines.delay

/** Settings' sync group: the other phones, and how readily this one hears from them. */
@Composable
fun SyncSection(
    sync: SyncViewModel?,
    backup: BackupViewModel,
    background: Boolean,
    instant: Boolean,
    locked: Boolean,
    pairAgain: Boolean,
) {
    Text(
        stringResource(R.string.sync_group),
        color = Qashy.colors.muted,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 4.dp, top = Qashy.room.section, bottom = Qashy.room.gap).semantics { heading() },
    )
    if (Build.VERSION.SDK_INT >= SYNC_ANDROID && sync != null) {
        Group(sync, backup, background, instant, locked, pairAgain)
    } else {
        Card { Line(stringResource(R.string.sync_start), stringResource(R.string.sync_needs_android)) }
    }
}

@RequiresApi(SYNC_ANDROID)
@Composable
private fun Group(
    sync: SyncViewModel,
    backup: BackupViewModel,
    background: Boolean,
    instant: Boolean,
    locked: Boolean,
    pairAgain: Boolean,
) {
    val all by sync.devices.collectAsStateWithLifecycle(null)
    val devices = all ?: return
    val nearby = rememberNearby(sync::permitted) { backup.notices.show(Notice(R.string.sync_permission)) }
    // Android shows the instant switch's notification only if it may; the switch works either way.
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { sync.setInstant(true) }
    val context = LocalContext.current
    var shown by rememberSaveable { mutableStateOf<String?>(null) }
    val clock by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(20_000)
            value = System.currentTimeMillis()
        }
    }
    val add = { nearby(sync::openPairing) }

    Card {
        if (devices.isEmpty()) {
            val detail = if (pairAgain) R.string.sync_pair_again else R.string.sync_start_detail
            Line(stringResource(R.string.sync_start), stringResource(detail), add) { Forward() }
        } else {
            devices.forEach { device ->
                Line(device.name, ago(device.syncedAt, clock), { shown = device.id }, Icons.device) { Forward() }
                Divider()
            }
            var turns by remember { mutableIntStateOf(0) }
            val turn by animateFloatAsState(
                turns * 360f,
                tween(1200, easing = CubicBezierEasing(0.3f, 0f, 0.2f, 1f)),
                label = "turn",
            )
            val hint = when (sync.now) {
                SyncNow.Idle -> R.string.sync_now_detail
                SyncNow.Busy -> R.string.sync_busy
                SyncNow.Done -> R.string.sync_done
                SyncNow.Nobody -> R.string.sync_nobody
            }
            Line(
                stringResource(R.string.sync_now),
                stringResource(hint),
                {
                    nearby {
                        turns++
                        sync.syncNow()
                    }
                },
            ) {
                Icon(Icons.sync, contentDescription = null, Modifier.size(22.dp).rotate(turn), tint = Qashy.colors.muted)
            }
            Divider()
            SwitchRow(
                stringResource(R.string.sync_background),
                stringResource(R.string.sync_background_detail),
                background,
                { on -> if (on) nearby { sync.setBackground(true) } else sync.setBackground(false) },
            )
            Divider()
            SwitchRow(
                stringResource(R.string.sync_instant),
                stringResource(R.string.sync_instant_detail),
                instant,
                { on ->
                    if (!on) {
                        sync.setInstant(false)
                    } else {
                        nearby {
                            val granted = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                                PackageManager.PERMISSION_GRANTED
                            if (granted) sync.setInstant(true) else notify.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                },
            )
            Divider()
            Line(stringResource(R.string.sync_add), stringResource(R.string.sync_add_detail), add) { Forward() }
        }
    }
    if (locked && devices.isNotEmpty()) {
        Text(
            stringResource(R.string.sync_locked_note),
            Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp),
            color = Qashy.colors.muted,
            style = MaterialTheme.typography.bodySmall,
        )
    }

    devices.firstOrNull { it.id == shown }?.let { device ->
        DeviceSheet(device, ago(device.syncedAt, clock), sync) { shown = null }
    }
    sync.pairing?.let { flow ->
        // How many backups had been saved when this sheet came up.
        val before = remember(flow) { backup.saves }
        PairingSheet(flow, sync::closePairing, SaveFirst(backup.saves > before, backup::openExport))
    }
}

/**
 * Runs what it is handed once Android lets Qashy see the other phones on the Wi-Fi, asking first
 * if it has to.
 */
@RequiresApi(SYNC_ANDROID)
@Composable
fun rememberNearby(onGranted: () -> Unit, onDenied: () -> Unit): (() -> Unit) -> Unit {
    val context = LocalContext.current
    var waiting by remember { mutableStateOf<(() -> Unit)?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            onGranted()
            waiting?.invoke()
        } else {
            onDenied()
        }
        waiting = null
    }
    return { then ->
        if (context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED) {
            then()
        } else {
            waiting = then
            ask.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }
}

/** When a phone was last heard from, in words. */
@Composable
private fun ago(syncedAt: Long?, now: Long): String {
    if (syncedAt == null) return stringResource(R.string.sync_never)
    val minutes = ((now - syncedAt) / 60_000).coerceIn(0, 100_000_000).toInt()
    return when {
        minutes < 1 -> stringResource(R.string.sync_done)
        minutes < 60 -> pluralStringResource(R.plurals.synced_minutes, minutes, minutes)
        minutes < 24 * 60 -> pluralStringResource(R.plurals.synced_hours, minutes / 60, minutes / 60)
        else -> pluralStringResource(R.plurals.synced_days, minutes / (24 * 60), minutes / (24 * 60))
    }
}

@RequiresApi(SYNC_ANDROID)
@Composable
private fun DeviceSheet(device: Device, synced: String, sync: SyncViewModel, onDismiss: () -> Unit) {
    Sheet(device.name, onDismiss) { close ->
        val name = rememberTextFieldState(device.name)
        Text(synced, color = Qashy.colors.muted)
        SheetField(name, stringResource(R.string.device_name_hint), maxLength = 40)
        SheetButton(
            stringResource(R.string.save),
            {
                close {
                    sync.rename(device.id, name.text.toString())
                    onDismiss()
                }
            },
            Modifier.fillMaxWidth(),
            filled = true,
            enabled = name.text.isNotBlank(),
        )
        // There is no taking it back, so it is asked a second time.
        var removing by rememberSaveable { mutableStateOf(false) }
        if (!removing) {
            Box(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { removing = true },
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.device_remove, device.name), color = Qashy.colors.over, fontWeight = FontWeight.Bold)
            }
        } else {
            DangerButton(
                stringResource(R.string.device_remove_confirm, device.name),
                {
                    close {
                        sync.remove(device.id)
                        onDismiss()
                    }
                },
            )
        }
        Text(
            stringResource(R.string.device_remove_note),
            Modifier.fillMaxWidth(),
            color = Qashy.colors.muted,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Qashy.colors.card, rounded(28.dp))
            .padding(horizontal = Qashy.room.inside, vertical = 4.dp),
        content = content,
    )
}

@Composable
private fun Divider() = HorizontalDivider(color = Qashy.colors.line)

@Composable
private fun Forward() = Icon(Icons.forward, contentDescription = null, Modifier.size(18.dp), tint = Qashy.colors.muted)

/** A row of the card, that can be tapped when it has [onClick]. */
@Composable
private fun Line(
    title: String,
    detail: String,
    onClick: (() -> Unit)? = null,
    icon: ImageVector? = null,
    end: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = Qashy.room.row),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, Modifier.size(24.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(detail, color = Qashy.colors.muted, style = MaterialTheme.typography.bodySmall)
        }
        end()
    }
}
