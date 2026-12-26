package com.qashyapp.qashy.backup

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.result.contract.ActivityResultContract
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The largest backup there is: what is read in, so also the most that is written out. */
const val MOST_BACKUP_BYTES = 64 * 1024 * 1024

/** A file to be created where the person chooses. */
class NewFile(val name: String, val type: String)

/** Android's "save as" picker. */
class SaveAs : ActivityResultContract<NewFile, Uri?>() {
    override fun createIntent(context: Context, input: NewFile) = Intent(Intent.ACTION_CREATE_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE)
        .setType(input.type)
        .putExtra(Intent.EXTRA_TITLE, input.name)

    override fun parseResult(resultCode: Int, intent: Intent?) = intent?.data.takeIf { resultCode == Activity.RESULT_OK }
}

/** Reading and writing the files picked with Android's picker, which needs no permission. */
class Documents(private val resolver: ContentResolver) {

    suspend fun read(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        checkNotNull(resolver.openInputStream(uri)).use { from ->
            val all = ByteArrayOutputStream()
            val block = ByteArray(64 * 1024)
            while (true) {
                val size = from.read(block)
                if (size < 0) break
                // Far more than any backup: whatever was picked, it isn't one.
                if (all.size() + size > MOST_BACKUP_BYTES) throw BadBackup()
                all.write(block, 0, size)
            }
            all.toByteArray()
        }
    }

    suspend fun write(uri: Uri, bytes: ByteArray) = withContext(Dispatchers.IO) {
        checkNotNull(resolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
    }

    /** Removes a file the picker made that couldn't be filled. Not every place allows it. */
    suspend fun delete(uri: Uri) = withContext(Dispatchers.IO) {
        runCatching { DocumentsContract.deleteDocument(resolver, uri) }
        Unit
    }
}
