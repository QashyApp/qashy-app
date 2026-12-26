package com.qashyapp.qashy.sync

import android.annotation.SuppressLint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Test
import org.junit.runner.RunWith

/** The real search of the network. Nothing it uses is newer than the oldest Android the app runs on. */
@SuppressLint("NewApi")
@RunWith(AndroidJUnit4::class)
class NearbyTest {

    /** Android still reports on a search after it is stopped, which must not bring the app down. */
    @Test
    fun aSearchCanBeStoppedAndStartedAgain() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val announcing = Nearby(context)
        val searching = Nearby(context)
        repeat(3) {
            announcing.announce(Purpose.Pair, 4000, "Test").use {
                withTimeoutOrNull(5.seconds) { searching.find(Purpose.Pair, "").first { found -> found.isNotEmpty() } }
            }
        }
        // Long enough for Android's last reports.
        delay(3.seconds)
    }
}
