package com.qashyapp.qashy.backup

import android.net.Uri
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qashyapp.qashy.R
import com.qashyapp.qashy.db.Counts
import com.qashyapp.qashy.lock.MIN_PASSWORD
import com.qashyapp.qashy.ui.Notice
import com.qashyapp.qashy.ui.Notices
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ExportKind { Backup, Spreadsheet }

/** Export and restore from Settings. */
class BackupViewModel(
    private val backups: Backups,
    private val documents: Documents,
    /** How often the app has locked. */
    locks: Flow<Int>,
) : ViewModel() {
    var exporting by mutableStateOf(false)
        private set
    var kind by mutableStateOf(ExportKind.Backup)
    var protect by mutableStateOf(true)
    val password = TextFieldState()
    val repeated = TextFieldState()

    /** The file is being made, or a backup is being put back. */
    var busy by mutableStateOf(false)
        private set

    /** How many backups have been saved, for whoever asked for one to see it happen. */
    var saves by mutableIntStateOf(0)
        private set

    /** Set once the file is ready, for the screen to open the picker with. */
    var toSave by mutableStateOf<NewFile?>(null)
        private set
    private var ready: ByteArray? = null
    private var preparing: Job? = null

    /** An opened backup, waiting for a yes before it replaces everything. */
    var found by mutableStateOf<Backup?>(null)
        private set

    val opener = BackupOpener(backups, documents, viewModelScope) { found = it }
    val notices = Notices(viewModelScope) {}

    init {
        viewModelScope.launch { locks.drop(1).collect { forget() } }
    }

    val canSave: Boolean
        get() = kind == ExportKind.Spreadsheet || !protect ||
            (password.text.length >= MIN_PASSWORD && password.text.toString() == repeated.text.toString())

    fun openExport() {
        closeExport()
        kind = ExportKind.Backup
        protect = true
        exporting = true
    }

    /** A file still being made is dropped too, or its picker would come up later out of nowhere. */
    fun closeExport() {
        preparing?.cancel()
        exporting = false
        password.clearText()
        repeated.clearText()
    }

    /**
     * A backup is everything there is, so locking drops the passwords, an opened backup and a file
     * that was being made. A file whose place is being picked stays: it was asked for.
     */
    private fun forget() {
        if (toSave != null) {
            toSave = null
            ready = null
        }
        found = null
        opener.forget()
        closeExport()
    }

    fun save() {
        if (busy || !canSave) return
        preparing = attempt(R.string.export_failed) {
            val date = LocalDate.now()
            val file = when {
                kind == ExportKind.Spreadsheet -> {
                    ready = backups.spreadsheetExport()
                    NewFile("qashy-expenses-$date.csv", "text/csv")
                }

                protect -> {
                    ready = backups.export(password.text)
                    NewFile("qashy-backup-$date.qashy", "application/octet-stream")
                }

                else -> {
                    ready = backups.export(null)
                    NewFile("qashy-backup-$date.json", "application/json")
                }
            }
            toSave = file
        }
    }

    fun pickerOpened() {
        toSave = null
    }

    /** The place the person picked, or null when they didn't. */
    fun saveTo(uri: Uri?) {
        val bytes = ready
        ready = null
        if (uri == null) return
        busy = true
        viewModelScope.launch {
            try {
                documents.write(uri, checkNotNull(bytes))
                if (kind == ExportKind.Backup) saves++
                val saved = if (kind == ExportKind.Spreadsheet) R.string.spreadsheet_saved else R.string.backup_saved
                closeExport()
                notices.show(Notice(saved))
            } catch (error: CancellationException) {
                // Half a file is no backup.
                withContext(NonCancellable) { documents.delete(uri) }
                throw error
            } catch (_: Exception) {
                documents.delete(uri)
                notices.show(Notice(R.string.export_failed))
            } finally {
                busy = false
            }
        }
    }

    suspend fun onPhone(): Counts = backups.onPhone()

    suspend fun others(): List<String> = backups.others()

    fun keep() {
        found = null
    }

    fun restore() {
        val backup = found ?: return
        if (busy) return
        attempt(R.string.restore_failed) {
            backups.restore(backup)
            found = null
            val count = backup.expenses.size
            notices.show(
                if (count == 1) Notice(R.string.restored_one) else Notice(R.string.restored_many, count.toString()),
            )
        }
    }

    private fun attempt(ifNot: Int, work: suspend () -> Unit): Job {
        busy = true
        return viewModelScope.launch {
            try {
                work()
            } catch (error: CancellationException) {
                throw error
            } catch (_: BackupTooLarge) {
                notices.show(Notice(R.string.backup_too_large))
            } catch (_: OutOfMemoryError) {
                // All of it is in memory at once, and a phone only has so much for one app.
                found = null
                notices.show(Notice(R.string.backup_too_large))
            } catch (_: Exception) {
                found = null
                notices.show(Notice(ifNot))
            } finally {
                busy = false
            }
        }
    }
}
