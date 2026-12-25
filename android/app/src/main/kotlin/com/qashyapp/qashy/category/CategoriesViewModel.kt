package com.qashyapp.qashy.category

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.logo.PickedImage
import kotlinx.coroutines.launch

/** Adding, changing and deleting categories, from here or from the add sheet. */
class CategoriesViewModel(private val ledger: Ledger) : ViewModel() {
    val categories = ledger.categories
    val counts = ledger.categoryCounts

    /** Saves a change to [existing], or a new category. Returns its id at once. */
    fun save(existing: Category?, name: String, logo: String, picture: PickedImage?): String {
        val id = existing?.id ?: Ledger.newId()
        viewModelScope.launch {
            picture?.takeIf { it.id == logo }?.let { ledger.addImage(it.key, it.bytes) }
            val now = System.currentTimeMillis()
            ledger.saveCategory(
                existing?.copy(name = name.trim(), logo = logo, updatedAt = now)
                    ?: Category(id, name.trim(), logo, ledger.nextPosition(), now, now),
            )
            if (existing != null) ledger.clean()
        }
        return id
    }

    /** Its expenses move to [moveTo] first, so none is left without a category. */
    fun delete(id: String, moveTo: String) {
        viewModelScope.launch { ledger.deleteCategory(id, moveTo) }
    }
}
