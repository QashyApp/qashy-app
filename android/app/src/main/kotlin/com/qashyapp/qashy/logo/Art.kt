package com.qashyapp.qashy.logo

import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.PathParser

/** Ready to draw: the paths or picture behind a logo id. */
sealed interface Drawing {
    /** Paths on a [width] by [height] grid that starts at [top]. */
    class Shapes(
        val width: Float,
        val height: Float,
        val top: Float,
        val parts: List<Pair<Path, Boolean>>,
        val color: Int?,
    ) : Drawing

    class Picture(val image: ImageBitmap, val oneColour: Boolean, val color: Int?, val dark: Boolean) : Drawing

    /** A picture of the user's own, which fills its tile. */
    class Own(val image: ImageBitmap) : Drawing
}

private const val MOST_SIDE = 1024

/** A square's four sides, apart: what has no category. Not offered among the icons to pick. */
private const val NONE = "M360-804h240a44 44 0 0 1 0 88H360a44 44 0 0 1 0-88zM360-244h240a44 44 0 0 1 0 88H360a44 44 0 0 1 0-88z" +
    "M156-600a44 44 0 0 1 88 0v240a44 44 0 0 1-88 0zM716-600a44 44 0 0 1 88 0v240a44 44 0 0 1-88 0z"

/**
 * Turns a logo id into something to draw: "icon:…" for a category icon, "logo:…" for the bundled
 * library and "image:…" for the user's own pictures.
 */
class Art(val library: LogoLibrary, private val ownImage: suspend (String) -> ByteArray?) {

    private val cache = LruCache<String, Drawing>(400)

    /** Shows a picture that has been picked but not saved yet. */
    fun preview(id: String, bytes: ByteArray) {
        decode(bytes)?.let { cache.put(id, Drawing.Own(it)) }
    }

    /** Drops the user's own pictures from memory, as locking should. */
    fun forgetOwn() {
        cache.snapshot().keys.filter { it.startsWith("image:") }.forEach { cache.remove(it) }
    }

    fun peek(id: String): Drawing? = cache.get(id) ?: icon(id)

    suspend fun load(id: String): Drawing? {
        peek(id)?.let { return it }
        val made = when (id.substringBefore(':')) {
            "logo" -> library.load(id.substringAfter(':'))?.let { (entry, mark) -> draw(entry, mark) }
            "image" -> try {
                ownImage(id.substringAfter(':'))?.let(::decode)?.let { Drawing.Own(it) }
            } catch (error: kotlin.coroutines.cancellation.CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
            else -> null
        }
        return made?.also { cache.put(id, it) }
    }

    private fun icon(id: String): Drawing? {
        if (!id.startsWith("icon:")) return null
        val name = id.substringAfter(':')
        val data = (if (name == "none") NONE else CategoryIcons.paths[name]) ?: return null
        return Drawing.Shapes(960f, 960f, -960f, listOf(path(data) to false), null).also { cache.put(id, it) }
    }

    private fun draw(entry: LogoEntry, mark: Mark): Drawing? = when (mark) {
        is Mark.Filled -> Drawing.Shapes(mark.width, mark.height, 0f, listOf(path(mark.path) to false), entry.color)
        is Mark.Lines -> Drawing.Shapes(
            mark.width,
            mark.height,
            0f,
            mark.parts.map { part -> path(part.path).also { path -> part.matrix?.let { apply(it, path) } } to part.stroke },
            entry.color,
        )
        is Mark.Picture -> decode(mark.bytes)?.let { Drawing.Picture(it, mark.oneColour, entry.color, entry.dark) }
    }

    private fun path(data: String): Path = PathParser().parsePathString(data).toPath()

    /** [matrix] in SVG's order: a, b, c, d, e, f. */
    private fun apply(matrix: FloatArray, path: Path) {
        val (a, b, c, d, e) = matrix
        val f = matrix[5]
        path.asAndroidPath().transform(Matrix().apply { setValues(floatArrayOf(a, c, e, b, d, f, 0f, 0f, 1f)) })
    }

    /** Null when it is no picture. A huge one, as a made-up backup could hold, is read smaller. */
    private fun decode(bytes: ByteArray): ImageBitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
        var sample = 1
        while (maxOf(size.outWidth, size.outHeight) / sample > MOST_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    }
}
