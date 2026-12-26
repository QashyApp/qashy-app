package com.qashyapp.qashy.backup

import android.net.Uri
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.qashyapp.qashy.R
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Opening a picked backup file, asking for its password if it has one. */
class BackupOpener(
    private val backups: Backups,
    private val documents: Documents,
    private val scope: CoroutineScope,
    private val onOpened: (Backup) -> Unit,
) {
    /** A protected file waiting for its password. */
    var waiting by mutableStateOf<ByteArray?>(null)
        private set
    var wrong by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set

    /** Why the last file couldn't be opened, as a line to show. */
    var problem by mutableStateOf<Int?>(null)
    val password = TextFieldState()
    private var job: Job? = null

    fun picked(uri: Uri?) {
        if (uri == null) return
        cancel()
        attempt {
            val file = documents.read(uri)
            if (backups.isProtected(file)) waiting = file else onOpened(checkNotNull(backups.read(file, null)))
        }
    }

    fun unlock() {
        val file = waiting ?: return
        val typed = password.text
        if (typed.isEmpty()) return
        attempt {
            val backup = backups.read(file, typed)
            if (backup == null) {
                wrong = true
            } else {
                cancel()
                onOpened(backup)
            }
        }
    }

    fun typing() {
        wrong = false
    }

    /** Drops the file, and whatever is still being done with it. */
    fun forget() {
        job?.cancel()
        cancel()
    }

    fun cancel() {
        waiting = null
        wrong = false
        problem = null
        password.clearText()
    }

    private fun attempt(work: suspend () -> Unit) {
        if (busy) return
        busy = true
        job = scope.launch {
            try {
                work()
            } catch (error: CancellationException) {
                throw error
            } catch (_: OutOfMemoryError) {
                cancel()
                problem = R.string.backup_too_large
            } catch (_: NewerBackup) {
                cancel()
                problem = R.string.restore_newer
            } catch (_: Exception) {
                cancel()
                problem = R.string.restore_not_backup
            } finally {
                busy = false
            }
        }
    }
}
