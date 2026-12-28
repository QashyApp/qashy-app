package com.qashyapp.qashy.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qashyapp.qashy.data.paints
import com.qashyapp.qashy.QashyApp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.SystemBars
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.WidgetLook
import com.qashyapp.qashy.db.Budget
import com.qashyapp.qashy.money.toMinor
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyTheme
import com.qashyapp.qashy.theme.ambient
import java.time.DayOfWeek
import java.time.LocalDate

private val TALL = 160.dp
private val CARD = RoundedCornerShape(28.dp)

/** Picking how a budget widget is drawn, from a long press on it. It shows made-up figures only. */
class LookActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val answer = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(RESULT_CANCELED, answer)
        // Other apps may start this, so it does nothing but for a widget of this app.
        val provider = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider
        if (provider != ComponentName(this, BudgetWidget::class.java)) return finish()
        val container = (application as QashyApp).container
        enableEdgeToEdge()
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(null)
            val current = settings ?: return@setContent
            SystemBars(current.theme, current.paints)
            QashyTheme(current.theme, current.paints, current.look) {
                Looks(current, current.widgetLook(id)) { look ->
                    container.inBackground {
                        container.settings.setWidgetLook(id, look)
                        container.widgets.refresh()
                    }
                    setResult(RESULT_OK, answer)
                    finish()
                }
            }
        }
    }
}

@Composable
private fun Looks(settings: Settings, chosen: WidgetLook, onPick: (WidgetLook) -> Unit) {
    val glass = Qashy.glass
    val background = Qashy.colors.background
    Column(
        Modifier
            .fillMaxSize()
            .then(if (glass == null) Modifier.background(background) else Modifier.ambient(background, glass))
            .verticalScroll(rememberScrollState())
            .safeDrawingPadding()
            .padding(16.dp)
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.widget_look), style = MaterialTheme.typography.titleLarge, color = Qashy.colors.ink)
        WidgetLook.entries.forEach { look ->
            val name = stringResource(
                when (look) {
                    WidgetLook.Ring -> R.string.look_ring
                    WidgetLook.Number -> R.string.look_number
                    WidgetLook.Accent -> R.string.look_accent
                    WidgetLook.Tank -> R.string.look_tank
                    WidgetLook.Days -> R.string.look_days
                },
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .selectable(look == chosen, role = Role.RadioButton) { onPick(look) }
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Sample(look, settings, look == chosen)
                Text(name, color = Qashy.colors.ink, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Sample(look: WidgetLook, settings: Settings, chosen: Boolean) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val ring = if (chosen) Qashy.colors.accent else Color.Transparent
    BoxWithConstraints(Modifier.fillMaxWidth().height(TALL)) {
        val wide = maxWidth.value
        // Drawn again when the phone turns dark or its wallpaper changes, too.
        val phone = LocalConfiguration.current
        val style = settings.look.style to settings.look.clarity
        val picture = remember(look, wide, settings.theme, settings.paints, style, settings.currency, phone) {
            val painter = painter(context, settings, settings.theme, wide, TALL.value, density)
            val day = LocalDate.of(2026, 1, 18)
            val standing = sample(settings.currency).standing(day, DayOfWeek.SUNDAY)
            painter.budget(look, standing, BudgetWords(context.resources, standing, settings.currency, day), day)
            painter.bitmap.asImageBitmap()
        }
        Image(picture, contentDescription = null, Modifier.fillMaxSize().clip(CARD).border(2.dp, ring, CARD))
    }
}

/** A month part way through, to show each look with. */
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
