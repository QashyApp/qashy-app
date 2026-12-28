package com.qashyapp.qashy.category

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.qashyapp.qashy.db.UNCATEGORIZED
import com.qashyapp.qashy.theme.pane
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.logo.LogoTile
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.held
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.bleed

/** The categories in one row that scrolls sideways, each an icon above its name. */
@Composable
fun CategoryChips(
    categories: List<Category>,
    selected: Set<String>,
    onPick: (String) -> Unit,
    onNew: () -> Unit,
    multiple: Boolean = false,
) {
    // The built-in one is what picking none gives, so it is not there to pick. A budget that counts
    // it, as one made on an older version may, shows it so that it can be unpicked.
    @Suppress("NAME_SHADOWING")
    val categories = categories.filter { it.id != UNCATEGORIZED || (multiple && it.id in selected) }
    // Something edited starts with its category in view.
    val state = rememberLazyListState(
        remember { categories.indexOfFirst { it.id in selected }.coerceAtLeast(0) },
    )
    var count by remember { mutableStateOf(categories.size) }
    LaunchedEffect(categories.size) {
        // A category made from here lands at the far end. The first ones to load are not new.
        if (count > 0 && categories.size > count) state.animateScrollToItem(categories.size - 1)
        count = categories.size
    }
    LazyRow(
        state = state,
        modifier = Modifier.bleed(20.dp).then(if (multiple) Modifier else Modifier.selectableGroup()),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(categories, key = { _, category -> category.id }) { _, category ->
            val on = category.id in selected
            val corner by animateDpAsState(Qashy.corner(if (on) 18.dp else 26.dp), spring(dampingRatio = 0.4f), label = "corner")
            val fill by animateColorAsState(if (on) Qashy.colors.accent else Qashy.colors.well, label = "chip")
            val ink = if (on) Qashy.colors.onAccent else Qashy.colors.ink
            Column(
                Modifier
                    .width(82.dp)
                    .height(88.dp)
                    .then(
                        if (multiple) {
                            Modifier.toggleable(on, role = Role.Checkbox) { onPick(category.id) }
                        } else {
                            Modifier.selectable(on, role = Role.RadioButton) { onPick(category.id) }
                        },
                    )
                    .pane(fill, RoundedCornerShape(corner.coerceAtLeast(0.dp)), filled = on),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                LogoTile(category.logo, category.name, 40.dp, radius = 14.dp, plain = Qashy.colors.card)
                Text(
                    category.name,
                    Modifier.padding(horizontal = 6.dp),
                    color = ink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        item {
            val line = Qashy.colors.line
            val label = stringResource(R.string.category_new)
            Column(
                Modifier
                    .width(82.dp)
                    .height(88.dp)
                    .held(rounded(26.dp))
                    .clickable(role = Role.Button, onClick = onNew)
                    .semantics { contentDescription = label }
                    .border(1.5.dp, line, rounded(26.dp)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                Icon(Icons.plus, contentDescription = null, Modifier.size(24.dp))
                Text(stringResource(R.string.new_category_short), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
