package com.qashyapp.qashy.sync

import android.Manifest
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The real search of the network. */
@RunWith(AndroidJUnit4::class)
class NearbyTest {

    @Before
    fun letOntoTheWifi() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN) return
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation
            .grantRuntimePermission(instrumentation.targetContext.packageName, Manifest.permission.ACCESS_LOCAL_NETWORK)
    }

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

    /** Opening "Add a device" again can find the announcement from before still on the network. */
    @Test
    fun anEarlierAnnouncementOfThisPhoneIsNotListed() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val phone = Nearby(context)
        phone.announce(Purpose.Pair, 4000, "Earlier").use {
            phone.announce(Purpose.Pair, 4001, "Now").use { now ->
                suspend fun findEarlier(search: Nearby) =
                    search.find(Purpose.Pair, now.name).first { found -> found.any { it.name == "Earlier" } }
                val own = async { findEarlier(phone) }
                // Anyone else does see it, so it really is there to be found.
                assertNotNull(withTimeoutOrNull(60.seconds) { findEarlier(Nearby(context)) })
                delay(5.seconds)
                assertFalse(own.isCompleted)
                own.cancel()
            }
        }
    }
}
