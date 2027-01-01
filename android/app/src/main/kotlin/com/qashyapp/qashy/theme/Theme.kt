package com.qashyapp.qashy.theme

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.Look
import com.qashyapp.qashy.data.Paints
import com.qashyapp.qashy.data.Spacing
import com.qashyapp.qashy.data.Style
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.ui.LiquidPress
import com.qashyapp.qashy.ui.LocalBlurOn
import com.qashyapp.qashy.ui.LocalSheets
import com.qashyapp.qashy.ui.behindSheets
import com.qashyapp.qashy.ui.PressScale
import com.qashyapp.qashy.ui.rememberBlurOn
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.hypot
import kotlin.math.max

/** What dark glass is tinted with, clear and tinted, and the pale tone of what lies on it. */
@Immutable
data class Tones(
    val clear: Color = Color(0xFF2B5572),
    val tinted: Color = Color(0xFF143448),
    val pale: Color = Color(0xFFAAD2EB),
    /** What dark glass lies on: water from top to bottom, a night sky, or the dusk behind one light. */
    val water: List<Color> = listOf(Color(0xFF10303F), Color(0xFF0A1E2A), Color(0xFF040C12)),
    val night: Color = Color(0xFF05090C),
    val dusk: Color = Color(0xFF07141D),
)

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
    val tones: Tones = Tones(),
) {
    val isDark: Boolean get() = background.luminance() < 0.5f

    /** The accent for words and small marks. Where a pale one can't be read on a card, ink stands in. */
    val accentInk: Color by lazy {
        // A see-through card is read as it looks on the background.
        val under = card.compositeOver(background)
        if (contrast(accent, under) < SEEN) ink else legible(accent, textGround())
    }

    /**
     * The accent as rings, bars, outlines and the cursor are drawn. In Light it goes down its own
     * hue until it shows, where a pale one would be lost. Filled buttons keep the bright one.
     */
    val mark: Color by lazy { if (isDark) accent else seen(accent, well.compositeOver(background)) }

    /** What a ring or a bar has still to fill, on a card or on the page. */
    val track: Color get() = if (isDark) line else well

    /** The same on a well, where a well would not show. */
    val trackOnWell: Color get() = if (isDark) line else card
}

/** The real surface small accent words sit on that gives the least contrast, so they clear all of them. */
internal fun QashyColors.textGround(): Color {
    var worst = card.compositeOver(background)
    fun consider(surface: Color) {
        if (contrast(accent, surface) < contrast(accent, worst)) worst = surface
    }
    consider(background)
    consider(sheet)
    if (card.alpha < 1f) {
        if (isDark) {
            tones.water.forEach { consider(card.compositeOver(it)) }
            consider(card.compositeOver(tones.night))
            consider(card.compositeOver(tones.pale.copy(alpha = 0.11f).compositeOver(tones.night)))
            consider(card.compositeOver(tones.dusk))
            consider(card.compositeOver(accent.copy(alpha = 0.22f).compositeOver(tones.dusk)))
        } else {
            consider(card.compositeOver(accent.copy(alpha = 0.42f).compositeOver(background)))
        }
    }
    return worst
}

val Accent.color: Color
    get() = when (this) {
        // The wallpaper's color is the phone's to say, and Blue stands in where none is asked for.
        Accent.Blue, Accent.Wallpaper -> Color(0xFF8592FF)
        Accent.Marigold -> Color(0xFFFFB627)
        Accent.Jade -> Color(0xFF34CF9E)
        Accent.Orchid -> Color(0xFFD896F7)
        Accent.Aqua -> Color(0xFF3FD3E8)
        Accent.Lime -> Color(0xFFB7E04B)
        Accent.Tangerine -> Color(0xFFFF9650)
        Accent.Rose -> Color(0xFFFF92C2)
        Accent.Sand -> Color(0xFFE4C9A0)
    }

/** The built-in accent whose color [rgb] is, if any. Wallpaper's color is Blue's. */
internal fun accentFor(rgb: Int): Accent? =
    Accent.entries.firstOrNull { it != Accent.Wallpaper && it.color.rgb == rgb }

private val Accent.onColor: Color
    get() = when (this) {
        Accent.Blue, Accent.Wallpaper -> Color(0xFF070B33)
        Accent.Marigold -> Color(0xFF2A1B00)
        Accent.Jade -> Color(0xFF042A1D)
        Accent.Orchid -> Color(0xFF2C0A3D)
        Accent.Aqua -> Color(0xFF04262B)
        Accent.Lime -> Color(0xFF1C2600)
        Accent.Tangerine -> Color(0xFF2E1200)
        Accent.Rose -> Color(0xFF3A0620)
        Accent.Sand -> Color(0xFF2B1F0A)
    }

fun ThemeMode.isDark(context: Context): Boolean = when (this) {
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
    ThemeMode.System -> context.resources.configuration.isNightModeActive
}

