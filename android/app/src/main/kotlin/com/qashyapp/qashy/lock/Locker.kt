package com.qashyapp.qashy.lock

import android.content.Context
import android.util.AtomicFile
import com.qashyapp.qashy.data.write
import com.qashyapp.qashy.db.DatabaseFile
import com.qashyapp.qashy.db.QashyDatabase
import java.io.File
import javax.crypto.Cipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Owns the database and everything that opens it. Every change goes through one queue, so two taps
 * can't rewrite the file at once.
 */
class Locker(
    context: Context,
    private val file: DatabaseFile,
    private val vaults: KeyVault,
    private val deviceKey: DeviceKey = DeviceKey(),
    /** Run on every opening, before anything else sees the records. */
    private val opening: suspend (QashyDatabase) -> Unit = {},
) {
    /** Backed up with the database, or the backup could never be opened. */
    private val vaultFile = AtomicFile(File(context.filesDir, "vault"))

    /** Only this phone can read it, so it stays out of backups. */
    private val shortcutFile = AtomicFile(File(context.noBackupFilesDir, "biometric"))

    private val queue = Mutex()
    private val _opened = MutableStateFlow<QashyDatabase?>(null)

    /** The database while it is open. Screens watch this, as locking closes it. */
    val opened: StateFlow<QashyDatabase?> = _opened.asStateFlow()

    private var database: QashyDatabase?
        get() = _opened.value
        set(value) {
            _opened.value = value
        }

    /** Held only while open, to rewrite the file or to set up the biometric shortcut. */
    private var key: ByteArray? = null

    private val _passwordOn = MutableStateFlow(file.isEncrypted())
    private val _shortcutOn = MutableStateFlow(shortcutFile.baseFile.exists())

    /** Whether the password lock is on. Read from the database file itself. */
    val passwordOn: StateFlow<Boolean> = _passwordOn.asStateFlow()

    /** Whether biometrics can open the password lock. */
    val shortcutOn: StateFlow<Boolean> = _shortcutOn.asStateFlow()

    /** Whether there are records on this phone at all. */
    val hasRecords: Boolean get() = file.exists()

    /** The open database. Fails while a password is still needed. */
    suspend fun database(): QashyDatabase = locked {
        database ?: run {
            check(!file.isEncrypted()) { "Locked" }
            ready(file.open(null))
        }
    }

    /** False when the password is wrong. */
    suspend fun unlock(password: CharSequence): Boolean = locked {
        val vault = readVault() ?: return@locked false
        val found = withBytes(password) { vaults.unlock(vault, it) } ?: return@locked false
        open(found)
        true
    }

    /** The cipher to show the biometric prompt, or null when there is no shortcut to use. */
    suspend fun shortcutCipher(): Cipher? = locked {
        val (iv, _) = readShortcut() ?: return@locked null
        deviceKey.decryptCipher(iv) ?: run {
            forgetShortcut()
            null
        }
    }

    /** Opens with the cipher the biometric prompt has just unlocked. */
    suspend fun unlock(cipher: Cipher): Boolean = locked {
        val (_, wrapped) = readShortcut() ?: return@locked false
        open(cipher.doFinal(wrapped))
        true
    }

    /** Closes the database and forgets its key. */
    suspend fun lock() = locked { close() }

    /** Turns the password lock on. */
    suspend fun setPassword(password: CharSequence) = locked {
        check(!file.isEncrypted())
        // A shortcut left over from an earlier password holds a key that no longer opens anything.
        forgetShortcut()
        val fresh = vaults.newDatabaseKey()
        // The vault is written first: a key without a locked file is harmless, the reverse is lost data.
        writeVault(withBytes(password) { vaults.lock(fresh, it) })
        close()
        try {
            file.rekey(from = null, to = fresh)
        } catch (error: Exception) {
            // Nothing was replaced: the records are as they were, and open again.
            vaultFile.delete()
            ready(file.open(null))
            throw error
        }
        open(fresh)
        // During first setup there is no file yet. A first read creates it, already locked.
        checkNotNull(database).budgets().all()
    }

    /** False when the old password is wrong. The data is not rewritten. */
    suspend fun changePassword(old: CharSequence, new: CharSequence): Boolean = locked {
        val vault = readVault() ?: return@locked false
        val found = withBytes(old) { vaults.unlock(vault, it) } ?: return@locked false
        writeVault(withBytes(new) { vaults.lock(found, it) })
        found.fill(0)
        true
    }

    /** Turns the password lock off. False when the password is wrong. */
    suspend fun removePassword(password: CharSequence): Boolean = locked {
        val vault = readVault() ?: return@locked false
        val found = withBytes(password) { vaults.unlock(vault, it) } ?: return@locked false
        close()
        try {
            file.rekey(from = found, to = null)
        } catch (error: Exception) {
            // Still under the password, and open as it was.
            open(found)
            throw error
        }
        found.fill(0)
        vaultFile.delete()
        forgetShortcut()
        ready(file.open(null))
        true
    }

    /** A cipher for the biometric prompt that will lock the database key for this phone. */
    suspend fun newShortcutCipher(): Cipher = locked { deviceKey.encryptCipher() }

    /** Saves the shortcut with the cipher the prompt has just unlocked. The database must be open. */
    suspend fun saveShortcut(cipher: Cipher) = locked {
        val current = checkNotNull(key) { "Locked" }
        val wrapped = cipher.doFinal(current)
        shortcutFile.write { out ->
            out.write(cipher.iv.size)
            out.write(cipher.iv)
            out.write(wrapped)
        }
        _shortcutOn.value = true
    }

    suspend fun removeShortcut() = locked { forgetShortcut() }

    /** Deletes the database and both ways into it. Nothing can bring it back. */
    suspend fun erase() = locked {
        close()
        file.delete()
        vaultFile.delete()
        forgetShortcut()
    }

    private suspend fun open(found: ByteArray) {
        close()
        key = found
        try {
            ready(file.open(found))
        } catch (error: Throwable) {
            key?.fill(0)
            key = null
            throw error
        }
    }

    private suspend fun ready(fresh: QashyDatabase): QashyDatabase {
        try {
            opening(fresh)
        } catch (error: Throwable) {
            fresh.close()
            throw error
        }
        database = fresh
        return fresh
    }

    private fun close() {
        val closing = database
        // Told first, so screens stop reading before the file shuts.
        database = null
        closing?.close()
        key?.fill(0)
        key = null
    }

    private fun forgetShortcut() {
        shortcutFile.delete()
        deviceKey.delete()
        _shortcutOn.value = false
    }

    private fun readVault(): Vault? = runCatching { vaultFile.readFully() }.getOrNull()?.let(Vault::fromBytes)

    private fun writeVault(vault: Vault) = vaultFile.write { it.write(vault.toBytes()) }

    private fun readShortcut(): Pair<ByteArray, ByteArray>? {
        val bytes = runCatching { shortcutFile.readFully() }.getOrNull() ?: return null
        val ivSize = bytes.firstOrNull()?.toInt() ?: return null
        if (ivSize <= 0 || bytes.size <= 1 + ivSize) return null
        return bytes.copyOfRange(1, 1 + ivSize) to bytes.copyOfRange(1 + ivSize, bytes.size)
    }

    private suspend fun <T> locked(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        queue.withLock {
            try {
                block()
            } finally {
                _passwordOn.value = file.isEncrypted()
            }
        }
    }
}
