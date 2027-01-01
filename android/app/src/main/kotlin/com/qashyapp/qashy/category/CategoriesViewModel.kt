package com.qashyapp.qashy.category

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.logo.PickedImage
import com.qashyapp.qashy.ui.Notice
import com.qashyapp.qashy.ui.Notices
import com.qashyapp.qashy.ui.write
import com.qashyapp.qashy.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.map

/** Adding, changing and deleting categories, from here or from the add sheet. */
class CategoriesViewModel(private val ledger: Ledger) : ViewModel() {
    val categories = ledger.categories
    val counts = ledger.categoryCounts
    val budgets = ledger.budgets

    /** How many subscriptions each category has, which move with its expenses. */
    val subscriptionCounts = ledger.subscriptions.map { subs -> subs.groupingBy { it.categoryId }.eachCount() }

    val notices = Notices(viewModelScope) {}

    private var pendingFor: String? = null
    private var pending: PickedImage? = null

    /** The picture picked for [id]'s open sheet, if any, so a rebuilt screen keeps it. */
    fun pictureFor(id: String?): PickedImage? = pending?.takeIf { pendingFor == id }

    fun holdPicture(id: String?, picture: PickedImage) {
        pendingFor = id
        pending = picture
    }

    /** Lets go of a picked picture once its sheet is done. */
    fun forgetPicture() {
        pendingFor = null
        pending = null
    }

    /**
     * Saves a change to [existing], or a new category. Returns its id once the row is in, and calls
     * [failed] should it not be saved after all.
     */
    suspend fun save(
        existing: Category?,
        name: String,
        logo: String,
        picture: PickedImage?,
        failed: (id: String) -> Unit = {},
    ): String {
        val id = existing?.id ?: Ledger.newId()
        var saved = false
        try {
            val now = System.currentTimeMillis()
            val category = existing?.copy(name = name.trim(), logo = logo, updatedAt = now)
                ?: Category(id, name.trim(), logo, ledger.nextPosition(), now, now)
            ledger.saveCategory(category, picture?.takeIf { it.id == logo })
            saved = true
            if (existing != null) ledger.clean()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            if (ledger.isOpen) notices.show(Notice(R.string.failed))
        } finally {
            if (!saved) failed(id)
        }
        return id
    }

    /** Its expenses move to [moveTo] first, so none is left without a category. */
    fun delete(id: String, moveTo: String) {
        viewModelScope.write(ledger, notices) { ledger.deleteCategory(id, moveTo) }
    }
}
