package com.qashyapp.qashy.settings

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.BarStyle
import com.qashyapp.qashy.data.Bend
import com.qashyapp.qashy.data.BudgetLook
import com.qashyapp.qashy.data.Clarity
import com.qashyapp.qashy.data.Corners
import com.qashyapp.qashy.data.Ground
import com.qashyapp.qashy.data.Letters
import com.qashyapp.qashy.data.Edges
import com.qashyapp.qashy.data.Look
import com.qashyapp.qashy.data.Paints
import com.qashyapp.qashy.data.PlusPlace
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.Spacing
import com.qashyapp.qashy.data.Style
import com.qashyapp.qashy.data.Swipe
import com.qashyapp.qashy.data.Swipes
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.data.paints
import com.qashyapp.qashy.home.ExpenseCard
import com.qashyapp.qashy.money.formatMoney
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyColors
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.SEEN
import com.qashyapp.qashy.theme.accentFor
import com.qashyapp.qashy.theme.color
import com.qashyapp.qashy.theme.colorsFor
import com.qashyapp.qashy.theme.contrast
import com.qashyapp.qashy.theme.held
import com.qashyapp.qashy.theme.inkOn
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.rgbColor
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.ColorPickerSheet
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.LocalFloating
import com.qashyapp.qashy.ui.Ready
import com.qashyapp.qashy.ui.Segmented
import com.qashyapp.qashy.ui.SheetButton
import com.qashyapp.qashy.ui.SwitchRow
import com.qashyapp.qashy.ui.fadedTop

/** How the app looks and how much fits on it. A choice takes hold at once. */
@Composable
fun AppearanceScreen(
    settings: Settings,
    looks: LooksViewModel,
    onTheme: (ThemeMode) -> Unit,
    onAccent: (Accent, Int?) -> Unit,
    onBackground: (Int?) -> Unit,
    onBudgetLook: (BudgetLook) -> Unit,
    onLook: ((Look) -> Look) -> Unit,
    onArrange: () -> Unit,
    onDone: () -> Unit,
) {
    val scroll = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .fadedTop(scroll)
            .verticalScroll(scroll)
            // The bar stays up here, so that its choices show on it.
            .padding(start = Qashy.room.side, end = Qashy.room.side, bottom = 32.dp + LocalFloating.current.bar),
        verticalArrangement = Arrangement.spacedBy(Qashy.room.between),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = Qashy.room.top), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.appearance), Modifier.weight(1f).semantics { heading() }, style = QashyText.title)
            SheetButton(stringResource(R.string.done), onDone)
        }
        Sample(settings.currency)
        LookChoices(settings, looks, onLook)
        ColorChoices(settings, onTheme, onAccent, onBackground, onLook)
        BarChoices(settings.look, onLook)
        ShapeChoices(settings, onBudgetLook, onLook)
        SwipeChoices(settings.look, onLook)
        ArrangeRow(settings.look.home.shown.size, onArrange)
    }
}

/** Which color the picker is up for. */
private enum class Picking { Accent, Background }

