package com.qashyapp.qashy.sync

import com.qashyapp.qashy.db.Change
import com.qashyapp.qashy.db.Image
import com.qashyapp.qashy.db.Shared
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** What a phone takes from another, and what it refuses whole. */
class BatchTest {

    private fun read(batch: Batch): Batch {
        val frames = batch.frames().iterator()
        return readBatch { frames.next() }
    }

    private fun currency(value: String) =
        Batch(listOf(Entry(Change("shared", "currency", 1, 1, "a", false, 0), Shared("currency", value))), emptyList(), 1)

    private fun picture(bytes: Int) = Batch(emptyList(), listOf(Image("i1", ByteArray(bytes) { 7 })), 1)

    @Test
    fun aSharedCurrencyHasToExist() {
        assertEquals(currency("ILS"), read(currency("ILS")))
        assertThrows(IllegalArgumentException::class.java) { read(currency("shekels")) }
    }

    @Test
    fun aPictureHasTheSizeOfOne() {
        assertArrayEquals(ByteArray(1000) { 7 }, read(picture(1000)).images.single().bytes)
        assertThrows(IllegalStateException::class.java) { read(picture(2 * 1024 * 1024 + 1)) }
    }
}
