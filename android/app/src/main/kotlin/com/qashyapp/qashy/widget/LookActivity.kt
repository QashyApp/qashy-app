package com.qashyapp.qashy.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.qashyapp.qashy.QashyApp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.SystemBars
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.OwnLook
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.Style
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.data.WidgetChart
import com.qashyapp.qashy.data.WidgetLook
import com.qashyapp.qashy.data.paints
import com.qashyapp.qashy.data.readWidgetLook
import com.qashyapp.qashy.data.stored
import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.money.formatMoney
import com.qashyapp.qashy.money.toMinor
import com.qashyapp.qashy.settings.label
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyTheme
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.SEEN
import com.qashyapp.qashy.theme.ambient
import com.qashyapp.qashy.theme.color
import com.qashyapp.qashy.theme.colorsFor
import com.qashyapp.qashy.theme.contrast
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.rgb
import com.qashyapp.qashy.theme.rgbColor
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.ColorPickerSheet
import com.qashyapp.qashy.ui.PrimaryButton
import com.qashyapp.qashy.ui.Ready
import com.qashyapp.qashy.ui.Segmented
import com.qashyapp.qashy.ui.SwitchRow
import com.qashyapp.qashy.ui.centered
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.roundToInt

private val CARD = RoundedCornerShape(28.dp)

/** The place the preview stands in, and the height of the widget in it: one four cells wide and two high. */
private val WALL = 200.dp
private val SHOWN_HEIGHT = 160.dp
private val WALL_CORNER = 28.dp

/**
 * Dressing one widget, from a long press on it: what a budget widget shows, and a look that follows
 * the app's or is the widget's own. The preview stands on the phone's wallpaper, with made-up figures.
 */
class LookActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val answer = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(RESULT_CANCELED, answer)
        // Other apps may start this, so it does nothing but for a widget of this app.
        val provider = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider
        val budget = provider == ComponentName(this, BudgetWidget::class.java)
        if (!budget && provider != ComponentName(this, SubsWidget::class.java)) return finish()
        val container = (application as QashyApp).container
        enableEdgeToEdge()
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(null)
            val current = settings ?: return@setContent
            SystemBars(current.theme, current.paints)
            // Solid, as the picker's sheet must not blur the preview it is changing.
            QashyTheme(current.theme, current.paints, current.look, solidSheets = true) {
                CompositionLocalProvider(LocalContentColor provides Qashy.colors.ink) {
                    Dress(current, current.widgetLook(id), budget) { look ->
                        lifecycleScope.launch {
                            container.settings.setWidgetLook(id, look)
                            container.widgets.refresh()
                            setResult(RESULT_OK, answer)
                            finish()
                        }
                    }
                }
            }
        }
    }
}

/** Which of the widget's own colors the picker is up for. */
private enum class Picking { Accent, Card }

