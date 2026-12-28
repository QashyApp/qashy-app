package com.qashyapp.qashy.backup

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.text.TextAutoSize
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.db.Counts
import com.qashyapp.qashy.expense.Calculator
import com.qashyapp.qashy.sync.listed
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.DangerButton
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.Notice
import com.qashyapp.qashy.ui.PasswordField
import com.qashyapp.qashy.ui.QuietButton
import com.qashyapp.qashy.ui.Segmented
import com.qashyapp.qashy.ui.Sheet
import com.qashyapp.qashy.ui.SheetButton
import com.qashyapp.qashy.ui.SwitchRow
import com.qashyapp.qashy.ui.Warning
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Settings' way out and back in for the data: export, and restoring a backup. */
@Composable
fun DataSection(backup: BackupViewModel) {
    // Both stay here while the pickers are open, so their answers find their way back.
    val save = rememberLauncherForActivityResult(SaveAs()) { backup.saveTo(it) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { backup.opener.picked(it) }
    LaunchedEffect(backup.toSave) {
        backup.toSave?.let {
            save.launch(it)
            backup.pickerOpened()
        }
    }
    LaunchedEffect(backup.opener.problem) {
        backup.opener.problem?.let {
            backup.notices.show(Notice(it))
            backup.opener.problem = null
        }
    }

    Text(
        stringResource(R.string.your_data),
        color = Qashy.colors.muted,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 4.dp, top = Qashy.room.section, bottom = Qashy.room.gap).semantics { heading() },
    )
    Column(
        Modifier
            .fillMaxWidth()
            .pane(Qashy.colors.card, rounded(28.dp))
            .padding(horizontal = Qashy.room.inside, vertical = 4.dp),
    ) {
        DataRow(stringResource(R.string.export), stringResource(R.string.export_detail), backup::openExport)
        HorizontalDivider(color = Qashy.colors.line)
        // Any file may be picked: phones don't agree on what a backup's kind is called.
        DataRow(stringResource(R.string.restore), stringResource(R.string.restore_detail)) { pick.launch(arrayOf("*/*")) }
    }

    if (backup.exporting) ExportSheet(backup)
    OpenBackupSheet(backup.opener)
    backup.found?.let { RestoreSheet(backup, it) }
}

@Composable
private fun DataRow(title: String, detail: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = Qashy.room.row),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(detail, color = Qashy.colors.muted, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.forward, contentDescription = null, Modifier.size(18.dp), tint = Qashy.colors.muted)
    }
}

@Composable
private fun ExportSheet(backup: BackupViewModel) {
    Sheet(stringResource(R.string.export), backup::closeExport) { _ ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Segmented(
                options = ExportKind.entries,
                selected = backup.kind,
                label = {
                    stringResource(if (it == ExportKind.Backup) R.string.export_backup else R.string.export_spreadsheet)
                },
                onSelect = { backup.kind = it },
            )
            val asBackup = backup.kind == ExportKind.Backup
            Text(
                stringResource(if (asBackup) R.string.backup_detail else R.string.spreadsheet_detail),
                color = Qashy.colors.muted,
            )
            if (!asBackup) {
                Warning(stringResource(R.string.spreadsheet_warning))
            } else {
                SwitchRow(stringResource(R.string.backup_protect), "", backup.protect, { backup.protect = it })
                if (backup.protect) {
                    PasswordField(backup.password, stringResource(R.string.backup_password_hint), false, ImeAction.Next)
                    PasswordField(
                        backup.repeated,
                        stringResource(R.string.password_repeat_hint),
                        false,
                        ImeAction.Done,
                        onDone = backup::save,
                    )
                    val typed = backup.repeated.text
                    val differs = typed.isNotEmpty() && !backup.password.text.startsWith(typed)
                    Text(
                        stringResource(if (differs) R.string.password_mismatch else R.string.backup_forgotten),
                        color = if (differs) Qashy.colors.over else Qashy.colors.muted,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                } else {
                    Warning(stringResource(R.string.backup_open_warning))
                }
            }
            SheetButton(
                stringResource(
                    when {
                        backup.busy -> R.string.preparing
                        asBackup -> R.string.save_backup
                        else -> R.string.save_spreadsheet
                    },
                ),
                backup::save,
                Modifier.fillMaxWidth(),
                filled = true,
                enabled = backup.canSave && !backup.busy,
            )
        }
    }
}

