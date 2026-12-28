package com.qashyapp.qashy.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.rounded

/** A drawback that shouldn't be missed. With [onClick], it leads to where it is put right. */
@Composable
fun Warning(text: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.warning, onClick: (() -> Unit)? = null) {
    val shape = rounded(16.dp)
    Row(
        modifier
            .fillMaxWidth()
            .background(Qashy.colors.over.copy(alpha = 0.14f), shape)
            .then(if (onClick != null) Modifier.clip(shape).clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(18.dp), tint = Qashy.colors.over)
        Text(text, Modifier.weight(1f), color = Qashy.colors.over, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        if (onClick != null) Icon(Icons.forward, contentDescription = null, Modifier.size(16.dp), tint = Qashy.colors.over)
    }
}
