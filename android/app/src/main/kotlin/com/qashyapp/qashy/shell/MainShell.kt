package com.qashyapp.qashy.shell

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.navigation3.ui.NavDisplay
import com.qashyapp.qashy.R
import com.qashyapp.qashy.budget.BudgetScreen
import com.qashyapp.qashy.data.Accent
import com.qashyapp.qashy.data.Settings
import com.qashyapp.qashy.data.ThemeMode
import com.qashyapp.qashy.lock.Biometrics
import com.qashyapp.qashy.home.HomeScreen
import com.qashyapp.qashy.settings.SecurityViewModel
import com.qashyapp.qashy.settings.SettingsScreen
import com.qashyapp.qashy.subs.SubsScreen
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.ui.Icons
import kotlinx.serialization.Serializable

@Serializable
private enum class Tab(val label: Int, val icon: ImageVector) : NavKey {
    Home(R.string.tab_home, Icons.home),
    Budget(R.string.tab_budget, Icons.budget),
    Subs(R.string.tab_subs, Icons.subs),
    Settings(R.string.tab_settings, Icons.settings),
}

/** The four tabs. Back from any of them returns to Home. */
@Composable
fun MainShell(
    settings: Settings,
    onTheme: (ThemeMode) -> Unit,
    onAccent: (Accent) -> Unit,
    security: SecurityViewModel,
    biometrics: Biometrics,
) {
    val backStack = rememberSerializable(serializer = NavBackStackSerializer(Tab.serializer())) {
        NavBackStack(Tab.Home)
    }

    fun select(tab: Tab) {
        // Read the stack here, not a value from composition: the bar may keep an earlier copy of this function.
        if (tab == backStack.last()) return
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
        if (tab != Tab.Home) backStack.add(tab)
    }

    val rise: AnimatedContentTransitionScope<*>.() -> ContentTransform = {
        (fadeIn(tween(220)) + slideInVertically(tween(300)) { it / 50 }) togetherWith fadeOut(tween(90))
    }

    Column(Modifier.fillMaxSize()) {
        NavDisplay(
            backStack = backStack,
            modifier = Modifier.weight(1f),
            onBack = { backStack.removeLastOrNull() },
            transitionSpec = rise,
            popTransitionSpec = rise,
            predictivePopTransitionSpec = { rise() },
            entryProvider = entryProvider {
                entry<Tab> { tab ->
                    when (tab) {
                        Tab.Home -> HomeScreen()
                        Tab.Budget -> BudgetScreen()
                        Tab.Subs -> SubsScreen()
                        Tab.Settings -> SettingsScreen(settings, onTheme, onAccent, security, biometrics)
                    }
                }
            },
        )
        NavBar(backStack.last(), ::select)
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
            .height(84.dp),
    ) {
        val slot = maxWidth / Tab.entries.size
        val pill by animateDpAsState(
            slot * selected.ordinal + (slot - 64.dp) / 2,
            spring(dampingRatio = 0.6f, stiffness = 500f),
            label = "pill",
        )
        Box(
            Modifier
                .offset { IntOffset(pill.roundToPx(), 12.dp.roundToPx()) }
                .size(width = 64.dp, height = 34.dp)
                .background(Qashy.colors.pill, RoundedCornerShape(17.dp)),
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
