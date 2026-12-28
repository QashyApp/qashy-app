package com.qashyapp.qashy.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.util.Log
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.lerp
import com.qashyapp.qashy.AppRequest
import com.qashyapp.qashy.MainActivity
import com.qashyapp.qashy.R
import com.qashyapp.qashy.budget.chosen
import com.qashyapp.qashy.data.Ledger
import com.qashyapp.qashy.data.SealedFile
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.SettingsStore
import com.qashyapp.qashy.data.Style
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.Subscription
import com.qashyapp.qashy.logo.Art
import com.qashyapp.qashy.money.convert
import com.qashyapp.qashy.money.formatMoney
import com.qashyapp.qashy.rates.Rates
import com.qashyapp.qashy.subs.due
import com.qashyapp.qashy.theme.colorsFor
import com.qashyapp.qashy.theme.glassFor
import com.qashyapp.qashy.ui.regionWeekStart
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

const val ACTION_NEW_DAY = "com.qashyapp.qashy.NEW_DAY"

/** No widget is tall enough for more. */
private const val MOST_SUBS = 8
private const val TILE_DP = 34

/** How many pixels the pictures of one widget may come to, well within what Android takes. */
private const val MOST_PIXELS = 1_800_000f

/** What the widgets have to show. */
internal sealed interface Shown {
    data object NotSetUp : Shown

    data object Locked : Shown

    class Ready(val content: WidgetContent) : Shown
}

/**
 * The home and lock screen widgets. They are redrawn when what they show changes and once a day,
 * and nothing runs in between. While a password keeps the database closed they say so, unless the
 * user has let them keep a copy of what they show outside it.
 */