@Composable
private fun Dress(settings: Settings, kept: WidgetLook, budget: Boolean, onDone: (WidgetLook) -> Unit) {
    // Kept as text, so that a turn of the phone, or to dark, keeps what is being tried.
    var trying by rememberSaveable { mutableStateOf(kept.stored()) }
    var picking by rememberSaveable { mutableStateOf<Picking?>(null) }
    val look = remember(trying) { readWidgetLook(trying) ?: WidgetLook() }

    val context = LocalContext.current
    val phone = LocalConfiguration.current
    val app = remember(context, phone, settings.theme, settings.paints) { colorsFor(context, settings.theme, settings.paints) }
    fun appOpacity(style: Style) = if (style == Style.Glass) (widgetGlass(app, settings).widget * 100).roundToInt() else 100
    val follows = OwnLook(settings.look.style, appOpacity(settings.look.style))
    val synced = look.own == null
    val shown = look.own ?: follows

    fun dress(next: WidgetLook) {
        trying = next.stored()
    }
    fun own(change: (OwnLook) -> OwnLook) {
        look.own?.let { dress(look.copy(own = change(it))) }
    }

    var hole by remember { mutableStateOf(Rect.Zero) }
    val glass = Qashy.glass
    val page = Qashy.colors.background
    Box(Modifier.fillMaxSize()) {
        // The page, with a hole in it for the wallpaper to show under the preview.
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    val path = Path().apply { addRoundRect(RoundRect(hole, CornerRadius(WALL_CORNER.toPx()))) }
                    clipPath(path, ClipOp.Difference) { this@drawWithContent.drawContent() }
                }
                .then(if (glass == null) Modifier.background(page) else Modifier.ambient(page, glass)),
        )
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(
                Modifier
                    .centered()
                    .verticalScroll(rememberScrollState())
                    // All of it on one screen; only very large text has to scroll.
                    .heightIn(min = maxHeight)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.widget_look), Modifier.semantics { heading() }, style = QashyText.title)
                Preview(look, settings, budget, Modifier.onGloballyPositioned { hole = it.boundsInRoot() })
                if (budget) {
                    Labeled(stringResource(R.string.widget_shows)) {
                        Segmented(
                            options = WidgetChart.entries,
                            selected = look.chart,
                            label = {
                                stringResource(
                                    when (it) {
                                        WidgetChart.Ring -> R.string.look_ring
                                        WidgetChart.Bar -> R.string.look_bar
                                        WidgetChart.Tank -> R.string.look_tank
                                        WidgetChart.Days -> R.string.look_days
                                    },
                                )
                            },
                            onSelect = { dress(look.copy(chart = it)) },
                        )
                    }
                    Labeled(stringResource(R.string.widget_card)) {
                        Segmented(
                            options = listOf(false, true),
                            selected = look.filled,
                            label = { stringResource(if (it) R.string.card_filled else R.string.card_plain) },
                            onSelect = { dress(look.copy(filled = it)) },
                        )
                    }
                }
                Box(Modifier.fillMaxWidth().pane(Qashy.colors.card, rounded(24.dp)).padding(horizontal = 16.dp)) {
                    SwitchRow(
                        stringResource(R.string.widget_sync),
                        stringResource(if (synced) R.string.widget_sync_on else R.string.widget_sync_off),
                        synced,
                        // Its own look is put by while it follows the app's, and comes back with it off.
                        { on ->
                            dress(
                                if (on) look.copy(own = null, kept = look.own) else look.copy(own = look.kept ?: follows, kept = null),
                            )
                        },
                    )
                }
                Labeled(stringResource(R.string.style)) {
                    Segmented(
                        options = Style.entries,
                        selected = shown.style,
                        label = { stringResource(if (it == Style.Flat) R.string.style_flat else R.string.style_glass) },
                        onSelect = { style ->
                            own {
                                // An opacity left as the style had it moves to what the new style has.
                                val opacity = if (it.opacity == appOpacity(it.style)) appOpacity(style) else it.opacity
                                it.copy(style = style, opacity = opacity)
                            }
                        },
                        enabled = { !synced },
                    )
                }
                Labeled(stringResource(R.string.widget_opacity)) {
                    val name = stringResource(R.string.widget_opacity)
                    val colors = SliderDefaults.colors(
                        thumbColor = Qashy.colors.ink,
                        activeTrackColor = Qashy.colors.mark,
                        inactiveTrackColor = Qashy.colors.well,
                    )
                    val state = remember { SliderState(shown.opacity.toFloat(), trackRange = 0f..100f) }
                    state.value = shown.opacity.toFloat()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Slider(
                            state = state,
                            onValueChange = { value -> own { it.copy(opacity = value.roundToInt()) } },
                            modifier = Modifier.weight(1f).semantics { contentDescription = name },
                            enabled = !synced,
                            colors = colors,
                            // Without the dot Material puts at the far end, which means nothing here.
                            track = { SliderDefaults.Track(it, enabled = !synced, colors = colors, drawStopIndicator = null) },
                        )
                        Text(
                            stringResource(R.string.percent, shown.opacity),
                            Modifier.width(48.dp).alpha(if (synced) 0.4f else 1f),
                            textAlign = TextAlign.End,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Labeled(stringResource(R.string.widget_colors)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Nothing on the subscriptions widget is drawn in the accent.
                        if (budget) {
                            ColorChip(
                                stringResource(R.string.accent),
                                shown.accent?.let(::rgbColor) ?: app.accent,
                                !synced,
                                Modifier.weight(1f),
                            ) { picking = Picking.Accent }
                        }
                        ColorChip(
                            stringResource(R.string.background),
                            shown.background?.let(::rgbColor) ?: app.card,
                            // A filled card is the accent, so there is nothing for this to color.
                            !synced && !look.filled,
                            Modifier.weight(1f),
                        ) { picking = Picking.Card }
                    }
                }
                Spacer(Modifier.weight(1f))
                PrimaryButton(stringResource(R.string.done), { onDone(look) })
            }
        }
    }

    when (picking) {
        Picking.Accent -> {
            val card = shown.background?.let(::rgbColor) ?: app.card
            val pick: (Int) -> Unit = { rgb -> own { it.copy(accent = rgb) } }
            ColorPickerSheet(
                title = stringResource(R.string.widget_accent),
                color = shown.accent?.let(::rgbColor) ?: app.accent,
                ready = remember { Accent.entries.filter { it != Accent.Wallpaper }.map { Ready(it.color, it.label) } },
                onPick = pick,
                onDrag = pick,
                onDismiss = { picking = null },
                note = { if (contrast(it, card) < SEEN) stringResource(R.string.color_adjusted) else null },
            )
        }
        Picking.Card -> {
            val pick: (Int) -> Unit = { rgb -> own { it.copy(background = rgb) } }
            ColorPickerSheet(
                title = stringResource(R.string.widget_background),
                color = shown.background?.let(::rgbColor) ?: app.card,
                ready = remember(app) {
                    listOf(
                        // The app's own card, which is no color of the widget's.
                        Ready(app.card, R.string.background_apps) { own { it.copy(background = null) } },
                        Ready(Color.Black, R.string.color_black),
                        Ready(Color.White, R.string.color_white),
                        Ready(Color(0xFF23272B), R.string.background_graphite),
                        Ready(Color(0xFF34163B), R.string.background_plum),
                        Ready(Color(0xFF12311D), R.string.background_forest),
                        Ready(Color(0xFF3B1C0F), R.string.background_ember),
                    )
                },
                onPick = pick,
                onDrag = pick,
                onDismiss = { picking = null },
            )
        }
        null -> Unit
    }
}

