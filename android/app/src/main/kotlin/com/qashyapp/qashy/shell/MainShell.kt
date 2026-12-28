package com.qashyapp.qashy.shell

import com.qashyapp.qashy.data.Look
import com.qashyapp.qashy.settings.AppearanceScreen
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.centered
import android.os.Build
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.navigation3.ui.NavDisplay
import com.qashyapp.qashy.AppContainer
import com.qashyapp.qashy.AppRequest
import com.qashyapp.qashy.backup.BackupViewModel
import com.qashyapp.qashy.R
import com.qashyapp.qashy.budget.BudgetScreen
import com.qashyapp.qashy.budget.BudgetViewModel
import com.qashyapp.qashy.category.CategoriesScreen
import com.qashyapp.qashy.category.CategoriesViewModel
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.home.HomeScreen
import com.qashyapp.qashy.home.HomeViewModel
import com.qashyapp.qashy.lock.Biometrics
import com.qashyapp.qashy.settings.SecurityViewModel
import com.qashyapp.qashy.settings.SettingsScreen
import com.qashyapp.qashy.subs.SubsScreen
import com.qashyapp.qashy.subs.SubsViewModel
import com.qashyapp.qashy.sync.SYNC_ANDROID
import com.qashyapp.qashy.sync.SyncViewModel
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.ui.Icons
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

@Serializable
private enum class Tab(val label: Int, val icon: ImageVector) {
    Home(R.string.tab_home, Icons.home),
    Budget(R.string.tab_budget, Icons.budget),
    Subs(R.string.tab_subs, Icons.subs),
    Settings(R.string.tab_settings, Icons.settings),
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
}

/** The four tabs. Back from any of them returns to Home. */
@Composable
fun MainShell(
    settings: Settings,
    onTheme: (ThemeMode) -> Unit,
    onAccent: (Accent) -> Unit,
    onLook: ((Look) -> Look) -> Unit,
    security: SecurityViewModel,
    biometrics: Biometrics,
    container: AppContainer,
) {
    val backStack = rememberSerializable(serializer = NavBackStackSerializer(Route.serializer())) {
        NavBackStack<Route>(Route.Of(Tab.Home))
    }
    // A new one when the home currency changes, as after erasing and setting up again.
    val home = viewModel(key = "home${settings.currency}") {
        HomeViewModel(
            container.ledger,
            container.rates,
            container.settings,
            container.locker.opened.map { it != null },
            settings.currency,
        )
    }
    val budgets = viewModel(key = "budget${settings.currency}") {
        BudgetViewModel(container.ledger, container.settings, container.locker.opened.map { it != null }, settings.currency)
    }
    val categories = viewModel { CategoriesViewModel(container.ledger) }
    val backup = viewModel { BackupViewModel(container.backups, container.documents, container.gate.locks) }
    val sync = if (Build.VERSION.SDK_INT >= SYNC_ANDROID) {
        viewModel {
            SyncViewModel(container.sync, container.ledger, container.settings, container.locker.opened.map { it != null })
        }
    } else {
        null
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
        )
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
        home.refreshRates()
    }

    fun select(tab: Tab) {
        // Read the stack here, not a value from composition: the bar may keep an earlier copy of this function.
        if (Route.Of(tab) == backStack.last()) return
        while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
        if (tab != Tab.Home) backStack.add(Route.Of(tab))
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

    Column(Modifier.fillMaxSize()) {
        NavDisplay(
            backStack = backStack,
            modifier = Modifier.weight(1f).centered(),
            onBack = { backStack.removeLastOrNull() },
            transitionSpec = rise,
            popTransitionSpec = rise,
            predictivePopTransitionSpec = { rise() },
            entryProvider = entryProvider {
                entry<Route.Of> { route ->
                    when (route.tab) {
                        Tab.Home -> HomeScreen(home, categories, container.rates, budgets, subs, settings.budgetLook) {
                            container.addFirstExpense.also { container.addFirstExpense = false }
                        }
                        Tab.Budget -> BudgetScreen(budgets, categories, settings.budgetLook)
                        Tab.Subs -> SubsScreen(subs, categories, container.rates, settings.lockedReminders)
                        Tab.Settings -> SettingsScreen(
                            settings,
                            security,
                            biometrics,
                            categories,
                            budgets,
                            backup,
                            sync,
                            passwordOn,
                            onCategories = { open(Route.Categories) },
                            onAppearance = { open(Route.Appearance) },
                        )
                    }
                }
                entry<Route.Categories> { CategoriesScreen(categories) { backStack.remove(Route.Categories) } }
                entry<Route.Appearance> {
                    AppearanceScreen(settings, onTheme, onAccent, budgets::setLook, onLook) { backStack.remove(Route.Appearance) }
                }
            },
        )
        // The last tab stays lit while the bar slides away from a screen above it.
        val top = backStack.lastOrNull()
        AnimatedVisibility(
            visible = top is Route.Of,
            // The bar slides away below the screen, whole. Held by its bottom it would be sliced.
            enter = expandVertically(expandFrom = Alignment.Top),
            exit = shrinkVertically(shrinkTowards = Alignment.Top),
        ) {
            NavBar(backStack.filterIsInstance<Route.Of>().last().tab, ::select)
        }
    }
}

/** The bottom bar, with a pill that springs to the selected tab. */
@Composable
private fun NavBar(selected: Tab, onSelect: (Tab) -> Unit) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .background(Qashy.colors.nav)
            .navigationBarsPadding()
            .height(84.dp)
            .centered(),
    ) {
        val slot = maxWidth / Tab.entries.size
        val pill by animateDpAsState(
            slot * selected.ordinal + (slot - 64.dp) / 2,
            // Bouncier than this and a jump across the bar carries the pill past the screen's edge.
            spring(dampingRatio = 0.75f, stiffness = 500f),
            label = "pill",
        )
        Box(
            Modifier
                .offset { IntOffset(pill.roundToPx(), 12.dp.roundToPx()) }
                .size(width = 64.dp, height = 34.dp)
                .background(Qashy.colors.pill, rounded(17.dp)),
        )
        Row(Modifier.selectableGroup()) {
            Tab.entries.forEach { tab ->
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(tab == selected, role = Role.Tab) { onSelect(tab) }
                        .padding(top = 17.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(tab.icon, contentDescription = null, tint = Qashy.colors.ink)
                    Text(
                        stringResource(tab.label),
                        color = Qashy.colors.ink,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (tab == selected) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}
