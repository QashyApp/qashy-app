package com.qashyapp.qashy

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/**
 * Where the screens keep their own state. It lasts through turning the phone, and erasing drops all
 * of it: what was typed, what was opened and whatever was still on its way.
 */
class Screens {
    var owner by mutableStateOf<ViewModelStoreOwner>(Owner())
        private set

    fun startAfresh() {
        clear()
        owner = Owner()
    }

    fun clear() = owner.viewModelStore.clear()

    private class Owner : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }
}