/** Style, theme and colors. */
@Composable
internal fun ColorChoices(
    settings: Settings,
    onTheme: (ThemeMode) -> Unit,
    onAccent: (Accent, Int?) -> Unit,
    onBackground: (Int?) -> Unit,
    onLook: ((Look) -> Look) -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf<Picking?>(null) }
    Choices {
        Choice(stringResource(R.string.style)) {
            Segmented(
                options = Style.entries,
                selected = settings.look.style,
                label = {
                    stringResource(
                        when (it) {
                            Style.Flat -> R.string.style_flat
                            Style.Glass -> R.string.style_glass
                        },
                    )
                },
                onSelect = { style -> onLook { it.copy(style = style) } },
            )
        }
        AnimatedVisibility(settings.look.style == Style.Glass) {
            Choice(stringResource(R.string.clarity)) {
                Segmented(
                    options = Clarity.entries,
                    selected = settings.look.clarity,
                    label = {
                        stringResource(
                            when (it) {
                                Clarity.Clear -> R.string.clarity_clear
                                Clarity.Tinted -> R.string.clarity_tinted
                            },
                        )
                    },
                    onSelect = { clarity -> onLook { it.copy(clarity = clarity) } },
                )
            }
        }
        AnimatedVisibility(settings.look.style == Style.Glass) {
            Choice(stringResource(R.string.bending)) {
                Segmented(
                    options = Bend.entries,
                    selected = settings.look.bend,
                    label = {
                        stringResource(
                            when (it) {
                                Bend.Low -> R.string.bend_low
                                Bend.Medium -> R.string.bend_medium
                                Bend.High -> R.string.bend_high
                            },
                        )
                    },
                    onSelect = { bend -> onLook { it.copy(bend = bend) } },
                )
            }
        }
        AnimatedVisibility(settings.look.style == Style.Glass) {
            Choice(stringResource(R.string.letters)) {
                Segmented(
                    options = Letters.entries,
                    selected = settings.look.letters,
                    label = {
                        stringResource(
                            when (it) {
                                Letters.AtOnce -> R.string.letters_at_once
                                Letters.Follow -> R.string.letters_follow
                            },
                        )
                    },
                    onSelect = { letters -> onLook { it.copy(letters = letters) } },
                )
            }
        }
        AnimatedVisibility(settings.look.style == Style.Glass) {
            Choice(stringResource(R.string.edges)) {
                Segmented(
                    options = Edges.entries,
                    selected = settings.look.edges,
                    label = {
                        stringResource(
                            when (it) {
                                Edges.Bright -> R.string.edges_bright
                                Edges.Soft -> R.string.edges_soft
                                Edges.Faint -> R.string.edges_faint
                            },
                        )
                    },
                    onSelect = { edges -> onLook { it.copy(edges = edges) } },
                )
            }
        }
        AnimatedVisibility(settings.look.style == Style.Glass) {
            Choice(stringResource(R.string.glass_background)) {
                Segmented(
                    options = Ground.entries,
                    selected = settings.look.ground,
                    label = {
                        stringResource(
                            when (it) {
                                Ground.Water -> R.string.ground_water
                                Ground.Night -> R.string.ground_night
                                Ground.OneLight -> R.string.ground_one_light
                            },
                        )
                    },
                    onSelect = { ground -> onLook { it.copy(ground = ground) } },
                )
                if (!Qashy.colors.isDark) {
                    Text(stringResource(R.string.ground_note), color = Qashy.colors.muted, fontSize = 13.sp)
                }
            }
        }
        Choice(stringResource(R.string.theme)) {
            Segmented(
                options = ThemeMode.entries,
                selected = settings.theme,
                label = {
                    stringResource(
                        when (it) {
                            ThemeMode.Light -> R.string.theme_light
                            ThemeMode.Dark -> R.string.theme_dark
                            ThemeMode.System -> R.string.theme_system
                        },
                    )
                },
                onSelect = onTheme,
                // The longest of the three by far.
                weight = { if (it == ThemeMode.System) 1.8f else 1f },
            )
        }
        Choice(stringResource(R.string.accent)) {
            AccentPicker(settings.accent, settings.customAccent, { onAccent(it, null) }) { picking = Picking.Accent }
            if (settings.accent == Accent.Wallpaper && settings.customAccent == null) {
                Text(stringResource(R.string.wallpaper_note), color = Qashy.colors.muted, fontSize = 13.sp)
            }
        }
        Choice(stringResource(R.string.background)) {
            BackgroundPicker(settings, onBackground) { picking = Picking.Background }
        }
    }
    // Solid, as the theme judges an accent against it: glass's card lets what is behind it through.
    val card = if (picking == Picking.Accent) solidColors(settings.paints).card else Color.Unspecified
    when (picking) {
        Picking.Accent -> ColorPickerSheet(
            title = stringResource(R.string.accent),
            color = settings.customAccent?.let(::rgbColor) ?: Qashy.colors.accent,
            ready = remember { Accent.entries.filter { it != Accent.Wallpaper }.map { Ready(it.color, it.label) } },
            onPick = { rgb -> accentFor(rgb)?.let { onAccent(it, null) } ?: onAccent(settings.accent, rgb) },
            onDismiss = { picking = null },
            note = {
                // The theme shifts a color that would be lost on a card until it shows.
                if (contrast(it, card) < SEEN) stringResource(R.string.color_adjusted) else null
            },
        )
        Picking.Background -> {
            val (plain, plainName) = untinted(settings)
            ColorPickerSheet(
                title = stringResource(R.string.background),
                color = settings.customBackground?.let(::rgbColor) ?: plain,
                // The first is no tint at all, as it is among the swatches.
                ready = listOf(Ready(plain, plainName) { onBackground(null) }) +
                    GROUNDS.drop(1).map { Ready(rgbColor(it.color), it.name) },
                onPick = onBackground,
                onDismiss = { picking = null },
            )
        }
        null -> Unit
    }
}

