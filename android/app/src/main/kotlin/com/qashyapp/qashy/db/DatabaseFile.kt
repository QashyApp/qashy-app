package com.qashyapp.qashy.db

import android.content.Context
import androidx.room3.Room
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import kotlinx.coroutines.Dispatchers
import net.zetetic.database.DatabaseErrorHandler
import net.zetetic.database.sqlcipher.SQLiteConnection
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SQLiteDatabaseHook
import net.zetetic.database.sqlcipher.driver.SQLCipherDriver

/**
 * The one database file, plain or encrypted. SQLCipher runs both, so both behave the same.
 * A null key means plain.
 */
class DatabaseFile(private val context: Context, name: String = "qashy.db") {

    private val file: File = context.getDatabasePath(name)

    init {
        System.loadLibrary("sqlcipher")
        // A conversion that was cut off leaves a second copy, which may be unencrypted.
        deleteNext()
    }

    private fun nextFile() = File(file.path + ".next")

    private fun deleteNext() {
        SQLiteDatabase.deleteDatabase(nextFile())
    }

    fun exists(): Boolean = file.exists()

    /**
     * The file says for itself whether it is encrypted, so no setting can disagree with it: a plain
     * SQLite file starts with a fixed line of text, an encrypted one with random bytes.
     */
    fun isEncrypted(): Boolean {
        if (file.length() < HEADER.size) return false
        val start = ByteArray(HEADER.size)
        file.inputStream().use { if (it.read(start) != start.size) return false }
        return !start.contentEquals(HEADER)
    }

    fun open(key: ByteArray?): QashyDatabase {
        file.parentFile?.mkdirs()
        return Room.databaseBuilder<QashyDatabase>(context, file.absolutePath)
            .setDriver(SQLCipherDriver(passphrase(key), WipeDeleted, keepTheFile, true))
            .setQueryCoroutineContext(Dispatchers.IO)
            .addCallback(SyncTriggers)
            .build()
    }

    /**
     * Rewrites the whole file under another key. The database must be closed. The old file is only
     * replaced once the new one is complete, so stopping half way loses nothing.
     */
    fun rekey(from: ByteArray?, to: ByteArray?) {
        if (!file.exists()) return
        deleteNext()
        try {
            replace(from, to)
        } catch (error: Exception) {
            // What there is of the new one may be unencrypted.
            deleteNext()
            throw error
        }
    }

    private fun replace(from: ByteArray?, to: ByteArray?) {
        val next = nextFile()
        // Without CREATE_IF_NECESSARY the new file can't be attached.
        val flags = SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY
        val database = SQLiteDatabase.openDatabase(file.path, passphrase(from), null, flags, keepTheFile, WipeDeleted)
        try {
            // execSQL and rawQuery report failures. rawExecSQL does not report them all.
            database.execSQL("ATTACH DATABASE ? AS next KEY ?", arrayOf(next.path, String(passphrase(to))))
            database.rawQuery("SELECT sqlcipher_export('next')").use { it.moveToFirst() }
            database.execSQL("PRAGMA next.user_version = ${database.version}")
            database.execSQL("DETACH DATABASE next")
        } finally {
            database.close()
        }
        // A leftover journal of the old file must not be applied to the new one.
        File(file.path + "-wal").delete()
        File(file.path + "-shm").delete()
        Files.move(next.toPath(), file.toPath(), ATOMIC_MOVE)
    }

    fun delete() {
        SQLiteDatabase.deleteDatabase(file)
        deleteNext()
    }

    /** SQLCipher takes a ready-made 32-byte key in this form, skipping its own password stretching. */
    private fun passphrase(key: ByteArray?): ByteArray =
        if (key == null) ByteArray(0) else "x'${key.joinToString("") { "%02x".format(it) }}'".toByteArray()

    private companion object {
        val HEADER = "SQLite format 3\u0000".toByteArray()

        /** SQLCipher's default handler deletes a file it can't read, such as after a wrong key. Never. */
        val keepTheFile = DatabaseErrorHandler { _, error -> throw error }

        /** Deleted rows are overwritten with zeros, not just marked free. */
        object WipeDeleted : SQLiteDatabaseHook {
            override fun preKey(connection: SQLiteConnection) = Unit

            override fun postKey(connection: SQLiteConnection) {
                connection.executeForLong("PRAGMA secure_delete = ON", emptyArray(), null)
            }
        }
    }
}