internal fun colorsFor(context: Context, theme: ThemeMode, paints: Paints): QashyColors {
    val dark = theme.isDark(context)
    var colors = ownColors(dark, paints.accent)
    if (paints.accent == Accent.Wallpaper && paints.customAccent == null) colors = colors.fromWallpaper(context, dark)
    // A background picked by hand tints Qashy's own surfaces, and leaves the accent as it is.
    paints.customBackground?.let {
        colors = ownColors(dark, paints.accent).tinted(rgbColor(it)).copy(accent = colors.accent, onAccent = colors.onAccent)
    }
    paints.customAccent?.let { colors = colors.accented(rgbColor(it)) }
    return colors
}

/** [color] as the accent, shifted if need be until it shows on the card. */
internal fun QashyColors.accented(color: Color): QashyColors {
    val accent = seen(color, card)
    return copy(accent = accent, onAccent = inkOn(accent))
}

/** These colors on a card of [card] instead of their own, with writing, red and accent that show on it. */
internal fun QashyColors.onCard(card: Color): QashyColors {
    val ink = inkOn(card)
    val over = seen(this.over, card)
    return copy(
        background = card,
        card = card,
        ink = ink,
        muted = lerp(ink, card, 0.28f),
        well = ink.copy(alpha = 0.12f),
        pill = ink.copy(alpha = 0.16f),
        over = over,
        onOver = inkOn(over),
    ).accented(accent)
}

/** Android's colors from the wallpaper. What is over budget stays Qashy's red. */
private fun QashyColors.fromWallpaper(context: Context, dark: Boolean): QashyColors {
    val phone = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    return copy(
        background = if (dark) phone.surface else phone.surfaceContainer,
        card = if (dark) phone.surfaceContainer else phone.surfaceContainerLowest,
        well = if (dark) phone.surfaceContainerLow else phone.surfaceContainerHighest,
        sheet = if (dark) phone.surfaceContainerHigh else phone.surfaceContainerLowest,
        nav = if (dark) phone.surfaceContainer else phone.surfaceContainerHigh,
        ink = phone.onSurface,
        muted = phone.onSurfaceVariant,
        line = phone.outlineVariant,
        pill = phone.secondaryContainer,
        accent = phone.primary,
        onAccent = phone.onPrimary,
        tones = Tones(
            phone.secondaryContainer,
            phone.surfaceContainerHigh,
            phone.onSecondaryContainer,
            water = listOf(phone.surfaceContainerHigh, lerp(phone.surface, Color.Black, 0.1f), lerp(phone.surface, Color.Black, 0.6f)),
            night = lerp(phone.surface, Color.Black, 0.55f),
            dusk = lerp(phone.surface, Color.Black, 0.35f),
        ),
    )
}

private fun QashyColors.tinted(tint: Color): QashyColors {
    val hued = tinting(tint)
    return copy(
        background = hued(background),
        card = hued(card),
        well = hued(well),
        sheet = hued(sheet),
        nav = hued(nav),
        ink = hued(ink),
        muted = hued(muted),
        line = hued(line),
        pill = hued(pill),
        tones = Tones(
            hued(tones.clear),
            hued(tones.tinted),
            hued(tones.pale),
            tones.water.map(hued),
            hued(tones.night),
            hued(tones.dusk),
        ),
    )
}