/** Corners, spacing and how a budget is drawn. */
@Composable
internal fun ShapeChoices(settings: Settings, onBudgetLook: (BudgetLook) -> Unit, onLook: ((Look) -> Look) -> Unit) {
    Choices {
        Choice(stringResource(R.string.corners)) {
            Segmented(
                options = Corners.entries,
                selected = settings.look.corners,
                label = {
                    stringResource(
                        when (it) {
                            Corners.Round -> R.string.corners_round
                            Corners.Soft -> R.string.corners_soft
                            Corners.Sharp -> R.string.corners_sharp
                        },
                    )
                },
                onSelect = { corners -> onLook { it.copy(corners = corners) } },
            )
        }
        Choice(stringResource(R.string.spacing)) {
            Segmented(
                options = Spacing.entries,
                selected = settings.look.spacing,
                label = {
                    stringResource(
                        when (it) {
                            Spacing.Roomy -> R.string.spacing_roomy
                            Spacing.Compact -> R.string.spacing_compact
                        },
                    )
                },
                onSelect = { spacing -> onLook { it.copy(spacing = spacing) } },
            )
        }
        Choice(stringResource(R.string.budget_look)) {
            Segmented(
                options = BudgetLook.entries,
                selected = settings.budgetLook,
                label = {
                    stringResource(
                        when (it) {
                            BudgetLook.Ring -> R.string.look_ring
                            BudgetLook.Tank -> R.string.look_tank
                            BudgetLook.Days -> R.string.look_days
                        },
                    )
                },
                onSelect = onBudgetLook,
            )
        }
    }
}

/** The way to Home's blocks, saying how many are up. */
@Composable
private fun ArrangeRow(shown: Int, onClick: () -> Unit) {
    val shape = rounded(28.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .held(shape)
            .clickable(role = Role.Button, onClick = onClick)
            .pane(Qashy.colors.card, shape)
            .heightIn(min = 56.dp)
            .padding(horizontal = Qashy.room.inside, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.arrange_home), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
        Text(pluralStringResource(R.plurals.blocks_shown, shown, shown), color = Qashy.colors.muted, fontSize = 13.sp)
        Icon(Icons.forward, contentDescription = null, Modifier.size(18.dp), tint = Qashy.colors.muted)
    }
}

private enum class SwipeList(@StringRes val label: Int, @StringRes val own: Int?) {
    Expenses(R.string.swipe_expenses, null),
    Budgets(R.string.swipe_budgets, R.string.show_on_home),
    Subs(R.string.swipe_subs, R.string.pause),
}

/** What a swipe each way does on a row, one list at a time. */
@Composable
private fun SwipeChoices(look: Look, onLook: ((Look) -> Look) -> Unit) {
    var list by rememberSaveable { mutableStateOf(SwipeList.Expenses) }
    val swipes = when (list) {
        SwipeList.Expenses -> look.expenses
        SwipeList.Budgets -> look.budgets
        SwipeList.Subs -> look.subs
    }

    fun choose(change: (Swipes) -> Swipes) {
        val of = list
        onLook {
            when (of) {
                SwipeList.Expenses -> it.copy(expenses = change(it.expenses))
                SwipeList.Budgets -> it.copy(budgets = change(it.budgets))
                SwipeList.Subs -> it.copy(subs = change(it.subs))
            }
        }
    }

    Choices {
        Choice(stringResource(R.string.swipes)) {
            Segmented(
                options = SwipeList.entries,
                selected = list,
                label = { stringResource(it.label) },
                onSelect = { list = it },
                // The longest name needs the most, with large text above all.
                weight = { if (it == SwipeList.Expenses) 1.35f else 1f },
            )
            Column {
                SwipeSide(stringResource(R.string.swipe_left), list, swipes.left) { swipe -> choose { it.copy(left = swipe) } }
                HorizontalDivider(color = Qashy.colors.line)
                SwipeSide(stringResource(R.string.swipe_right), list, swipes.right) { swipe -> choose { it.copy(right = swipe) } }
            }
        }
    }
}

