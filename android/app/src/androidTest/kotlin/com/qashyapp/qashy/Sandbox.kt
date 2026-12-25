package com.qashyapp.qashy

import android.content.Context
import android.content.ContextWrapper
import java.io.File
import java.util.UUID

/** Keeps a test's database and files in their own folder, away from the app's real ones. */
class Sandbox(base: Context) : ContextWrapper(base) {
    val root = File(base.cacheDir, "test-${UUID.randomUUID()}")
    override fun getFilesDir() = File(root, "files").apply { mkdirs() }
    override fun getNoBackupFilesDir() = File(root, "no-backup").apply { mkdirs() }

    // Android hands back a full path as it is, and Room asks for the file that way.
    override fun getDatabasePath(name: String) = if (name.startsWith("/")) File(name) else File(root, "databases/$name")
}
