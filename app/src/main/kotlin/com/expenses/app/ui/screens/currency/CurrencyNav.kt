package com.expenses.app.ui.screens.currency

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.expenses.app.di.appViewModel
import com.expenses.app.ui.nav.AddCurrency
import com.expenses.app.ui.nav.Home
import com.expenses.app.ui.nav.isCurrent
import com.expenses.app.ui.nav.leave
import com.expenses.app.ui.screens.onboarding.CollectEffects
import com.expenses.app.ui.theme.LocalAppHaptics
import com.expenses.app.ui.time.minuteTicks
import com.expenses.app.ui.time.months
import com.expenses.app.ui.time.undoBarMillis

/**
 * Registers the currency screens (1.0.0 part G1, build/keep/v1.0.0/spec-G.md b3, b4): Add a currency ([AddCurrency],
 * G 188 to G 192), a push screen. "Add US dollars" plays `haptic/confirm`, closes it and every screen above Home (the
 * Currency sheet on You goes with You's saved screens) and opens Home.
 *
 * The Currency sheet on You opens it (S16) and stays open under it, so Back shows the sheet again; Home then starts at
 * its top in the currency just added ([BackToTopInANewCurrency]).
 */
fun NavGraphBuilder.currencyDestinations(navController: NavController) {
    composable<AddCurrency> { entry ->
        val viewModel = appViewModel { app ->
            AddCurrencyViewModel(
                currencies = app.currencies,
                savedState = createSavedStateHandle(),
                regionCurrency = CurrencyCatalog.regionCurrency(),
            )
        }
        val state by viewModel.state.collectAsStateWithLifecycle()
        val haptics = LocalAppHaptics.current
        CollectEffects(viewModel.effect) { effect ->
            when (effect) {
                is AddCurrencyEffect.Added -> if (navController.isCurrent(entry)) {
                    haptics.confirm()
                    navController.openHomeAfterAdding()
                }
            }
        }
        state?.let { shown ->
            AddCurrencyScreen(state = shown, onEvent = viewModel::onEvent, onBack = { navController.leave(entry) })
        }
    }
}

/**
 * The Currency sheet's ViewModel for the screen it is shown on (You, S16; kept with You's screen): this month from the
 * clock, and the removed line's time from Android's accessibility settings ([undoBarMillis]).
 */
@Composable
fun currencySheetViewModel(): CurrencyViewModel {
    val context = LocalContext.current.applicationContext
    return appViewModel { app ->
        CurrencyViewModel(
            currencies = app.currencies,
            month = minuteTicks(app.clock).months(app.clock),
            undoTimeout = { undoBarMillis(context) },
        )
    }
}

/**
 * Home after a currency was added (b4 step 3): every screen above Home is closed and not saved, so You comes back
 * without the sheet.
 */
private fun NavController.openHomeAfterAdding() {
    navigate(Home) {
        popUpTo<Home> { saveState = false }
        launchSingleTop = true
    }
}
