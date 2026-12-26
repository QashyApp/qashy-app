package com.qashyapp.qashy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class ScreensTest {
    /** Stands for a screen's state, such as a backup waiting to be restored. */
    private class Held : ViewModel() {
        var cleared = false

        override fun onCleared() {
            cleared = true
        }
    }

    private val screens = Screens()

    private fun held() = ViewModelProvider.create(screens.owner, viewModelFactory { initializer { Held() } })[Held::class]

    @Test
    fun startingAfreshLetsGoOfWhatTheScreensHeld() {
        val before = held()
        // Turning the phone asks for it again.
        assertSame(before, held())

        screens.startAfresh()

        assertEquals(true, before.cleared)
        assertNotSame(before, held())
    }
}
