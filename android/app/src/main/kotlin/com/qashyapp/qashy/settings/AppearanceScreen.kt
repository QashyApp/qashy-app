package com.qashyapp.qashy.settings

import com.qashyapp.qashy.theme.held
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.BarStyle
import com.qashyapp.qashy.data.Bend
import com.qashyapp.qashy.data.BudgetLook
import com.qashyapp.qashy.data.Clarity
import com.qashyapp.qashy.data.Corners
import com.qashyapp.qashy.data.Look
import com.qashyapp.qashy.data.PlusPlace
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.Spacing
import com.qashyapp.qashy.data.Style
import com.qashyapp.qashy.data.Swipe
import com.qashyapp.qashy.data.Swipes
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.home.ExpenseCard
import com.qashyapp.qashy.money.formatMoney
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.color
import com.qashyapp.qashy.theme.colorsFor
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.LocalFloating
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
    onAccent: (Accent) -> Unit,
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
        ColorChoices(settings, onTheme, onAccent, onLook)
        BarChoices(settings.look, onLook)
        ShapeChoices(settings, onBudgetLook, onLook)
        SwipeChoices(settings.look, onLook)
        ArrangeRow(settings.look.home.shown.size, onArrange)
    }
}

/** Style, theme and accent. */
@Composable
internal fun ColorChoices(
    settings: Settings,
    onTheme: (ThemeMode) -> Unit,
    onAccent: (Accent) -> Unit,
    onLook: ((Look) -> Look) -> Unit,
) {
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
            AccentPicker(settings.accent, onAccent)
            if (settings.accent == Accent.Wallpaper) {
                Text(stringResource(R.string.wallpaper_note), color = Qashy.colors.muted, fontSize = 13.sp)
            }
        }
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
        }
        Choice(stringResource(R.string.swipe_left)) {
            SwipeOptions(list, swipes.left) { swipe -> choose { it.copy(left = swipe) } }
        }
        Choice(stringResource(R.string.swipe_right)) {
            SwipeOptions(list, swipes.right) { swipe -> choose { it.copy(right = swipe) } }
        }
    }
}

/** What one way can do on [list]'s rows. */
@Composable
private fun SwipeOptions(list: SwipeList, chosen: Swipe, onChoose: (Swipe) -> Unit) {
    val options = Swipe.entries.filter { it != Swipe.Own || list.own != null }
    Segmented(
        options = options,
        selected = chosen,
        label = {
            stringResource(
                when (it) {
                    Swipe.Delete -> R.string.delete
                    Swipe.Edit -> R.string.edit
                    Swipe.Duplicate -> R.string.duplicate
                    Swipe.Own -> list.own ?: R.string.swipe_off
                    Swipe.Off -> R.string.swipe_off
                },
            )
        },
        onSelect = onChoose,
        // Two even rows: four in two and two, five in three and two.
        perRow = (options.size + 1) / 2,
    )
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

/** Two rows of swatches. The chosen one squares off and gets a ring. */
@Composable
private fun AccentPicker(selected: Accent, onSelect: (Accent) -> Unit) {
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Accent.entries.chunked(ACCENTS_A_ROW).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { Swatch(it, it == selected) { onSelect(it) } }
            }
        }
    }
}

@Composable
private fun Swatch(accent: Accent, on: Boolean, onSelect: () -> Unit) {
    val ink = Qashy.colors.ink
    // Only the choosing springs, so that the corner keeps step with every other while Corners changes.
    val chosen by animateFloatAsState(
        if (on) 1f else 0f,
        spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium),
        label = "chosen",
    )
    val corner = lerp(Qashy.corner(24.dp), Qashy.corner(16.dp), chosen).coerceAtLeast(0.dp)
    val shape = RoundedCornerShape(corner)
    val name = stringResource(accent.label)
    // The wallpaper's swatch is in the phone's own colors, whatever is chosen now.
    val phone = if (accent == Accent.Wallpaper) {
        val context = LocalContext.current
        val configuration = LocalConfiguration.current
        val theme = if (Qashy.colors.isDark) ThemeMode.Dark else ThemeMode.Light
        remember(context, configuration, theme) { colorsFor(context, theme, accent) }
    } else {
        null
    }
    Box(
        Modifier
            .size(48.dp)
            // Ahead of what is drawn, so that a press dips the whole swatch.
            .selectable(on, role = Role.RadioButton, onClick = onSelect)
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
            .pane(phone?.accent ?: accent.color, shape, filled = true)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        if (phone != null) Icon(Icons.image, contentDescription = null, Modifier.size(22.dp), tint = phone.onAccent)
    }
}

private const val ACCENTS_A_ROW = 5

/** The price of the sample, in the smallest unit of the home currency. */
private const val SAMPLE_MINOR = 1_600L

private val Accent.label: Int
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
