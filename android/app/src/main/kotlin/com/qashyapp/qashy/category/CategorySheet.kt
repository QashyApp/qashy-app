package com.qashyapp.qashy.category

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.logo.LogoPicker
import com.qashyapp.qashy.logo.LogoTile
import com.qashyapp.qashy.logo.PickedImage
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.held
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.Sheet
import com.qashyapp.qashy.ui.SheetButton
import com.qashyapp.qashy.ui.SheetField
import com.qashyapp.qashy.ui.rememberConfirm

private const val NEW_LOGO = "icon:more_horiz"

/** [logo] as it can be saved: an image with neither picked bytes nor [stored] falls back to the category's own. */
internal fun safeLogo(logo: String, stored: String?, picture: PickedImage?): String =
    if (logo.startsWith("image:") && logo != stored && picture?.id != logo) stored ?: NEW_LOGO else logo

/**
 * Makes a category, or changes [category]. Deleting asks where its expenses should go, and needs
 * another category to exist.
 */
@Composable
fun CategorySheet(
    category: Category?,
    others: List<Category>,
    expenses: Int,
    model: CategoriesViewModel,
    onSave: suspend (name: String, logo: String, picture: PickedImage?) -> Unit,
    onDelete: (moveTo: String) -> Unit,
    onDismiss: () -> Unit,
    subscriptions: Int = 0,
    /** The budgets that would count all spending without this category. */
    widens: List<String> = emptyList(),
) {
    val field = rememberTextFieldState(category?.name.orEmpty())
    val name = field.text.toString()
    val id = category?.id
    var logo by rememberSaveable(id) { mutableStateOf(category?.logo ?: NEW_LOGO) }
    var picture by remember(id) { mutableStateOf(model.pictureFor(id)) }
    val kept = safeLogo(logo, category?.logo, picture)
    var picking by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val confirm = rememberConfirm()
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }

    Sheet(
        stringResource(if (category == null) R.string.category_new else R.string.category_edit),
        onDismiss = {
            model.forgetPicture()
            onDismiss()
        },
    ) { close ->
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            val change = stringResource(R.string.choose_logo)
            LogoTile(
                kept,
                name,
                96.dp,
                Modifier
                    .held(rounded(32.dp))
                    .clickable(role = Role.Button, onClickLabel = change) { picking = true },
                radius = 32.dp,
            )
            Text(stringResource(R.string.category_logo_hint), color = Qashy.colors.muted, fontSize = 13.sp)
        }
        SheetField(field, stringResource(R.string.category_name), maxLength = 40)
        SheetButton(
            stringResource(if (category == null) R.string.category_add else R.string.save),
            onClick = {
                if (saving) return@SheetButton
                confirm()
                saving = true
                scope.launch {
                    try {
                        model.forgetPicture()
                        onSave(name, kept, picture?.takeIf { it.id == kept })
                        close {}
                    } finally {
                        saving = false
                    }
                }
            },
            Modifier.fillMaxWidth(),
            filled = true,
            enabled = name.isNotBlank() && !saving,
        )
        if (category != null && others.isNotEmpty()) {
            if (deleting && widens.isNotEmpty()) {
                val names = if (widens.size == 1) {
                    widens.single()
                } else {
                    stringResource(R.string.list_and, widens.dropLast(1).joinToString(", "), widens.last())
                }
                Text(
                    pluralStringResource(R.plurals.category_widens, widens.size, names),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = Qashy.colors.over,
                    fontSize = 14.sp,
                )
            }
            if (!deleting) {
                SheetButton(
                    stringResource(R.string.category_delete),
                    onClick = { deleting = true },
                    Modifier.fillMaxWidth(),
                    color = Qashy.colors.over,
                )
            } else if (expenses == 0 && subscriptions == 0) {
                SheetButton(
                    stringResource(R.string.category_delete_confirm, category.name),
                    onClick = {
                        confirm()
                        close {
                            model.forgetPicture()
                            onDelete(others.first().id)
                        }
                    },
                    Modifier.fillMaxWidth(),
                    color = Qashy.colors.over,
                )
            } else {
                val moving = when {
                    subscriptions == 0 -> R.string.category_move
                    expenses == 0 -> R.string.category_move_subscriptions
                    else -> R.string.category_move_both
                }
                Text(stringResource(moving), fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    others.forEach { other ->
                        SheetButton(
                            other.name,
                            onClick = {
                                confirm()
                                close {
                                    model.forgetPicture()
                                    onDelete(other.id)
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    if (picking) {
        LogoPicker(
            onPick = {
                logo = it
                picture = null
                model.forgetPicture()
                picking = false
            },
            onPicture = {
                picture = it
                model.holdPicture(id, it)
                logo = it.id
                picking = false
            },
            onNone = null,
            onDismiss = { picking = false },
        )
    }
}