class Widgets(
    private val context: Context,
    private val ledger: Ledger,
    private val settings: SettingsStore,
    private val rates: Rates,
    private val art: Art,
    private val passwordOn: () -> Boolean,
    private val today: () -> LocalDate = LocalDate::now,
    private val copy: SealedFile = SealedFile(context, "widgets", "qashy-widgets"),
) {
    private val manager by lazy { AppWidgetManager.getInstance(context) }
    private val alarms = context.getSystemService(AlarmManager::class.java)

    /** One redraw at a time, so an older one never lands on top of a newer. */
    private val turn = Mutex()

    suspend fun refresh() = turn.withLock {
        withContext(Dispatchers.Default) {
            try {
                redraw()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // A widget that can't be drawn must not take the app down. Nothing of the user's is logged.
                Log.w("Qashy", "Widgets were not redrawn: ${error.javaClass.name}")
            }
        }
    }

    private suspend fun redraw() {
        val budgets = ids(BudgetWidget::class.java)
        val subs = ids(SubsWidget::class.java)
        val midnight = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, BudgetWidget::class.java).setAction(ACTION_NEW_DAY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (budgets.isEmpty() && subs.isEmpty()) {
            copy.erase()
            alarms.cancel(midnight)
            return
        }
        val current = settings.settings.first()
        val shown = shown(current)
        budgets.forEach { id -> push(id, current) { budget(this, current, id, shown) } }
        subs.forEach { id -> push(id, current) { subscriptions(this, shown) } }
        // Days left, what is due and the period itself all move on overnight. The phone isn't woken for it.
        val next = today().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        alarms.setWindow(AlarmManager.RTC, next, 10 * 60_000L, midnight)
    }

    private fun ids(widget: Class<*>): IntArray = manager.getAppWidgetIds(ComponentName(context, widget))

    /** What may be shown now. It also keeps the copy outside the password as it should be. */
    internal suspend fun shown(current: Settings): Shown {
        val password = passwordOn()
        // Before setup there is nothing to read, and reading would make a database.
        if (!current.setupDone || (password && !current.lockedWidgets)) {
            copy.erase()
            return if (current.setupDone) Shown.Locked else Shown.NotSetUp
        }
        if (!password) copy.erase()
        if (password && !ledger.isOpen) return kept()
        val content = try {
            read(current)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // Locking, or changing the lock, closes the database, perhaps while it is being read.
            if (ledger.isOpen) throw error
            return kept()
        }
        if (password) copy.write(encode(content))
        return Shown.Ready(content)
    }

    private fun kept(): Shown =
        copy.read()?.let { runCatching { decodeContent(it) }.getOrNull() }?.let { Shown.Ready(it) } ?: Shown.Locked

    private suspend fun read(current: Settings): WidgetContent {
        val day = today()
        val plan = ledger.allPlans().chosen(current.homeBudget, day)
        val categories = ledger.allCategories().associateBy { it.id }
        val upcoming = ledger.allSubscriptions()
            .filterNot { it.paused }
            .sortedWith(compareBy<Subscription>({ it.due }, { it.createdAt }))
            .take(MOST_SUBS)
        return WidgetContent(
            currency = current.currency,
            budget = plan?.let { figures(it, ledger.allTotals(), day, regionWeekStart()) },
            subs = upcoming.map { upcoming(it, categories[it.categoryId], current, day) },
        )
    }

    private suspend fun upcoming(sub: Subscription, category: Category?, current: Settings, day: LocalDate): SubFigure {
        val title = sub.name.ifEmpty { category?.name.orEmpty() }
        val rate = rates.kept(sub.currency, current.currency, day)?.rate
        val amount = if (rate == null) {
            formatMoney(sub.priceMinor, sub.currency)
        } else {
            formatMoney(convert(sub.priceMinor, sub.currency, current.currency, rate), current.currency)
        }
        val drawing = (sub.logo ?: category?.logo)?.let { art.load(it) }
        fun tile(theme: ThemeMode) = tileBitmap(
            drawing,
            title,
            colorsFor(context, theme, current.accent),
            context.resources.getFont(R.font.bricolage_bold),
            (TILE_DP * context.resources.displayMetrics.density).roundToInt(),
        )
        return if (current.theme == ThemeMode.System) {
            SubFigure(title, amount, sub.due, tile(ThemeMode.Light), tile(ThemeMode.Dark))
        } else {
            SubFigure(title, amount, sub.due, tile(current.theme))
        }
    }

    /** The sizes the home screen shows this widget at, such as upright and sideways. */
    private fun sizes(id: Int): List<SizeF> {
        val options = manager.getAppWidgetOptions(id)
        val given = options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
            .orEmpty()
            .filter { it.width > 0 && it.height > 0 }
            .distinct()
            .take(6)
        if (given.isNotEmpty()) return given
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        return listOf(if (width > 0 && height > 0) SizeF(width.toFloat(), height.toFloat()) else SizeF(320f, 160f))
    }

    private fun push(id: Int, current: Settings, face: Painter.() -> Face) {
        val sizes = sizes(id)
        // One that follows the phone carries a light and a dark picture, and the home screen picks.
        val themes = if (current.theme == ThemeMode.System) listOf(ThemeMode.Light, ThemeMode.Dark) else listOf(current.theme)
        val views = sizes.associateWith { size ->
            val density = min(
                context.resources.displayMetrics.density,
                sqrt(MOST_PIXELS / sizes.size / themes.size / (size.width * size.height)),
            )
            val painters = themes.map {
                val night = themes.size > 1 && it == ThemeMode.Dark
                painter(context, current, it, size.width, size.height, density, night)
            }
            views(painters.first(), face, night = painters.getOrNull(1))
        }
        manager.updateAppWidget(id, views.values.singleOrNull() ?: RemoteViews(views))
    }

    /** One widget at one size: the picture, what a tap on it opens and where the add button is. */
    internal fun views(painter: Painter, face: Painter.() -> Face, night: Painter? = null): RemoteViews {
        val drawn = painter.face()
        night?.face()
        return RemoteViews(context.packageName, R.layout.widget).apply {
            if (night == null) {
                setImageViewBitmap(R.id.picture, painter.bitmap)
            } else {
                setIcon(R.id.picture, "setImageIcon", Icon.createWithBitmap(painter.bitmap), Icon.createWithBitmap(night.bitmap))
            }
            setContentDescription(R.id.picture, drawn.spoken)
            setOnClickPendingIntent(R.id.picture, open(drawn.opens))
            setViewVisibility(R.id.add_top, if (drawn.add == Add.Top) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.add_bottom, if (drawn.add == Add.Bottom) View.VISIBLE else View.GONE)
            setOnClickPendingIntent(R.id.add_top, open(AppRequest.NewExpense))
            setOnClickPendingIntent(R.id.add_bottom, open(AppRequest.NewExpense))
        }
    }

    private fun open(request: AppRequest): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java)
            .setAction(request.action)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun message(painter: Painter, title: Int, detail: Int, opens: AppRequest, locked: Boolean = false): Face {
        val words = context.getString(title)
        val more = context.getString(detail)
        painter.message(words, more, locked)
        return Face("$words. $more.", opens)
    }

    private fun closed(painter: Painter, shown: Shown): Face = if (shown == Shown.NotSetUp) {
        message(painter, R.string.widget_set_up, R.string.widget_tap_open, AppRequest.Home)
    } else {
        val title = if (painter.width >= 200) R.string.locked_title else R.string.widget_locked
        message(painter, title, R.string.widget_tap_open_qashy, AppRequest.Home, locked = true)
    }

    private fun budget(painter: Painter, current: Settings, id: Int, shown: Shown): Face {
        if (shown !is Shown.Ready) return closed(painter, shown)
        val figures = shown.content.budget
            ?: return message(painter, R.string.no_budget_short, R.string.widget_tap_add, AppRequest.Budget)
        val day = today()
        val standing = figures.standing(day, regionWeekStart())
        val words = BudgetWords(context.resources, standing, shown.content.currency, day)
        val add = painter.budget(current.widgetLook(id), standing, words, day)
        return Face(words.spoken, AppRequest.Home, add)
    }

    private fun subscriptions(painter: Painter, shown: Shown): Face {
        if (shown !is Shown.Ready) return closed(painter, shown)
        if (shown.content.subs.isEmpty()) {
            return message(painter, R.string.widget_no_subs, R.string.widget_tap_add, AppRequest.Subs)
        }
        return Face(painter.subscriptions(shown.content.subs, today()), AppRequest.Subs)
    }
}

/** A painter for a widget in [theme], dressed as [current] has it. */
internal fun painter(
    context: Context,
    current: Settings,
    theme: ThemeMode,
    width: Float,
    height: Float,
    density: Float,
    night: Boolean = false,
): Painter {
    val own = colorsFor(context, theme, current.accent)
    val glass = if (current.look.style != Style.Glass) {
        null
    } else {
        // Widgets have no lights of their own: the wallpaper is behind them.
        glassFor(own.isDark, current.look.clarity, current.look.bend, emptyList())
    }
    // Over a wallpaper the quieter words are drawn a little stronger.
    val colors = if (glass == null) own else own.copy(muted = lerp(own.muted, own.ink, 0.35f))
    return Painter(context.resources, colors, width, height, density, night, glass)
}

/** What was drawn: how to say it, what a tap opens and where the add button is. */
internal class Face(val spoken: String, val opens: AppRequest, val add: Add = Add.None)
