package com.qashyapp.qashy.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.ui.PressScale

@Immutable
data class QashyColors(
    val background: Color,
    val card: Color,
    val well: Color,
    val sheet: Color,
    val nav: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val pill: Color,
    val over: Color,
    /** What is drawn on top of [over]. */
    val onOver: Color,
    /** The wash behind something gone over, and the words on it. */
    val overWash: Color,
    val onOverWash: Color,
    val accent: Color,
    val onAccent: Color,
)

val Accent.color: Color
    get() = when (this) {
        Accent.Blue -> Color(0xFF8592FF)
        Accent.Marigold -> Color(0xFFFFB627)
        Accent.Jade -> Color(0xFF34CF9E)
        Accent.Orchid -> Color(0xFFD896F7)
    }

private val Accent.onColor: Color
    get() = when (this) {
        Accent.Blue -> Color(0xFF070B33)
        Accent.Marigold -> Color(0xFF2A1B00)
        Accent.Jade -> Color(0xFF042A1D)
        Accent.Orchid -> Color(0xFF2C0A3D)
    }

internal fun colorsFor(theme: ThemeMode, accent: Accent): QashyColors = when (theme) {
    ThemeMode.Dark -> QashyColors(
        background = Color(0xFF0B2130),
        card = Color(0xFF133144),
        well = Color(0xFF112C3D),
        sheet = Color(0xFF15384C),
        nav = Color(0xFF0F2939),
        ink = Color(0xFFEAF4F6),
        muted = Color(0xFF9DBAC4),
        line = Color(0xFF2A5164),
        pill = Color(0xFF23495D),
        over = Color(0xFFFF8E7E),
        onOver = Color(0xFF2A0A05),
        overWash = Color(0xFF4A2F35),
        onOverWash = Color(0xFFFFD9D3),
        accent = accent.color,
        onAccent = accent.onColor,
    )
    ThemeMode.Light -> QashyColors(
        background = Color(0xFFF1F5F6),
        card = Color(0xFFFFFFFF),
        well = Color(0xFFDFE9ED),
        sheet = Color(0xFFFFFFFF),
        nav = Color(0xFFE5EDF0),
        ink = Color(0xFF0C2430),
        muted = Color(0xFF47616D),
        line = Color(0xFFC6D6DC),
        pill = Color(0xFFC4DAE1),
        over = Color(0xFFB3311E),
        onOver = Color(0xFFFFFFFF),
        overWash = Color(0xFFF7DEDA),
        onOverWash = Color(0xFF4A1008),
        accent = accent.color,
        onAccent = accent.onColor,
    )
}

/** Fades every color when the theme or accent changes. */
@Composable
private fun QashyColors.animated(): QashyColors {
    @Composable
    fun fade(color: Color): Color {
        val value by animateColorAsState(color, spring(stiffness = Spring.StiffnessMediumLow), label = "color")
        return value
    }
    return QashyColors(
        fade(background), fade(card), fade(well), fade(sheet), fade(nav), fade(ink),
        fade(muted), fade(line), fade(pill), fade(over), fade(onOver), fade(overWash), fade(onOverWash),
        fade(accent), fade(onAccent),
    )
}

private val LocalColors = staticCompositionLocalOf<QashyColors> { error("QashyTheme is missing") }

object Qashy {
    val colors: QashyColors
        @Composable @ReadOnlyComposable get() = LocalColors.current
}

@Composable
fun QashyTheme(theme: ThemeMode, accent: Accent, content: @Composable () -> Unit) {
    val colors = colorsFor(theme, accent).animated()
    val base = if (theme == ThemeMode.Dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = colors.accent,
        onPrimary = colors.onAccent,
        background = colors.background,
        onBackground = colors.ink,
        surface = colors.background,
        onSurface = colors.ink,
        onSurfaceVariant = colors.muted,
        surfaceContainerLow = colors.sheet,
        surfaceContainer = colors.card,
        surfaceContainerHigh = colors.sheet,
        surfaceContainerHighest = colors.well,
        secondaryContainer = colors.pill,
        onSecondaryContainer = colors.ink,
        outline = colors.line,
        outlineVariant = colors.line,
        error = colors.over,
    )
    MaterialTheme(colorScheme = scheme, typography = QashyTypography) {
        CompositionLocalProvider(
            LocalColors provides colors,
            LocalIndication provides PressScale,
            content = content,
        )
    }
}
