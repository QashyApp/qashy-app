package com.qashyapp.qashy.shell

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.navigation3.ui.NavDisplay
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.qashyapp.qashy.AppContainer
import com.qashyapp.qashy.AppRequest
import com.qashyapp.qashy.Drafts
import com.qashyapp.qashy.R
import com.qashyapp.qashy.backup.BackupViewModel
import com.qashyapp.qashy.budget.BudgetScreen
import com.qashyapp.qashy.budget.BudgetViewModel
import com.qashyapp.qashy.category.CategoriesScreen
import com.qashyapp.qashy.category.CategoriesViewModel
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.BarStyle
import com.qashyapp.qashy.data.Look
import com.qashyapp.qashy.data.PlusPlace
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.StartTab
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.home.AllExpensesScreen
import com.qashyapp.qashy.home.ExpenseEditor
import com.qashyapp.qashy.home.HomeScreen
import com.qashyapp.qashy.home.HomeViewModel
import com.qashyapp.qashy.lock.Biometrics
import com.qashyapp.qashy.settings.AppearanceScreen
import com.qashyapp.qashy.settings.LooksViewModel
import com.qashyapp.qashy.settings.SecurityViewModel
import com.qashyapp.qashy.settings.SettingsScreen
import com.qashyapp.qashy.subs.SubEditor
import com.qashyapp.qashy.subs.SubsScreen
import com.qashyapp.qashy.subs.SubsViewModel
import com.qashyapp.qashy.sync.SyncViewModel
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.ambient
import com.qashyapp.qashy.ui.CoveredBySheet
import com.qashyapp.qashy.ui.Floating
import com.qashyapp.qashy.ui.Icons
import com.qashyapp.qashy.ui.LocalFloating
import com.qashyapp.qashy.ui.LocalSheetHost
import com.qashyapp.qashy.ui.NoticeBar
import com.qashyapp.qashy.ui.SheetHost
import com.qashyapp.qashy.ui.centered
import com.qashyapp.qashy.ui.millisUntilTomorrow
import java.time.YearMonth
import java.time.ZonedDateTime
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

@Serializable
internal enum class Tab(val label: Int, val icon: ImageVector) {
    Home(R.string.tab_home, Icons.home),
    Budget(R.string.tab_budget, Icons.budget),
    Subs(R.string.tab_subs, Icons.subs),
    Settings(R.string.tab_settings, Icons.settings),
}

private val StartTab.tab
    get() = when (this) {
        StartTab.Home -> Tab.Home
        StartTab.Budget -> Tab.Budget
        StartTab.Subs -> Tab.Subs
    }

/** A tab, or a screen opened from one. */
@Serializable
private sealed interface Route : NavKey {
    @Serializable
    data class Of(val tab: Tab) : Route

    @Serializable
    data object Categories : Route

    @Serializable
    data object Appearance : Route

    /** A month's expenses, as 2026-12, or those of one [category] in it. With no month, a search of them all. */
    @Serializable
    data class Expenses(val month: String?, val category: String? = null) : Route
}

