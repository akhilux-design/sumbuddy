package com.expenses.app.ui.screens.income

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.dialog
import androidx.navigation.toRoute
import com.expenses.app.data.income.MoneyInHints
import com.expenses.app.data.income.OwnAccount
import com.expenses.app.di.appViewModel
import com.expenses.app.ui.motion.AnimatedOverlay
import com.expenses.app.ui.nav.CountAsIncome
import com.expenses.app.ui.nav.INCOME_COUNTED_KEY
import com.expenses.app.ui.nav.leave
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.LocalAppHaptics
import com.expenses.app.ui.theme.LocalReducedMotion
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Registers the income screens (1.0.0 part I, build/keep/v1.0.0/spec-I.md b4): the Count as income sheet. Owned by the
 * income screens.
 *
 * The sheet is a dialog destination: it has a route, so money in's page and Home's question both open it, and the
 * screen that opened it stays drawn under it, as the design draws the sheet over the page (I 284) and over Home.
 */
fun NavGraphBuilder.incomeDestinations(navController: NavController) {
    dialog<CountAsIncome>(
        // The whole window, under the system bars, as the app's own dialogs: the sheet draws its scrim itself.
        dialogProperties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) { entry -> CountAsIncomeRoute(navController, entry) }
}

/**
 * The Count as income sheet with its ViewModel (I 284 to I 287, I 295), drawn over the screen that opened it.
 *
 * "Count as income" plays `haptic/confirm`, hands what it changed to the screen below under [INCOME_COUNTED_KEY] (which
 * shows "Counted as income" with Undo) and closes. Cancel, Back, a tap on the scrim and a drag down close it and write
 * nothing; so does money in that cannot be counted any more. The sheet leaves with its own motion, and the destination
 * goes once it has left.
 */
@Composable
private fun CountAsIncomeRoute(navController: NavController, entry: NavBackStackEntry) {
    val viewModel = appViewModel { app ->
        val savedState = createSavedStateHandle()
        val id = savedState.toRoute<CountAsIncome>().expenseId
        CountAsIncomeViewModel(
            expenseId = id,
            expenses = app.expenses,
            clock = app.clock,
            savedState = savedState,
            added = { app.settings.openCurrency.first().added },
            // The kept SMS is read again in memory, off the main thread; nothing of it is stored or logged.
            hintOf = { expense -> withContext(app.dispatchers.default) { MoneyInHints.of(expense, app.parser) } },
            payerOf = { expense -> withContext(app.dispatchers.default) { MoneyInHints.payer(expense, app.parser) } },
            firstName = { OwnAccount.firstNameOf(app.settings.settings.first().userName) },
            askedAt = { expenseId -> app.settings.incomeAsks.first().firstOrNull { it.expenseId == expenseId }?.arrivedAt },
            forgetAsk = app.settings::removeIncomeAsk,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    val reduced = LocalReducedMotion.current
    var closing by rememberSaveable { mutableStateOf(false) }
    var drawn by remember { mutableStateOf(false) }
    val isClosing by rememberUpdatedState(closing)
    ClearWindowDim()
    LaunchedEffect(state) {
        when (val now = state) {
            is CountAsIncomeUiState.Counted -> {
                // The person's action is done (`haptic/confirm`); the screen below shows its bar as the sheet leaves.
                haptics.confirm()
                navController.previousBackStackEntry?.savedStateHandle?.set(INCOME_COUNTED_KEY, now.token)
                closing = true
            }
            CountAsIncomeUiState.Closed -> closing = true
            CountAsIncomeUiState.Loading, is CountAsIncomeUiState.Shown -> Unit
        }
    }
    // A sheet that never showed, or one with Remove animations on, has nothing to play: the destination goes at once.
    LaunchedEffect(closing) { if (closing && (!drawn || reduced)) navController.leave(entry) }
    BackHandler(enabled = !closing) { closing = true }
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedOverlay((state as? CountAsIncomeUiState.Shown).takeIf { !closing }) { shown ->
            // The overlay keeps its last content while it leaves; when that is gone, so is the destination.
            DisposableEffect(Unit) {
                drawn = true
                onDispose { if (isClosing) navController.leave(entry) }
            }
            CountAsIncomeSheet(
                state = shown,
                onEvent = { event ->
                    when (event) {
                        CountAsIncomeEvent.Cancel -> closing = true
                        else -> viewModel.onEvent(event)
                    }
                },
                overlay = this,
            )
        }
    }
}

/**
 * The dialog window's own dim is replaced by the sheet's scrim, and its bar icons follow the theme, as the app's own
 * dialogs do ([com.expenses.app.ui.components.DialogCard]).
 */
@Composable
private fun ClearWindowDim() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    val lightBars = !AppTheme.colors.isDark
    SideEffect {
        window?.let { dialogWindow ->
            dialogWindow.setDimAmount(0f)
            WindowCompat.getInsetsController(dialogWindow, dialogWindow.decorView).apply {
                isAppearanceLightStatusBars = lightBars
                isAppearanceLightNavigationBars = lightBars
            }
        }
    }
}
