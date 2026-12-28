package com.qashyapp.qashy.setup

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.AppViewModel
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.BudgetLook
import com.qashyapp.qashy.data.Look
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.Style
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.data.paints
import com.qashyapp.qashy.settings.BarChoices
import com.qashyapp.qashy.settings.ColorChoices
import com.qashyapp.qashy.settings.Sample
import com.qashyapp.qashy.settings.ShapeChoices
import com.qashyapp.qashy.shell.WithBar
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.colorsFor
import com.qashyapp.qashy.theme.held
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.PrimaryButton
import com.qashyapp.qashy.ui.fadedTop

/**
 * Choosing how the app looks: two ready-made looks, or every part by hand. A choice shows at once,
 * on this very page. [start] is the look Flat stands for.
 */
@Composable
internal fun LookStep(
    settings: Settings,
    start: Look,
    onPick: ((Look) -> Look) -> Unit,
    onCustom: () -> Unit,
    onNext: () -> Unit,
    /** Shown once after an update, to someone who has a look already. */
    offer: Boolean = false,
) {
    val look = settings.look
    val flat = look == look.inFlat(start)
    val glass = look == look.inGlass()
    SetupPage(
        title = stringResource(R.string.choose_look),
        detail = stringResource(if (offer) R.string.offer_look_detail else R.string.choose_look_detail),
        actions = { PrimaryButton(stringResource(R.string.next), onNext) },
    ) {
        Column(Modifier.padding(top = 4.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LookCard(
                settings,
                Picture.Flat,
                R.string.style_flat,
                if (offer && start.style == Style.Flat) R.string.flat_detail_yours else R.string.flat_detail,
                selected = flat,
                onClick = { onPick { it.inFlat(start) } },
            )
            LookCard(
                settings,
                Picture.Glass,
                R.string.style_glass,
                R.string.glass_detail,
                selected = glass,
                onClick = { onPick { it.inGlass() } },
            )
            LookCard(
                settings,
                Picture.Own,
                R.string.choose_yourself,
                R.string.choose_yourself_detail,
                selected = !flat && !glass,
                onClick = onCustom,
                opens = true,
            )
        }
    }
}

private enum class Picture { Flat, Glass, Own }

/** One way to go. [opens] one leads to another page, and the others are chosen where they are. */
@Composable
private fun LookCard(
    settings: Settings,
    picture: Picture,
    @StringRes name: Int,
    @StringRes detail: Int,
    selected: Boolean,
    onClick: () -> Unit,
    opens: Boolean = false,
) {
    val shape = rounded(24.dp)
    val ring by animateColorAsState(
        if (selected) Qashy.colors.accent else Qashy.colors.accent.copy(alpha = 0f),
        label = "chosen",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .held(shape)
            .then(
                if (opens) {
                    // Ringed when the look is one's own, which a screen reader must hear too.
                    Modifier.clickable(role = Role.Button, onClick = onClick).semantics { this.selected = selected }
                } else {
                    Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)
                },
            )
            .pane(Qashy.colors.card, shape)
            .border(2.dp, ring, shape)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        LookPicture(settings, picture)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(name), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(stringResource(detail), color = Qashy.colors.muted, fontSize = 14.sp)
        }
        if (opens) {
            Icon(Icons.forward, contentDescription = null, Modifier.size(20.dp), tint = Qashy.colors.muted)
        } else {
            val accent = Qashy.colors.accent
            val muted = Qashy.colors.muted
            Box(
                Modifier.size(22.dp).drawBehind {
                    val line = 2.dp.toPx()
                    drawCircle(if (selected) accent else muted, size.minDimension / 2 - line / 2, style = Stroke(line))
                    if (selected) drawCircle(accent, size.minDimension / 4)
                },
            )
        }
    }
}

