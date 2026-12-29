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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Opening a picked backup file, asking for its password if it has one. */
class BackupOpener internal constructor(
    private val read: suspend (Uri) -> ByteArray,
    private val isProtected: (ByteArray) -> Boolean,
    private val open: suspend (ByteArray, CharSequence?) -> Backup?,
    private val scope: CoroutineScope,
    private val onOpened: (Backup) -> Unit,
) {
    constructor(
        backups: Backups,
        documents: Documents,
        scope: CoroutineScope,
        onOpened: (Backup) -> Unit,
    ) : this(documents::read, backups::isProtected, backups::read, scope, onOpened)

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
    /** Bumped for every new attempt or forget, so a superseded job's result counts for nothing. */
    private var latest = 0
    /** Only one password derivation at a time, since a cancelled one may still be hashing. */
    private val decrypting = Mutex()

    fun picked(uri: Uri?) {
        if (uri == null) return
        load { read(uri) }
    }

    internal fun load(readFile: suspend () -> ByteArray) {
        forget()
        attempt { live ->
            val file = readFile()
            if (!live()) return@attempt
            if (isProtected(file)) {
                waiting = file
            } else {
                val backup = checkNotNull(open(file, null))
                if (live()) onOpened(backup)
            }
        }
    }

    fun unlock() {
        if (busy) return
        val file = waiting ?: return
        val typed = password.text
        if (typed.isEmpty()) return
        attempt { live ->
            val backup = decrypting.withLock { open(file, typed) }
            if (!live()) return@attempt
            if (backup == null) {
                wrong = true
            } else {
                clear()
                onOpened(backup)
            }
        }
    }

    fun typing() {
        wrong = false
    }

    /** Drops the file, and whatever is still being done with it. */
    fun forget() {
        latest++
        job?.cancel()
        job = null
        busy = false
        clear()
    }

    private fun clear() {
        waiting = null
        wrong = false
        problem = null
        password.clearText()
    }

    private fun attempt(work: suspend (live: () -> Boolean) -> Unit) {
        val mine = ++latest
        job?.cancel()
        busy = true
        job = scope.launch {
            try {
                work { mine == latest }
            } catch (error: CancellationException) {
                throw error
            } catch (_: OutOfMemoryError) {
                fail(mine, R.string.backup_too_large)
            } catch (_: NewerBackup) {
                fail(mine, R.string.restore_newer)
            } catch (_: Exception) {
                fail(mine, R.string.restore_not_backup)
            } finally {
                if (mine == latest) busy = false
            }
        }
    }

    private fun fail(mine: Int, message: Int) {
        if (mine != latest) return
        clear()
        problem = message
    }
}