/** The four tabs. Back from any of them returns to the one Qashy opens on. */
@Composable
fun MainShell(
    settings: Settings,
    onTheme: (ThemeMode) -> Unit,
    onAccent: (Accent, Int?) -> Unit,
    onBackground: (Int?) -> Unit,
    onLook: ((Look) -> Look) -> Unit,
    onStartTab: (StartTab) -> Unit,
    security: SecurityViewModel,
    biometrics: Biometrics,
    container: AppContainer,
    drafts: Drafts,
) {
    val backStack = rememberSerializable(serializer = NavBackStackSerializer(Route.serializer())) {
        NavBackStack<Route>(Route.Of(settings.startTab.tab))
    }
    // The tab Qashy opens on lies under the others, so it changes with the setting.
    LaunchedEffect(settings.startTab) {
        val start = Route.Of(settings.startTab.tab)
        if (backStack.first() == start) return@LaunchedEffect
        backStack[0] = start
        // Never the same screen twice.
        if (backStack.getOrNull(1) == start) backStack.removeAt(1)
    }
    // A new one when the home currency changes, as after erasing and setting up again.
    val home = viewModel(key = "home${settings.currency}") {
        HomeViewModel(
            container.ledger,
            container.rates,
            container.settings,
            container.locker.opened.map { it != null },
            settings.currency,
            drafts,
        )
    }
    val budgets = viewModel(key = "budget${settings.currency}") {
        BudgetViewModel(container.ledger, container.settings, container.locker.opened.map { it != null }, settings.currency, drafts)
    }
    val categories = viewModel { CategoriesViewModel(container.ledger) }
    val looks = viewModel { LooksViewModel(container.settings) }
    val backup = viewModel { BackupViewModel(container.backups, container.documents, container.gate.locks) }
    val sync = viewModel {
        SyncViewModel(container.sync, container.ledger, container.settings, container.locker.opened.map { it != null })
    }
    val passwordOn by container.locker.passwordOn.collectAsStateWithLifecycle()
    val subs = viewModel(key = "subs${settings.currency}") {
        SubsViewModel(
            container.ledger,
            container.rates,
            container.reminders,
            container.locker.opened.map { it != null },
            container.locker.passwordOn,
            settings.currency,
            drafts,
        )
    }
    // A view model kept from an earlier currency is reused when the currency comes back.
    SideEffect {
        home.useCurrency(settings.currency)
        budgets.useCurrency(settings.currency)
        subs.useCurrency(settings.currency)
    }

    val starters = listOf(
        stringResource(R.string.category_food) to "icon:restaurant",
        stringResource(R.string.category_transport) to "icon:directions_bus",
        stringResource(R.string.category_home) to "icon:home",
        stringResource(R.string.category_fun) to "icon:confirmation_number",
        stringResource(R.string.category_health) to "icon:favorite",
        stringResource(R.string.category_other) to "icon:more_horiz",
    )
    LaunchedEffect(home) {
        container.ledger.open(starters)
        // Finishes any delete that the app was closed in the middle of.
        container.ledger.clean()
        // What was waiting for its rate already, and then each that arrives from another phone.
        var waiting = 0
        container.ledger.pendingCount.collect {
            if (it > waiting) home.refreshRates()
            waiting = it
        }
    }

    // Open past midnight, every screen moves on to the new day together.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, home, budgets, subs) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(millisUntilTomorrow(ZonedDateTime.now()))
                home.resume()
                budgets.resume()
                subs.resume()
            }
        }
    }

    fun select(tab: Tab) {
        // Read the stack here, not a value from composition: the bar may keep an earlier copy of this function.
        if (tab != Tab.Home) home.arranging = false
        if (Route.Of(tab) == backStack.last()) return
        while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
        if (Route.Of(tab) != backStack.first()) backStack.add(Route.Of(tab))
    }

    // Only from a tab, so that a second tap during the fade cannot open a screen twice.
    fun open(route: Route) {
        if (backStack.last() is Route.Of) backStack.add(route)
    }

    val request by container.request.collectAsStateWithLifecycle()
    LaunchedEffect(request) {
        when (request) {
            AppRequest.Home -> select(Tab.Home)
            AppRequest.Budget -> select(Tab.Budget)
            AppRequest.Subs -> select(Tab.Subs)
            AppRequest.NewExpense -> {
                select(Tab.Home)
                home.arranging = false
                // What is already being typed stays.
                if (home.draft == null) home.add()
            }
            null -> return@LaunchedEffect
        }
        container.request.value = null
    }

    val rise: AnimatedContentTransitionScope<*>.() -> ContentTransform = {
        (fadeIn(tween(220)) + slideInVertically(tween(300)) { it / 50 }) togetherWith fadeOut(tween(90))
    }

    val look = settings.look
    val pill = look.bar == BarStyle.Pill
    // Under glass the screens run on under the bar, dock or pill, so that there is something behind it.
    val glass = Qashy.glass
    val drawn = rememberLayerBackdrop()
    val behind = drawn.takeIf { glass != null }
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val window = LocalWindowInfo.current.containerSize.width
    val fit = fitBar(look, with(LocalDensity.current) { window.toDp() })
    val top = backStack.lastOrNull()
    // The last tab stays lit while the bar slides away from a screen above it.
    val tab = backStack.filterIsInstance<Route.Of>().last().tab
    // The bar is up on a tab, on a month's expenses, and under Appearance, where its choices show on it.
    val up = top is Route.Of || top is Route.Expenses || top == Route.Appearance
    val shown = animateFloatAsState(if (up) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow), label = "bar")
    val floating = animateFloatAsState(if (pill) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow), label = "float")
    val height = animateDpAsState(fit.height, spring(stiffness = Spring.StiffnessMediumLow), label = "height")
    // A docked bar takes its room from the screens. A pill floats over them.
    val barTop = if (pill) pillBottom(inset) + fit.height else fit.height + inset
    val corner = look.plusAt == PlusPlace.Corner
    // Only Home and Subs have a +, wherever it sits.
    val add = when {
        // While Home's blocks are moved about, the corner + steps off them.
        tab == Tab.Home -> Add(R.string.add_expense, home::add).takeUnless { corner && home.arranging }
        tab == Tab.Subs -> Add(R.string.add_sub, subs::add)
        // And the bar's + stays under Appearance, so that its place can be seen as it is chosen.
        top == Route.Appearance && !corner -> Add(R.string.add_expense, home::add)
        else -> null
    }

    // The sheets the + opens live in this window, over the screens and the bar.
    val sheets = remember { SheetHost() }
    Box(Modifier.fillMaxSize()) {
        CoveredBySheet(sheets) {
            // Glass looks through this, so none of it may be in here.
            val screens = if (glass == null) {
                Modifier.fillMaxSize()
            } else {
                Modifier.fillMaxSize().layerBackdrop(drawn).ambient(Qashy.colors.background, glass)
            }
            Box(screens) {
                CompositionLocalProvider(LocalFloating provides Floating(bar = if (pill || glass != null) barTop else 0.dp, plus = corner)) {
                    NavDisplay(
                        backStack = backStack,
                        modifier = Modifier.centered().layout { measurable, constraints ->
                            val dock = if (glass != null) 0f else (height.value + inset).toPx() * (1f - floating.value) * shown.value
                            val cut = dock.roundToInt().coerceAtLeast(0)
                            val screen = measurable.measure(constraints.offset(vertical = -cut))
                            layout(screen.width, constraints.maxHeight) { screen.place(0, 0) }
                        },
                        onBack = { backStack.removeLastOrNull() },
                        transitionSpec = rise,
                        popTransitionSpec = rise,
                        predictivePopTransitionSpec = { rise() },
                        entryProvider = entryProvider {
                            entry<Route.Of> { route ->
                                when (route.tab) {
                                    Tab.Home -> HomeScreen(
                                        home,
                                        categories,
                                        budgets,
                                        subs,
                                        settings.budgetLook,
                                        settings.look.expenses,
                                        settings.look.home,
                                        onLayout = { layout -> onLook { it.copy(home = layout) } },
                                        onSeeAll = { month, category -> open(Route.Expenses(month.toString(), category)) },
                                        onSearch = { open(Route.Expenses(null)) },
                                    ) {
                                        container.addFirstExpense.also { container.addFirstExpense = false }
                                    }
                                    Tab.Budget -> BudgetScreen(budgets, categories, settings.budgetLook, settings.look.budgets)
                                    Tab.Subs -> SubsScreen(subs, settings.look.subs)
                                    Tab.Settings -> SettingsScreen(
                                        settings,
                                        security,
                                        biometrics,
                                        categories,
                                        budgets,
                                        backup,
                                        sync,
                                        passwordOn,
                                        onStartTab = onStartTab,
                                        onCategories = { open(Route.Categories) },
                                        onAppearance = { open(Route.Appearance) },
                                    )
                                }
                            }
                            entry<Route.Categories> { CategoriesScreen(categories) { backStack.remove(Route.Categories) } }
                            entry<Route.Appearance> {
                                AppearanceScreen(
                                    settings,
                                    looks,
                                    onTheme,
                                    onAccent,
                                    onBackground,
                                    budgets::setLook,
                                    onLook,
                                    onArrange = {
                                        select(Tab.Home)
                                        home.arranging = true
                                    },
                                ) { backStack.remove(Route.Appearance) }
                            }
                            entry<Route.Expenses> { route ->
                                AllExpensesScreen(home, route.month?.let(YearMonth::parse), route.category, settings.look.expenses) {
                                    backStack.remove(route)
                                }
                            }
                        },
                    )
                }
            }

            // Whatever just happened is said here. Only the newest: an older one runs out unseen rather
            // than coming back under a finger.
            val newest = listOf(home.notices, budgets.notices, subs.notices, backup.notices, categories.notices, looks.notices)
                .maxBy { it.stamp }
            val besidePlus = up && corner && add != null
            // A keyboard that stays up, as on a search, would otherwise cover the Undo.
            val keyboard = WindowInsets.ime
            val rest = glide((if (up) barTop else inset) + if (besidePlus) 24.dp else 16.dp)
            NoticeBar(
                newest,
                Modifier
                    .align(Alignment.BottomCenter)
                    .centered()
                    .offset {
                        val lift = keyboard.getBottom(this) + 16.dp.roundToPx() - rest.roundToPx()
                        IntOffset(0, -lift.coerceAtLeast(0))
                    }
                    .padding(start = 16.dp, end = glide(if (besidePlus) 100.dp else 16.dp), bottom = rest),
                behind,
            )

            val there by remember { derivedStateOf { shown.value > 0f } }
            if (there) {
                val grow = if (glass != null) sheets::growFrom else null
                Floats(look, tab, fit, height.value, floating.value, inset, add, { shown.value }, ::select, behind, grow)
            }
        }

        // What is half typed waits on its own tab while another is opened from outside.
        CompositionLocalProvider(LocalSheetHost provides sheets) {
            val draftedOn = remember(home.draft) { tab }
            if (home.draft == null || draftedOn == tab) ExpenseEditor(home, categories, container.rates)
            // Read ahead of the subscription sheet, so that it opens with its category in sight.
            val all by categories.categories.collectAsStateWithLifecycle(emptyList())
            val subOn = remember(subs.draft) { tab }
            if (subs.draft == null || subOn == tab) SubEditor(subs, categories, all, container.rates, settings.lockedReminders)
        }
    }
}
