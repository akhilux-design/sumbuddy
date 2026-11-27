package com.expenses.app.ui.screens.stats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.expenses.app.data.category.Category
import com.expenses.app.di.AppContainer
import com.expenses.app.di.appViewModel
import com.expenses.app.ui.nav.ExpenseDetail
import com.expenses.app.ui.nav.Statistics
import com.expenses.app.ui.nav.StatisticsCategory
import com.expenses.app.ui.nav.isCurrent
import com.expenses.app.ui.nav.leave
import com.expenses.app.ui.nav.rememberNavigateOnce
import com.expenses.app.ui.screens.onboarding.CollectEffects
import com.expenses.app.ui.time.minuteTicks
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Registers Statistics and its one-category list (v0.3.3 group 08). Owned by the stats area. */
fun NavGraphBuilder.statsDestinations(navController: NavController) {
    composable<Statistics> { entry -> StatsRoute(navController, entry) }
    composable<StatisticsCategory> { entry -> StatsCategoryRoute(navController, entry) }
}

/** Where Statistics reads from in the running app. */
internal fun AppContainer.statsSources(): StatsSources = StatsSources(
    personal = expenses::observeAddedBetween,
    firstPersonalDay = expenses.observeFirstAddedDay(),
    accounts = accounts.observeAll(),
    splitLabels = groups.observeSplitLabels(),
    groups = groups.observeStatsGroups(),
    family = family.observeFamily(),
    familyRange = family::observeRange,
    firstFamilyDay = family.observeFirstDay(),
    group = groups::observeGroup,
    trackingStart = settings.settings.map { it.trackingStartAt }.distinctUntilChanged(),
    findGroupExpenseRow = { expenses.findByGroupExpense(it)?.id },
)

/** The current day in India, again at each midnight. */
private fun AppContainer.todays(): Flow<LocalDate> =
    minuteTicks(clock).map { it.atZone(clock.zone).toLocalDate() }.distinctUntilChanged()

/** Statistics with its ViewModel: a category row opens its list, Biggest rows open Expense detail. */
@Composable
private fun StatsRoute(navController: NavController, entry: NavBackStackEntry) {
    val viewModel = appViewModel { app ->
        val saved = createSavedStateHandle()
        val route = saved.toRoute<Statistics>()
        StatsViewModel(
            savedState = saved,
            openedScope = StatsScope.of(route.scope, route.groupId),
            openedMonth = route.month,
            sources = app.statsSources(),
            clock = app.clock,
            today = app.todays(),
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val once = rememberNavigateOnce()
    CollectEffects(viewModel.effect) { effect ->
        if (!navController.isCurrent(entry)) return@CollectEffects
        when (effect) {
            is StatsEffect.OpenExpense -> navController.navigate(ExpenseDetail(effect.expenseId)) { launchSingleTop = true }
        }
    }
    state?.let { shown ->
        StatsScreen(
            state = shown,
            onEvent = { event ->
                when (event) {
                    StatsEvent.Back -> navController.leave(entry)
                    is StatsEvent.CategoryTapped -> once {
                        navController.navigate(
                            StatisticsCategory(
                                scope = shown.scope.key,
                                groupId = shown.scope.groupId,
                                from = shown.range.from.toString(),
                                to = shown.range.to.toString(),
                                category = event.category.category.name,
                                customId = event.category.custom?.id,
                            ),
                        ) { launchSingleTop = true }
                    }
                    else -> viewModel.onEvent(event)
                }
            },
        )
    }
}

/** One category's list with its ViewModel. */
@Composable
private fun StatsCategoryRoute(navController: NavController, entry: NavBackStackEntry) {
    val viewModel = appViewModel { app ->
        val route = createSavedStateHandle().toRoute<StatisticsCategory>()
        StatsCategoryViewModel(
            scope = StatsScope.of(route.scope, route.groupId),
            from = LocalDate.parse(route.from),
            to = LocalDate.parse(route.to),
            category = Category.entries.firstOrNull { it.name == route.category } ?: Category.OTHER,
            customId = route.customId,
            custom = route.customId?.let(app.customCategories::observe) ?: flowOf(null),
            sources = app.statsSources(),
            clock = app.clock,
            today = app.todays(),
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    CollectEffects(viewModel.effect) { effect ->
        if (!navController.isCurrent(entry)) return@CollectEffects
        when (effect) {
            is StatsEffect.OpenExpense -> navController.navigate(ExpenseDetail(effect.expenseId)) { launchSingleTop = true }
        }
    }
    state?.let { shown ->
        StatsCategoryScreen(state = shown, onBack = { navController.leave(entry) }, onOpen = viewModel::open)
    }
}