/** One way to swipe on [list]'s rows: what it does now, which opens the list of what it can. */
@Composable
private fun SwipeSide(side: String, list: SwipeList, chosen: Swipe, onChoose: (Swipe) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val turned by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    val label = stringResource(list.name(chosen))
    Row(
        Modifier
            .fillMaxWidth()
            .held(rounded(16.dp))
            .clickable(role = Role.DropdownList) { open = true }
            .semantics(mergeDescendants = true) { contentDescription = "$side, $label" }
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(side, Modifier.weight(1f).clearAndSetSemantics {}, fontWeight = FontWeight.SemiBold)
        Box {
            var width by remember { mutableIntStateOf(0) }
            Row(
                Modifier
                    .onSizeChanged { width = it.width }
                    .clearAndSetSemantics {}
                    .widthIn(min = 150.dp)
                    .heightIn(min = 40.dp)
                    .pane(Qashy.colors.well, rounded(20.dp))
                    .padding(start = 16.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            ) {
                Text(label, Modifier.weight(1f, fill = false), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Icon(Icons.down, contentDescription = null, Modifier.size(18.dp).graphicsLayer { rotationZ = turned })
            }
            // As wide as its button at least, and lined up with the button's far edge.
            val button = with(LocalDensity.current) { width.toDp() }
            val menu = max(button, 180.dp)
            DropdownMenu(
                expanded = open,
                onDismissRequest = { open = false },
                modifier = Modifier.width(menu).selectableGroup(),
                offset = DpOffset(button - menu, 4.dp),
                shape = rounded(20.dp),
                containerColor = Qashy.colors.sheet,
                // It lies over the card it came from, and has to stand off it.
                shadowElevation = 12.dp,
            ) {
                Swipe.entries.filter { it != Swipe.Own || list.own != null }.forEach { swipe ->
                    val on = swipe == chosen
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp)
                            .heightIn(min = 48.dp)
                            .background(if (on) Qashy.colors.accent.copy(alpha = 0.22f) else Color.Transparent, rounded(14.dp))
                            .clip(rounded(14.dp))
                            .selectable(on, role = Role.RadioButton) {
                                open = false
                                onChoose(swipe)
                            }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            stringResource(list.name(swipe)),
                            Modifier.weight(1f),
                            fontSize = 14.sp,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold,
                        )
                        if (on) Icon(Icons.check, contentDescription = null, Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

/** What [swipe] is called on this list. */
private fun SwipeList.name(swipe: Swipe): Int = when (swipe) {
    Swipe.Delete -> R.string.delete
    Swipe.Edit -> R.string.edit
    Swipe.Duplicate -> R.string.duplicate
    Swipe.Own -> own ?: R.string.swipe_off
    Swipe.Off -> R.string.swipe_off
}

/** The bar at the bottom and the + button. */
@Composable
internal fun BarChoices(look: Look, onLook: ((Look) -> Look) -> Unit) {
    Choices {
        Choice(stringResource(R.string.bar)) {
            Segmented(
                options = BarStyle.entries,
                selected = look.bar,
                label = {
                    stringResource(
                        when (it) {
                            BarStyle.Dock -> R.string.bar_dock
                            BarStyle.Pill -> R.string.bar_pill
                        },
                    )
                },
                onSelect = { bar -> onLook { it.copy(bar = bar) } },
            )
        }
        Choice(stringResource(R.string.plus_button)) {
            Segmented(
                options = PlusPlace.entries,
                selected = look.plusAt,
                label = {
                    stringResource(
                        when (it) {
                            PlusPlace.Corner -> R.string.plus_corner
                            PlusPlace.Beside -> R.string.plus_beside
                            PlusPlace.Middle -> R.string.plus_middle
                        },
                    )
                },
                onSelect = { plus -> onLook { it.copy(plus = plus) } },
                enabled = { look.bar == BarStyle.Pill || it != PlusPlace.Beside },
            )
            if (look.bar == BarStyle.Dock) {
                Text(stringResource(R.string.beside_note), color = Qashy.colors.muted, fontSize = 13.sp)
            }
        }
        SwitchRow(stringResource(R.string.bar_names), "", look.names, { names -> onLook { it.copy(names = names) } })
    }
}

/** A made-up expense, drawn as Home draws one, so that a choice can be judged from here. */
@Composable
internal fun Sample(currency: String) {
    ExpenseCard(
        "icon:restaurant",
        stringResource(R.string.sample_expense),
        stringResource(R.string.category_food),
        formatMoney(SAMPLE_MINOR, currency),
        // It is a picture, not an expense to be read out.
        Modifier.clearAndSetSemantics {},
    )
}

/** A card holding some choices. */
@Composable
private fun Choices(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .pane(Qashy.colors.card, rounded(28.dp))
            .padding(Qashy.room.inside),
        verticalArrangement = Arrangement.spacedBy(Qashy.room.inside),
        content = content,
    )
}

/** One choice under its name. */
@Composable
private fun Choice(name: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(name, fontWeight = FontWeight.SemiBold)
        content()
    }
}

/** The accents, the wallpaper's among them, and one of your own at the end. */
@Composable
private fun AccentPicker(selected: Accent, custom: Int?, onSelect: (Accent) -> Unit, onCustom: () -> Unit) {
    SwatchGrid(Accent.entries.size + 1) { index, size ->
        val accent = Accent.entries.getOrNull(index)
        if (accent == null) {
            OwnSwatch(custom?.let { Qashy.colors.accent }, stringResource(R.string.custom_color), size, onCustom)
            return@SwatchGrid
        }
        // The wallpaper's swatch is in the phone's own colors, whatever is chosen now.
        val phone = if (accent == Accent.Wallpaper) solidColors(Paints(accent)) else null
        Swatch(phone?.accent ?: accent.color, stringResource(accent.label), custom == null && accent == selected, size, { onSelect(accent) }) {
            if (phone != null) Icon(Icons.image, contentDescription = null, Modifier.size(22.dp), tint = phone.onAccent)
        }
    }
}

/** What the surfaces can be tinted with: Qashy's own, a few more and one of your own. */
@Composable
private fun BackgroundPicker(settings: Settings, onSelect: (Int?) -> Unit, onCustom: () -> Unit) {
    val chosen = settings.customBackground
    val (plain, plainName) = untinted(settings)
    SwatchGrid(GROUNDS.size + 1) { index, size ->
        val ground = GROUNDS.getOrNull(index)
        if (ground == null) {
            val own = chosen?.takeIf { color -> GROUNDS.none { it.color == color } }
            OwnSwatch(own?.let(::rgbColor), stringResource(R.string.custom_color), size, onCustom)
            return@SwatchGrid
        }
        val first = index == 0
        val fill = if (first) plain else rgbColor(ground.color)
        val name = stringResource(if (first) plainName else ground.name)
        Swatch(fill, name, if (first) chosen == null else chosen == ground.color, size, {
            onSelect(ground.color.takeUnless { first })
        })
    }
}

/** The swatch and name of no tint at all: Qashy's own, or with Material You the wallpaper's. */
@Composable
private fun untinted(settings: Settings): Pair<Color, Int> =
    if (settings.accent == Accent.Wallpaper && settings.customAccent == null) {
        solidColors(Paints(Accent.Wallpaper)).tones.clear to R.string.background_wallpaper
    } else {
        rgbColor(GROUNDS.first().color) to GROUNDS.first().name
    }

/** The colors [paints] gives before any glass, in the theme that is up. */
@Composable
private fun solidColors(paints: Paints): QashyColors {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val theme = if (Qashy.colors.isDark) ThemeMode.Dark else ThemeMode.Light
    return remember(context, configuration, theme, paints) { colorsFor(context, theme, paints) }
}

/** Rows of swatches, six to a row where they fit. */
@Composable
private fun SwatchGrid(count: Int, swatch: @Composable (index: Int, size: Dp) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Six while each can still be 44dp.
        val row = if (maxWidth >= 44.dp * 6 + 8.dp * 5) 6 else 5
        val size = min(48.dp, (maxWidth - 8.dp * (row - 1)) / row)
        Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            (0 until count).chunked(row).forEach { cells ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    cells.forEach { swatch(it, size) }
                    repeat(row - cells.size) { Spacer(Modifier.size(size)) }
                }
            }
        }
    }
}

/** A round color. The chosen one squares off and gets a ring. */
@Composable
private fun Swatch(
    fill: Color,
    name: String,
    on: Boolean,
    size: Dp,
    onSelect: () -> Unit,
    mark: @Composable () -> Unit = {},
) {
    val shape = chosenShape(on)
    Box(
        Modifier
            .size(size)
            // Ahead of what is drawn, so that a press dips the whole swatch.
            .selectable(on, role = Role.RadioButton, onClick = onSelect)
            .ringed(on, shape, Qashy.colors.ink)
            .clip(shape)
            .pane(fill, shape, filled = true)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) { mark() }
}

/** The swatch for a color of your own: every hue around the one you have, which [color] is, if any. */
@Composable
private fun OwnSwatch(color: Color?, name: String, size: Dp, onClick: () -> Unit) {
    val on = color != null
    val shape = chosenShape(on)
    val middle = color ?: Qashy.colors.background
    Box(
        Modifier
            .size(size)
            .selectable(on, role = Role.RadioButton, onClick = onClick)
            .ringed(on, shape, Qashy.colors.ink)
            .clip(shape)
            .background(Brush.sweepGradient(RAINBOW))
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize(0.62f).clip(shape).background(middle), contentAlignment = Alignment.Center) {
            Icon(Icons.plus, contentDescription = null, Modifier.size(18.dp), tint = if (on) inkOn(middle) else Qashy.colors.ink)
        }
    }
}