internal fun ownColors(dark: Boolean, accent: Accent): QashyColors = when (dark) {
    true -> QashyColors(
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
    false -> QashyColors(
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

/** The colors of a moment and, under glass, what the glass is made of. */
private data class Shown(val colors: QashyColors, val glass: Glass?)

/**
 * Hands [content] the paint to draw in. A change between light and dark spreads from where the
 * screen was last touched, so that no frame mixes the two: any fade between them passes through a
 * grey where words and what is behind them meet. Other changes of color or glass fade.
 */
@Composable
private fun Changing(to: Shown, content: @Composable (Shown) -> Unit) {
    val screen = rememberGraphicsLayer()
    var shown by remember { mutableStateOf(to) }
    var before by remember { mutableStateOf<ImageBitmap?>(null) }
    var spreads by remember { mutableStateOf(false) }
    var touched by remember { mutableStateOf(Offset.Unspecified) }
    val left = remember { Animatable(0f) }
    val circle = remember { Path() }
    var run by remember { mutableIntStateOf(0) }
    LaunchedEffect(to) {
        val mine = ++run
        if (to != shown) {
            // Without a picture of what was there, the change is simply at once.
            before = try {
                screen.toImageBitmap()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
            spreads = to.colors.isDark != shown.colors.isDark
            left.snapTo(1f)
            shown = to
        }
        try {
            left.animateTo(0f, tween(if (spreads) 450 else 300))
        } finally {
            if (run == mine) before = null
        }
    }
    Box(
        Modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    touched = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position
                }
            }
            .drawWithContent {
                val old = before
                // Idle frames draw straight through. The layer is recorded while a change is on, and
                // on the first frame of a new look, so the snapshot of what was there is ready.
                if (old == null && to == shown) {
                    drawContent()
                    return@drawWithContent
                }
                screen.record { this@drawWithContent.drawContent() }
                drawLayer(screen)
                if (old == null) return@drawWithContent
                if (!spreads) {
                    drawImage(old, alpha = left.value)
                } else {
                    val from = if (touched.isSpecified) touched else center
                    val reach = hypot(max(from.x, size.width - from.x), max(from.y, size.height - from.y))
                    circle.rewind()
                    circle.addOval(Rect(from, reach * (1f - left.value)))
                    clipPath(circle, ClipOp.Difference) { drawImage(old) }
                }
            },
        propagateMinConstraints = true,
    ) {
        content(shown)
    }
}

private val LocalColors = staticCompositionLocalOf<QashyColors> { error("QashyTheme is missing") }

/** Where the corners are between Round, Soft and Sharp: see [corner]. */
internal val LocalCorners = compositionLocalOf { 0f }

private val LocalRoom = compositionLocalOf { Room(0f) }

private val LocalGlass = compositionLocalOf<Glass?> { null }

object Qashy {
    val colors: QashyColors
        @Composable @ReadOnlyComposable get() = LocalColors.current

    val room: Room
        @Composable @ReadOnlyComposable get() = LocalRoom.current

    /** What glass is made of, under the Glass style. Null under Flat. */
    val glass: Glass?
        @Composable @ReadOnlyComposable get() = LocalGlass.current

    /** A corner that is [round] under round corners, as the chosen look has it. */
    @Composable
    @ReadOnlyComposable
    fun corner(round: Dp): Dp = corner(round, LocalCorners.current)
}

/** The lights behind glass. With the wallpaper's colors they are the phone's too. */
private fun glowsFor(context: Context, dark: Boolean, paints: Paints, main: Color): List<Color> {
    if (paints.accent != Accent.Wallpaper || paints.customAccent != null) return listOf(main, Color(0xFF3FD3E8), Color(0xFFD896F7))
    val phone = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    return listOf(main, phone.tertiary, phone.secondary)
}

/**
 * Hands the look to everything drawn, gliding to a new one. Only what reads it is drawn again on the
 * way there.
 */
@Composable
private fun Shaped(look: Look, content: @Composable () -> Unit) {
    val glide = spring<Float>(stiffness = Spring.StiffnessMediumLow)
    val corners by animateFloatAsState(look.corners.ordinal.toFloat(), glide, label = "corners")
    val compact by animateFloatAsState(if (look.spacing == Spacing.Compact) 1f else 0f, glide, label = "spacing")
    CompositionLocalProvider(
        LocalCorners provides corners,
        LocalRoom provides remember(compact) { Room(compact) },
        content = content,
    )
}

@Composable
fun QashyTheme(
    theme: ThemeMode,
    paints: Paints,
    look: Look,
    /** Nothing blurs: a sheet is solid, and what is under it stays sharp. */
    solidSheets: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    // Read so that a change to the phone's dark theme or wallpaper is drawn.
    LocalConfiguration.current
    val own = remember(context, theme, paints) { colorsFor(context, theme, paints) }
    val glassNow = if (look.style != Style.Glass) {
        null
    } else {
        val glows = glowsFor(context, own.isDark, paints, own.accent)
        remember(own, look.clarity, look.bend, look.ground, look.edges, look.letters, glows) {
            glassFor(own, look.clarity, look.bend, glows, look.ground, look.edges, look.letters)
        }
    }
    Changing(Shown(if (glassNow != null) own.underGlass() else own, glassNow)) { (colors, glass) ->
        // Material's own sheets and menus stay solid.
        val card = colors.card.compositeOver(colors.background)
        val well = colors.well.compositeOver(colors.background)
        val base = if (colors.isDark) darkColorScheme() else lightColorScheme()
        val scheme = base.copy(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.background,
            onBackground = colors.ink,
            surface = colors.background,
            onSurface = colors.ink,
            onSurfaceVariant = colors.muted,
            surfaceContainerLow = colors.sheet,
            surfaceContainer = card,
            surfaceContainerHigh = colors.sheet,
            surfaceContainerHighest = well,
            secondaryContainer = colors.pill.compositeOver(colors.background),
            onSecondaryContainer = colors.ink,
            outline = colors.line.compositeOver(colors.background),
            outlineVariant = colors.line.compositeOver(colors.background),
            error = colors.over,
        )
        MaterialTheme(colorScheme = scheme, shapes = materialShapes(look.corners), typography = QashyTypography) {
            val sheets = remember { mutableIntStateOf(0) }
            CompositionLocalProvider(
                LocalColors provides colors,
                LocalGlass provides glass,
                LocalIndication provides if (glass != null) LiquidPress else PressScale,
                LocalSheets provides sheets,
                LocalBlurOn provides (glass != null && !solidSheets && rememberBlurOn()),
            ) {
                // Sheets are windows of their own: what blurs under them is everything here.
                Box(Modifier.behindSheets(0), propagateMinConstraints = true) { Shaped(look, content) }
            }
        }
    }
}

/** What a sheet holds. */
@Composable
internal fun OnSheet(content: @Composable () -> Unit) {
    val colors = Qashy.colors
    if (Qashy.glass == null || colors.isDark) return content()
    CompositionLocalProvider(LocalColors provides colors.onLightSheet(), content = content)
}
