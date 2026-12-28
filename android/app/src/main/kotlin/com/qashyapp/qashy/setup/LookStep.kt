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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.AppViewModel
import com.qashyapp.qashy.R
import com.qashyapp.qashy.data.Look
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.Style
import com.qashyapp.qashy.settings.BarChoices
import com.qashyapp.qashy.settings.ColorChoices
import com.qashyapp.qashy.settings.Sample
import com.qashyapp.qashy.settings.ShapeChoices
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.colorsFor
import com.qashyapp.qashy.theme.held
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.PrimaryButton
import com.qashyapp.qashy.ui.fadedEdges

/**
 * Choosing how the app looks: two ready-made looks, or every part by hand. A choice shows at once,
 * on this very page. [start] is what the look was on the way in, which Flat goes back to.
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
                    Modifier.clickable(role = Role.Button, onClick = onClick)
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
    val own = colorsFor(LocalContext.current, settings.theme, settings.accent)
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
 * to swipe and arrange. Leaving without saving puts things back as they were.
 */
@Composable
internal fun ChooseLook(settings: Settings, app: AppViewModel, onBack: () -> Unit, onSave: () -> Unit) {
    val scroll = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = Qashy.room.side)
            .padding(top = 4.dp, bottom = 16.dp),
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
            Modifier.weight(1f).fillMaxWidth().fadedEdges(scroll, Qashy.colors.background).verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(Qashy.room.between),
        ) {
            Sample(settings.currency)
            ColorChoices(settings, app::setTheme, app::setAccent, app::setLook)
            BarChoices(settings.look, app::setLook)
            ShapeChoices(settings, app::setBudgetLook, app::setLook)
        }
        PrimaryButton(stringResource(R.string.save), onSave)
    }
}

/** The same choice, put once to someone who set Qashy up before there was one. */
@Composable
internal fun OfferScreen(settings: Settings, app: AppViewModel) {
    var custom by rememberSaveable { mutableStateOf(false) }
    val back = {
        app.revertLook()
        custom = false
    }
    BackHandler(custom, back)
    AnimatedContent(custom, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(120)) }, label = "offer") {
        if (it) {
            ChooseLook(settings, app, onBack = back, onSave = app::lookOffered)
        } else {
            LookStep(
                settings,
                start = app.startingLook(settings.look),
                onPick = app::setLook,
                onCustom = {
                    app.holdLook()
                    custom = true
                },
                onNext = app::lookOffered,
                offer = true,
            )
        }
    }
}
