package com.qashyapp.qashy.logo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SIDE = 128

/** A picture the user picked, not saved yet. [id] is the logo id it will have. */
class PickedImage(val id: String, val bytes: ByteArray) {
    /** The id of its row in the database. */
    val key: String get() = id.substringAfter(':')

    companion object {
        /**
         * A small square copy of the middle of the picture, or null when it can't be read. Encoding
         * it again also drops whatever the file carried, such as where it was taken.
         */
        suspend fun from(context: Context, uri: Uri): PickedImage? = withContext(Dispatchers.IO) {
            try {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val short = minOf(info.size.width, info.size.height).coerceAtLeast(1)
                    val long = maxOf(info.size.width, info.size.height)
                    val scale = minOf(SIDE.toFloat() / short, SIDE.toFloat() * 4 / long)
                    if (scale < 1) {
                        decoder.setTargetSize(
                            (info.size.width * scale).roundToInt().coerceAtLeast(1),
                            (info.size.height * scale).roundToInt().coerceAtLeast(1),
                        )
                    }
                }
                val side = minOf(bitmap.width, bitmap.height)
                val square = Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
                val out = ByteArrayOutputStream()
                square.compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, out)
                PickedImage("image:${UUID.randomUUID()}", out.toByteArray())
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
        }
    }
}
