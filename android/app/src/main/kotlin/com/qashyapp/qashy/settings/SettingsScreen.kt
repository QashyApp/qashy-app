package com.qashyapp.qashy.settings

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.lock.Biometrics
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.color
import com.qashyapp.qashy.ui.Segmented
import com.qashyapp.qashy.ui.TabScreen

@Composable
fun SettingsScreen(
    settings: Settings,
    onTheme: (ThemeMode) -> Unit,
    onAccent: (Accent) -> Unit,
    security: SecurityViewModel,
    biometrics: Biometrics,
) {
    TabScreen(stringResource(R.string.tab_settings)) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Qashy.colors.card, RoundedCornerShape(28.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.theme), fontWeight = FontWeight.SemiBold)
                Segmented(
                    options = ThemeMode.entries,
                    selected = settings.theme,
                    label = { stringResource(if (it == ThemeMode.Light) R.string.theme_light else R.string.theme_dark) },
                    onSelect = onTheme,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.accent), fontWeight = FontWeight.SemiBold)
                AccentPicker(settings.accent, onAccent)
            }
        }
        SecuritySection(settings, security, biometrics)
    }
}

/** The chosen swatch squares off and gets a ring. */
@Composable
private fun AccentPicker(selected: Accent, onSelect: (Accent) -> Unit) {
    val ink = Qashy.colors.ink
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Accent.entries.forEach { accent ->
            val on = accent == selected
            val corner by animateDpAsState(
                if (on) 16.dp else 24.dp,
                spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium),
                label = "corner",
            )
            val shape = RoundedCornerShape(corner.coerceAtLeast(0.dp))
            val name = stringResource(accent.label)
            Box(
                Modifier
                    .size(48.dp)
                    // Outside the swatch, which keeps its full size. The corners share their centres.
                    .drawBehind {
                        if (!on) return@drawBehind
                        val out = 4.dp.toPx()
                        drawRoundRect(
                            color = ink,
                            topLeft = Offset(-out, -out),
                            size = Size(size.width + 2 * out, size.height + 2 * out),
                            cornerRadius = CornerRadius(corner.toPx() + out),
                            style = Stroke(2.dp.toPx()),
                        )
                    }
                    .clip(shape)
                    .background(accent.color)
                    .semantics { contentDescription = name }
                    .selectable(on, role = Role.RadioButton) { onSelect(accent) },
            )
        }
    }
}

private val Accent.label: Int
    get() = when (this) {
        Accent.Blue -> R.string.accent_blue
        Accent.Marigold -> R.string.accent_marigold
        Accent.Jade -> R.string.accent_jade
        Accent.Orchid -> R.string.accent_orchid
    }