/** One row: its name, then the choice. */
@Composable
private fun Labeled(name: String, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.width(72.dp), color = Qashy.colors.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun ColorChip(name: String, color: Color, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = rounded(22.dp)
    Row(
        modifier
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .pane(Qashy.colors.well, shape)
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(20.dp).clip(CircleShape).background(color).border(1.dp, Qashy.colors.ink.copy(alpha = 0.3f), CircleShape))
        // A long word in large text shrinks to fit rather than being cut.
        Text(name, fontWeight = FontWeight.Bold, maxLines = 1, autoSize = TextAutoSize.StepBased(10.sp, 13.sp))
    }
}

/** The widget as it will be drawn, over the wallpaper. */
@Composable
private fun Preview(look: WidgetLook, settings: Settings, budget: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val name = stringResource(R.string.widget_preview)
    BoxWithConstraints(modifier.fillMaxWidth().height(WALL), contentAlignment = Alignment.Center) {
        val wide: Dp = min(maxWidth - 16.dp, 360.dp)
        // Drawn again when the phone turns dark or its wallpaper changes, too.
        val phone = LocalConfiguration.current
        val picture = remember(look, budget, wide, settings, phone) {
            val day = LocalDate.of(2026, 1, 18)
            val painter = painter(
                context, settings, settings.theme, wide.value, SHOWN_HEIGHT.value, density, look.own, budget && look.filled,
            )
            if (budget) {
                val standing = sample(settings.currency).standing(day, DayOfWeek.SUNDAY)
                val words = BudgetWords(context.resources, standing, settings.currency, day)
                painter.budget(look.chart, look.filled, standing, words, day)
            } else {
                painter.subscriptions(sampleCharges(context, settings, day), day)
            }
            painter.bitmap.asImageBitmap()
        }
        Image(picture, contentDescription = name, Modifier.size(wide, SHOWN_HEIGHT).clip(CARD))
    }
}

/** A month part way through, to show a budget widget with. */
internal fun sample(currency: String): BudgetFigures {
    val first = LocalDate.of(2026, 1, 1)
    val spent = listOf(60, 0, 140, 90, 35, 210, 80, 0, 120, 55, 300, 45, 0, 95, 130, 70, 40, 50)
    return BudgetFigures(
        budget = Budget(id = "", amountMinor = toMinor(3000, currency), period = "month", createdAt = 0, updatedAt = 0),
        first = first,
        amount = toMinor(3000, currency),
        carried = 0,
        spent = spent.withIndex().associate { (i, amount) -> first.toEpochDay() + i to toMinor(amount, currency) },
    )
}

/** A few charges to come, to show a subscriptions widget with. */
private fun sampleCharges(context: Context, settings: Settings, day: LocalDate): List<SubFigure> {
    val font = context.resources.getFont(R.font.bricolage_bold)
    val size = (34 * context.resources.displayMetrics.density).roundToInt()
    fun charge(name: Int, amount: Int, inDays: Long): SubFigure {
        val title = context.getString(name)
        fun tile(theme: ThemeMode) =
            tileBitmap(null, title, colorsFor(context, theme, settings.paints), font, size)
        return SubFigure(
            title,
            formatMoney(toMinor(amount, settings.currency), settings.currency),
            day.plusDays(inDays),
            tile(ThemeMode.Light),
            tile(ThemeMode.Dark),
        )
    }
    return listOf(
        charge(R.string.sample_rent, 3200, 1),
        charge(R.string.sample_internet, 90, 5),
        charge(R.string.sample_gym, 180, 12),
    )
}
