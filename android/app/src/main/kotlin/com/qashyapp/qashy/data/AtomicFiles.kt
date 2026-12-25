package com.qashyapp.qashy.data

import android.util.AtomicFile
import java.io.OutputStream

/** Replaces the file's content: all of it, or none. */
internal inline fun AtomicFile.write(block: (OutputStream) -> Unit) {
    val stream = startWrite()
    try {
        block(stream)
        finishWrite(stream)
    } catch (error: Throwable) {
        failWrite(stream)
        throw error
    }
}