/** A tiny phone wearing the look. */
@Composable
private fun LookPicture(settings: Settings, picture: Picture) {
    val own = colorsFor(LocalContext.current, settings.theme, settings.paints)
    val ink = Qashy.colors.ink
    Box(
        Modifier
            .size(52.dp, 72.dp)
            .clip(rounded(12.dp))
            .drawBehind {
                drawRect(own.background)
                if (picture == Picture.Own) return@drawBehind
                val glass = picture == Picture.Glass
                if (glass) {
                    listOf(own.accent to Offset(size.width * 0.8f, 0f), Orchid to Offset(0f, size.height * 0.9f))
                        .forEach { (color, at) ->
                            val light = listOf(color.copy(alpha = 0.7f), color.copy(alpha = 0f))
                            drawRect(Brush.radialGradient(light, at, size.width))
                        }
                }
                val card = if (!glass) own.card else Color.White.copy(alpha = if (own.isDark) 0.12f else 0.6f)
                val edge = Color.White.copy(alpha = if (own.isDark) 0.35f else 0.9f)
                fun piece(left: Float, top: Float, wide: Float, tall: Float, color: Color, corner: Float) {
                    val at = Offset(size.width * left, size.height * top)
                    val area = Size(size.width * wide, size.height * tall)
                    val round = CornerRadius(corner.dp.toPx())
                    drawRoundRect(color, at, area, round)
                    if (glass) drawRoundRect(edge, at, area, round, style = Stroke(1.dp.toPx()))
                }
                piece(0.12f, 0.12f, 0.76f, 0.24f, card, 5f)
                piece(0.12f, 0.43f, 0.76f, 0.16f, card, 4f)
                if (glass) {
                    piece(0.1f, 0.77f, 0.56f, 0.15f, card, 8f)
                    piece(0.72f, 0.77f, 0.2f, 0.15f, own.accent.copy(alpha = 0.85f), 8f)
                } else {
                    drawRect(own.nav, Offset(0f, size.height * 0.8f), Size(size.width, size.height * 0.2f))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (picture == Picture.Own) Icon(Icons.settings, contentDescription = null, Modifier.size(24.dp), tint = ink)
    }
}

/** One of the three lights behind glass, for its picture. */
private val Orchid = Color(0xFFD896F7)

/**
 * "Choose yourself": everything under Appearance but swipes and arranging Home, which want something
 * to swipe and arrange. The bar and the + show at its foot as they are chosen. Leaving without saving puts things back as they were.
 */
@Composable
internal fun ChooseLook(settings: Settings, app: AppViewModel, onBack: () -> Unit, onSave: () -> Unit) {
    // A page sliding away still takes touches, which must no longer change anything.
    fun tryOn(change: Settings.() -> Settings) {
        if (app.beforeOwn != null) app.tryOn(change)
    }
    val setTheme: (ThemeMode) -> Unit = { theme -> tryOn { copy(theme = theme) } }
    val setAccent: (Accent, Int?) -> Unit = { accent, custom -> tryOn { copy(accent = accent, customAccent = custom) } }
    val setBackground: (Int?) -> Unit = { custom -> tryOn { copy(customBackground = custom) } }
    val setBudgetLook: (BudgetLook) -> Unit = { drawn -> tryOn { copy(budgetLook = drawn) } }
    val setLook: ((Look) -> Look) -> Unit = { change -> tryOn { copy(look = change(look)) } }
    val scroll = rememberScrollState()
    WithBar(settings.look, button = { PrimaryButton(stringResource(R.string.save), onSave) }) { foot ->
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = Qashy.room.side)
                .padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val backLabel = stringResource(R.string.back)
                Box(
                    Modifier
                        .size(48.dp)
                        .clickable(role = Role.Button, onClick = onBack)
                        .semantics { contentDescription = backLabel },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.back, contentDescription = null)
                }
                Text(
                    stringResource(R.string.choose_yourself),
                    Modifier.weight(1f).semantics { heading() },
                    style = QashyText.title,
                )
            }
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .fadedTop(scroll)
                    .verticalScroll(scroll)
                    .padding(bottom = foot),
                verticalArrangement = Arrangement.spacedBy(Qashy.room.between),
            ) {
                Sample(settings.currency)
                ColorChoices(settings, setTheme, setAccent, setBackground, setLook)
                BarChoices(settings.look, setLook)
                ShapeChoices(settings, setBudgetLook, setLook)
            }
        }
    }
}

/** The same choice, put once to someone who set Qashy up before there was one. */
@Composable
internal fun OfferScreen(settings: Settings, app: AppViewModel) {
    // Which page is up is kept with what is being tried, so that a lock finds both as they were.
    val own = app.beforeOwn != null
    BackHandler(own, app::leaveOwn)
    AnimatedContent(own, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(120)) }, label = "offer") {
        if (it) {
            ChooseLook(settings, app, onBack = app::leaveOwn, onSave = { app.keepLook(offer = true) })
        } else {
            LookStep(
                settings,
                start = app.keptLook,
                onPick = { change -> app.tryOn { copy(look = change(look)) } },
                onCustom = app::openOwn,
                onNext = { app.keepLook(offer = true) },
                offer = true,
            )
        }
    }
}
