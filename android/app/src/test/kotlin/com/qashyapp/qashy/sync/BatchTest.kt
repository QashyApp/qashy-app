package com.qashyapp.qashy.sync

import com.qashyapp.qashy.db.Change
import com.qashyapp.qashy.db.Image
import com.qashyapp.qashy.db.Shared
import com.qashyapp.qashy.db.Subscription
import com.qashyapp.qashy.db.UNCATEGORIZED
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

    @Test
    fun tooManyFramesAreRefused() {
        var sent = 0
        val empty = org.json.JSONObject().put("entries", org.json.JSONArray()).put("images", org.json.JSONArray())
            .put("upto", 1).put("last", false)
        assertThrows(IllegalStateException::class.java) {
            readBatch {
                sent++
                empty
            }
        }
        assertEquals(10_000, sent)
    }

    @Test
    fun aSubscriptionWithoutNameLogoOrCategoryTravels() {
        val sub = Subscription("s", UNCATEGORIZED, "", null, "ILS", 500, "month", 1, 20_820, 0, false, null, null, 5, 6)
        val batch = Batch(listOf(Entry(Change("subscription", "s", 1, 1, "a", false, 0), sub)), emptyList(), 1)
        assertEquals(batch, read(batch))
    }
}
