package com.qashyapp.qashy.logo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.SheetField

/** A sheet's line for what something is called, with the square that picks its logo. */
@Composable
fun LogoAndName(logo: String?, name: TextFieldState, hint: String, onPickLogo: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        val choose = stringResource(R.string.choose_logo)
        Box(
            Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable(role = Role.Button, onClick = onPickLogo)
                // Named even when a logo fills it.
                .semantics { contentDescription = choose },
            contentAlignment = Alignment.Center,
        ) {
            if (logo == null) {
                Box(Modifier.size(48.dp).background(Qashy.colors.well), contentAlignment = Alignment.Center) {
                    Icon(Icons.image, contentDescription = null, Modifier.size(22.dp))
                }
            } else {
                LogoTile(logo, name.text.toString(), 48.dp, radius = 16.dp)
            }
        }
        SheetField(name, hint, Modifier.weight(1f))
    }
}
