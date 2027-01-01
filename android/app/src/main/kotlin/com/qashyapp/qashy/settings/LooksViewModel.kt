package com.qashyapp.qashy.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.SavedLook
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.ui.Notice
import com.qashyapp.qashy.ui.Notices
import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The saved looks: keeping one, putting it on, and a mix by chance. */
class LooksViewModel(private val store: SettingsStore) : ViewModel() {
    val notices = Notices(viewModelScope) {}

    /** The look just saved, until it has been scrolled into sight. */
    var added by mutableStateOf<String?>(null)

    /** The last mix: its notice, what was on before the run of mixes it ends, and what it put on. */
    private var mixed: Triple<Notice, SavedLook, SavedLook>? = null
    private val turn = Mutex()

    fun save(name: String) = change { added = store.saveLook(name) }

    fun wear(saved: SavedLook) = change {
        // Another whole look: the last mix is no longer there to undo.
        if (mixed?.first === notices.current) notices.clear()
        store.wear(saved)
    }

    fun rename(saved: SavedLook, name: String) = change { store.renameLook(saved.id, name) }

    fun delete(saved: SavedLook) = change {
        val index = store.deleteLook(saved.id) ?: return@change
        notices.show(Notice(R.string.deleted, saved.name, undo = { store.putBackLook(saved, index) }))
    }

    /** Undo goes back past a run of mixes: to what was on before anything was left to chance. */
    fun mix() = change {
        val (before, after) = store.mixLook(Random)
        // A run ends once its Undo has gone, or something was picked by hand in between.
        val run = mixed?.takeIf { (notice, _, put) -> notice === notices.current && put == before }
        val was = run?.second ?: before
        val notice = Notice(R.string.mixed_notice, undo = { store.wear(was) })
        mixed = Triple(notice, was, after)
        notices.show(notice)
    }

    private fun change(write: suspend () -> Unit) {
        viewModelScope.launch {
            turn.withLock {
                try {
                    write()
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    notices.show(Notice(R.string.failed))
                }
            }
        }
    }
}