private val savedAt = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.ENGLISH)

/** The last look before everything on the phone is replaced, with both sides counted. */
@Composable
private fun RestoreSheet(backup: BackupViewModel, found: Backup) {
    Sheet(stringResource(R.string.restore_title), backup::keep) { close ->
        val phone by produceState<Counts?>(null, found) { value = backup.onPhone() }
        // The others of the sync group, who get this backup too.
        val others by produceState<List<String>?>(null, found) { value = backup.others() }
        val saved = Instant.ofEpochMilli(found.createdAt).atZone(ZoneId.systemDefault()).format(savedAt)
        Text(stringResource(R.string.restore_saved_on, saved), color = Qashy.colors.muted)
        Column(
            Modifier
                .fillMaxWidth()
                .background(Qashy.colors.well, rounded(22.dp))
                .padding(horizontal = 18.dp, vertical = 12.dp),
        ) {
            val theirs = found.counts
            val heads = listOf(stringResource(R.string.export_backup), stringResource(R.string.restore_column_phone))
            val rows = listOf<Pair<Int, (Counts) -> Int>>(
                R.string.restore_expenses to { it.expenses },
                R.string.restore_budgets to { it.budgets },
                R.string.restore_subscriptions to { it.subscriptions },
                R.string.categories to { it.categories },
            )
            // Only as wide as what is in them, so that the names keep their room. A heading of two
            // words may take two lines.
            val width = columnWidth(
                numbers = rows.flatMap { (_, of) -> listOfNotNull(theirs, phone).map { Calculator.grouped("${of(it)}") } },
                words = heads.flatMap { it.split(' ') },
            )
            CountRow("", heads[0], heads[1], width, header = true)
            rows.forEach { (name, of) ->
                CountRow(stringResource(name), Calculator.grouped("${of(theirs)}"), phone?.let { Calculator.grouped("${of(it)}") }, width)
            }
        }
        val group = others.orEmpty()
        Warning(
            if (group.isEmpty()) {
                stringResource(R.string.restore_warning)
            } else {
                val two = group.size == 1
                stringResource(
                    if (two) R.string.restore_group_warning_two else R.string.restore_group_warning,
                    listed(listOf(stringResource(R.string.pair_this)) + group),
                )
            },
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            DangerButton(
                when {
                    backup.busy -> stringResource(R.string.restoring)
                    group.isEmpty() -> stringResource(R.string.restore_confirm)
                    group.size == 1 -> stringResource(R.string.restore_group_confirm_two)
                    else -> stringResource(R.string.restore_group_confirm, group.size + 1)
                },
                backup::restore,
                enabled = !backup.busy && phone != null && others != null,
            )
            QuietButton(stringResource(R.string.cancel), onClick = { close(backup::keep) })
        }
    }
}

private val countStyle: TextStyle get() = QashyText.title.copy(fontSize = 16.sp, lineHeight = 20.sp)

/** The width a count column needs for its widest number or heading word. */
@Composable
private fun columnWidth(numbers: List<String>, words: List<String>): Dp {
    val measurer = rememberTextMeasurer()
    val number = countStyle.copy(fontWeight = FontWeight.Bold)
    val head = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
    val widest = maxOf(
        numbers.maxOfOrNull { measurer.measure(it, number).size.width } ?: 0,
        words.maxOfOrNull { measurer.measure(it, head).size.width } ?: 0,
    )
    return with(LocalDensity.current) { widest.toDp() } + 12.dp
}

@Composable
private fun CountRow(name: String, backup: String, phone: String?, width: Dp, header: Boolean = false) {
    Row(Modifier.fillMaxWidth().heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically) {
        val style = if (header) MaterialTheme.typography.bodySmall else countStyle
        // A long name in large text shrinks to fit: it never breaks in the middle.
        Text(
            name,
            Modifier.weight(1f),
            color = Qashy.colors.muted,
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = LocalTextStyle.current.fontSize),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(backup, Modifier.width(width), style = style, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
        Text(
            phone.orEmpty(),
            Modifier.width(width),
            style = style,
            fontWeight = FontWeight.Bold,
            color = Qashy.colors.muted,
            textAlign = TextAlign.End,
        )
    }
}
