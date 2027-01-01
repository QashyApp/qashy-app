package com.qashyapp.qashy.logo

import android.util.LruCache
import java.io.DataInputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** One logo of the bundled library. [color] is null for those shown on a plain tile. */
class LogoEntry(
    val key: String,
    val title: String,
    val color: Int?,
    /** A picture too dark to sit on a dark tile. */
    val dark: Boolean,
    internal val block: Int,
    internal val offset: Int,
    internal val length: Int,
)

/** What to draw for a logo. */
sealed interface Mark {
    /** One path, filled in one colour. */
    class Filled(val width: Float, val height: Float, val path: String) : Mark

    /** A line drawing. */
    class Lines(val width: Float, val height: Float, val parts: List<Part>) : Mark

    /** [matrix] is SVG's a, b, c, d, e, f. */
    class Part(val stroke: Boolean, val matrix: FloatArray?, val path: String)

    /** A small picture. With [oneColour] only its shape counts, and the app colours it. */
    class Picture(val bytes: ByteArray, val oneColour: Boolean) : Mark
}

/**
 * The logos packed by tools/pack-logos.mjs. Only the list of names is read up front; the drawings
 * are read a block at a time, as they are shown.
 */
class LogoLibrary(private val source: () -> InputStream) {

    private class Index(
        val entries: List<LogoEntry>,
        val byKey: Map<String, LogoEntry>,
        /** Where each block starts in the file, and how long it is. */
        val blocks: List<LongArray>,
    ) {
        val searchable by lazy { entries.map { normalise(it.title) } }
    }

    private val lock = Mutex()
    @Volatile private var index: Index? = null
    private val blocks = LruCache<Int, ByteArray>(6)
    private val marks = LruCache<String, Mark>(300)

    suspend fun entry(key: String): LogoEntry? = index().byKey[key]

    /** A mark already read, so a logo seen before shows at once. */
    fun peek(key: String): Pair<LogoEntry, Mark>? {
        val entry = index?.byKey?.get(key) ?: return null
        return marks.get(key)?.let { entry to it }
    }

    suspend fun load(key: String): Pair<LogoEntry, Mark>? {
        peek(key)?.let { return it }
        val index = index()
        val entry = index.byKey[key] ?: return null
        val bytes = block(index, entry.block)
        return withContext(Dispatchers.Default) {
            val mark = parse(bytes.copyOfRange(entry.offset, entry.offset + entry.length))
            marks.put(key, mark)
            entry to mark
        }
    }

    /** Names starting with what was typed first, then names containing it. No query gives all. */
    suspend fun search(query: String): List<LogoEntry> {
        val index = index()
        val wanted = normalise(query)
        if (wanted.isEmpty()) return index.entries
        return withContext(Dispatchers.Default) {
            val first = ArrayList<LogoEntry>()
            val rest = ArrayList<LogoEntry>()
            index.searchable.forEachIndexed { i, name ->
                if (name.startsWith(wanted)) first += index.entries[i] else if (wanted in name) rest += index.entries[i]
            }
            // The exact name leads, then the shortest.
            first.sortBy { it.title.length }
            first + rest
        }
    }

    private suspend fun index(): Index = index ?: lock.withLock {
        index ?: withContext(Dispatchers.IO) { readIndex() }.also { index = it }
    }

    private fun readIndex(): Index {
        DataInputStream(source().buffered()).use { file ->
            val magic = ByteArray(4).also(file::readFully)
            check(String(magic) == "QLG1") { "Not a logo library" }
            val length = file.readInt()
            val packed = ByteArray(length).also(file::readFully)
            val lines = GZIPInputStream(packed.inputStream()).bufferedReader().use { it.readLines() }
            val count = lines.first().toInt()
            val start = 8L + length
            val table = (1..count).map { i ->
                val (offset, size) = lines[i].split('\t')
                longArrayOf(start + offset.toLong(), size.toLong())
            }
            val entries = lines.subList(1 + count, lines.size).map { line ->
                val field = line.split('\t')
                LogoEntry(
                    key = field[0],
                    title = field[1],
                    color = field[2].takeIf { it != "-" }?.let { (0xFF000000 or it.toLong(16)).toInt() },
                    dark = 'd' in field[3],
                    block = field[4].toInt(),
                    offset = field[5].toInt(),
                    length = field[6].toInt(),
                )
            }.sortedBy { it.title.lowercase() }
            return Index(entries, entries.associateBy { it.key }, table)
        }
    }

    private suspend fun block(index: Index, number: Int): ByteArray = lock.withLock {
        blocks.get(number) ?: withContext(Dispatchers.IO) {
            val (offset, size) = index.blocks[number]
            source().use { file ->
                var toSkip = offset
                while (toSkip > 0) {
                    val skipped = file.skip(toSkip)
                    check(skipped > 0) { "The logo library is cut short" }
                    toSkip -= skipped
                }
                val packed = ByteArray(size.toInt())
                DataInputStream(file).readFully(packed)
                GZIPInputStream(packed.inputStream()).use { it.readBytes() }
            }.also { blocks.put(number, it) }
        }
    }

    private fun parse(record: ByteArray): Mark {
        val kind = record[0].toInt().toChar()
        if (kind == 'R' || kind == 'M') return Mark.Picture(record.copyOfRange(1, record.size), kind == 'M')
        val lines = String(record, 1, record.size - 1).split('\n')
        val (width, height) = lines.first().split(' ').map(String::toFloat)
        if (kind == 'F') return Mark.Filled(width, height, lines[1])
        val parts = lines.drop(1).map { line ->
            val (head, path) = line.split('|', limit = 2)
            val matrix = head.substringAfter(' ', "").takeIf { it.isNotEmpty() }
                ?.split(',')?.map(String::toFloat)?.toFloatArray()
            Mark.Part(stroke = head.startsWith("s"), matrix, path)
        }
        return Mark.Lines(width, height, parts)
    }

    companion object {
        /** Letters and digits only, so "disney+" finds "Disney" and "primevideo" finds "Prime Video". */
        fun normalise(text: String): String = text.lowercase().filter(Char::isLetterOrDigit)
    }
}