/** A swatch's shape, which squares off as it is chosen. */
@Composable
private fun chosenShape(on: Boolean): RoundedCornerShape {
    // Only the choosing springs, so that the corner keeps step with every other while Corners changes.
    val chosen by animateFloatAsState(
        if (on) 1f else 0f,
        spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium),
        label = "chosen",
    )
    return RoundedCornerShape(lerp(Qashy.corner(24.dp), Qashy.corner(16.dp), chosen).coerceAtLeast(0.dp))
}

/** A ring outside what is chosen, which keeps its full size. The corners share their centres. */
private fun Modifier.ringed(on: Boolean, shape: RoundedCornerShape, ink: Color): Modifier = drawBehind {
    if (!on) return@drawBehind
    val out = 4.dp.toPx()
    drawRoundRect(
        color = ink,
        topLeft = Offset(-out, -out),
        size = Size(size.width + 2 * out, size.height + 2 * out),
        cornerRadius = CornerRadius(shape.topStart.toPx(size, this) + out),
        style = Stroke(2.dp.toPx()),
    )
}

/** A background to choose, by the color that tints it. */
private class Tint(val color: Int, @StringRes val name: Int)

private val GROUNDS = listOf(
    Tint(0x2B5572, R.string.background_teal),
    Tint(0x595E63, R.string.background_graphite),
    Tint(0x702A7E, R.string.background_plum),
    Tint(0x2A6F41, R.string.background_forest),
    Tint(0x833E21, R.string.background_ember),
)

private val RAINBOW = listOf(0xFFFF6B6B, 0xFFFFD166, 0xFF7BD88F, 0xFF4FC3F7, 0xFF9B8CFF, 0xFFFF82C3, 0xFFFF6B6B).map(::Color)

/** The price of the sample, in the smallest unit of the home currency. */
private const val SAMPLE_MINOR = 1_600L

internal val Accent.label: Int
    get() = when (this) {
        Accent.Blue -> R.string.accent_blue
        Accent.Marigold -> R.string.accent_marigold
        Accent.Jade -> R.string.accent_jade
        Accent.Orchid -> R.string.accent_orchid
        Accent.Aqua -> R.string.accent_aqua
        Accent.Lime -> R.string.accent_lime
        Accent.Tangerine -> R.string.accent_tangerine
        Accent.Rose -> R.string.accent_rose
        Accent.Sand -> R.string.accent_sand
        Accent.Wallpaper -> R.string.accent_wallpaper
    }
