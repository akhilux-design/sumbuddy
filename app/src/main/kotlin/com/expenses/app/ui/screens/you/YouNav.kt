package com.expenses.app.ui.screens.you

import androidx.compose.foundation.layout.PaddingValues
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.expenses.app.di.appViewModel
import com.expenses.app.lend.LoanDirection
import com.expenses.app.notify.NotificationAccess
import com.expenses.app.notify.PaymentApps
import com.expenses.app.quickadd.QuickAdd
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.nav.AccountsAndCards
import com.expenses.app.ui.nav.AddCurrency
import com.expenses.app.ui.nav.AppUpdate
import com.expenses.app.ui.nav.Categories
import com.expenses.app.ui.nav.ExpenseDetail
import com.expenses.app.ui.nav.FamilySettings
import com.expenses.app.ui.nav.ImportSplitwise
import com.expenses.app.ui.nav.Lent
import com.expenses.app.ui.nav.SetUpFamily
import com.expenses.app.ui.nav.SignIn
import com.expenses.app.ui.nav.TrackingStartDate
import com.expenses.app.ui.nav.TurnOnSmsRestricted
import com.expenses.app.ui.nav.TurnOnSmsTracking
import com.expenses.app.ui.nav.WhatWeHaveRead
import com.expenses.app.ui.nav.You
import com.expenses.app.ui.nav.YouAccount
import com.expenses.app.ui.nav.isCurrent
import com.expenses.app.ui.nav.leave
import com.expenses.app.ui.nav.openSourceCode
import com.expenses.app.ui.nav.mainTab
import com.expenses.app.ui.nav.rememberNavigateOnce
import com.expenses.app.ui.screens.currency.CurrencySheetEffect
import com.expenses.app.ui.screens.currency.CurrencySheetEvent
import com.expenses.app.ui.screens.currency.CurrencyViewModel
import com.expenses.app.ui.screens.currency.currencySheetViewModel
import com.expenses.app.ui.screens.onboarding.CollectEffects
import com.expenses.app.ui.screens.onboarding.hasSmsAccess
import com.expenses.app.ui.screens.payment.SystemDatePicker
import com.expenses.app.ui.screens.paynotif.observePayNotifStatus
import com.expenses.app.ui.screens.paynotif.payNotifRoute
import com.expenses.app.ui.screens.signin.ActionProblemHaptic
import com.expenses.app.ui.theme.LocalAppHaptics
import kotlinx.coroutines.flow.map

/**
 * Registers the You tab, Accounts and cards, What we've read, Tracking start date, Account, and turning SMS tracking
 * on (the Privacy promise and One more step for SMS). Owned by the you feature (the you-and-join area of
 * docs/groups-build-plan.md).
 */
fun NavGraphBuilder.youDestinations(navController: NavController) {
    mainTab<You>(MainTab.You, navController) { padding ->
        val once = rememberNavigateOnce()
        YouRoute(
            contentPadding = padding,
            onOpenAccounts = { once { navController.navigate(AccountsAndCards) { launchSingleTop = true } } },
            onOpenWhatWeRead = { once { navController.navigate(WhatWeHaveRead) { launchSingleTop = true } } },
            onOpenTrackingStart = { once { navController.navigate(TrackingStartDate) { launchSingleTop = true } } },
            onTurnOnTracking = { once { navController.navigate(TurnOnSmsTracking) { launchSingleTop = true } } },
            onOpenAccount = { once { navController.navigate(YouAccount) { launchSingleTop = true } } },
            onSignIn = { once { navController.navigate(SignIn()) { launchSingleTop = true } } },
            onOpenImport = { once { navController.navigate(ImportSplitwise) { launchSingleTop = true } } },
            onOpenCategories = { once { navController.navigate(Categories) { launchSingleTop = true } } },
            // 1.0.0 part E3 (S13b, spec-E.md b12): on the side the row names, Borrowed when only borrowed money is out.
            onOpenLent = { side -> once { navController.navigate(Lent(side)) { launchSingleTop = true } } },
            onOpenAppUpdate = { once { navController.navigate(AppUpdate()) { launchSingleTop = true } } },
            onOpenFamily = { hasFamily ->
                once { navController.navigate(if (hasFamily) FamilySettings() else SetUpFamily) { launchSingleTop = true } }
            },
            // 1.0.0 part A (S8): the settings while Android's access is given (A 05), else the intro (A 02, A 09).
            onOpenPaymentNotifications = { hasAccess ->
                once { navController.navigate(payNotifRoute(hasAccess)) { launchSingleTop = true } }
            },
            // 1.0.0 part G (S16, spec-G.md (d)): over You, which keeps the Currency sheet open under it.
            onOpenAddCurrency = { once { navController.navigate(AddCurrency) { launchSingleTop = true } } },
        )
    }
    composable<TurnOnSmsTracking> { entry ->
        TurnOnSmsTrackingRoute(
            onDone = { navController.leave(entry) },
            // Android's answer arrives before this screen is resumed again, so this is not rememberNavigateOnce.
            onRestricted = {
                if (navController.isCurrent(entry)) {
                    navController.navigate(TurnOnSmsRestricted) { launchSingleTop = true }
                }
            },
        )
    }
    composable<TurnOnSmsRestricted> { entry ->
        TurnOnSmsRestrictedRoute(
            onBack = { navController.leave(entry) },
            onDone = {
                if (navController.isCurrent(entry)) navController.popBackStack<TurnOnSmsTracking>(inclusive = true)
            },
        )
    }
    composable<AccountsAndCards> { entry ->
        val viewModel = appViewModel { app -> AccountsViewModel(app.accounts) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        state?.let { shown ->
            AccountsScreen(
                state = shown,
                onEvent = { event ->
                    if (event == AccountsEvent.Back) navController.leave(entry) else viewModel.onEvent(event)
                },
            )
        }
    }
    composable<WhatWeHaveRead> { entry ->
        val once = rememberNavigateOnce()
        val context = LocalContext.current
        val viewModel = appViewModel { app ->
            WhatWeReadViewModel(
                app.expenses, app.readSms, app.clock,
                // 1.0.0 part A (S8): PAYMENT NOTIFICATIONS (A 18).
                notificationCounts = app.readNotifications.observeCounts(),
                paymentNotificationsOn = app.settings.settings.map { it.paymentNotificationsOn },
            )
        }
        val state by viewModel.state.collectAsStateWithLifecycle()
        state?.let { shown ->
            WhatWeReadScreen(
                state = shown,
                onEvent = { event ->
                    when (event) {
                        WhatWeReadEvent.Back -> navController.leave(entry)
                        WhatWeReadEvent.OpenSourceCode -> openSourceCode(context)
                        is WhatWeReadEvent.OpenPayment -> once {
                            navController.navigate(ExpenseDetail(event.expenseId)) { launchSingleTop = true }
                        }
                    }
                },
            )
        }
    }
    composable<TrackingStartDate> { entry ->
        TrackingStartRoute(onBack = { navController.leave(entry) })
    }
    composable<YouAccount> { entry -> YouAccountRoute(navController, entry) }
}

/**
 * The You tab with its ViewModel. Switching SMS tracking on opens the Privacy promise, which asks for SMS access
 * right after it; when access is already allowed, tracking turns on at once. Signed in, the name opens Account;
 * signed out, "Sign in with Google" opens Sign in, which comes back here. The Quick add sheet's "Add tile to Quick
 * Settings" asks Android to add the tile (design/spec/README.md B 32) and shows its answer (B 36 or B 38).
 *
 * @param contentPadding the space to keep clear of the status bar and the bottom navigation.
 * @param onOpenAccounts opens Accounts and cards.
 * @param onOpenWhatWeRead opens What we've read.
 * @param onOpenTrackingStart opens Tracking start date.
 * @param onTurnOnTracking opens the Privacy promise before Android's SMS dialog.
 * @param onOpenAccount opens Account.
 * @param onSignIn opens Sign in.
 * @param onOpenImport opens Import from Splitwise, which asks to sign in first when needed.
 * @param onOpenCategories opens Categories.
 * @param onOpenLent opens Lent and borrowed on the side given (design/spec/screens/04-you 24; 1.0.0 part E3, E 148).
 * @param onOpenAppUpdate opens App update.
 * @param onOpenFamily opens Family settings when there is a family (true), else Set up Family; both ask to sign in
 * first when needed ("Share a family month").
 * @param onOpenPaymentNotifications opens Payment notifications: its settings when Android gives access (true), else its
 * intro (1.0.0 part A).
 * @param onOpenAddCurrency opens Add a currency (1.0.0 part G, G 188), with the Currency sheet kept open under it.
 *
 * 1.0.0 part G (S16): the Currency row opens the Currency sheet over You ([CurrencyViewModel], G 182 to G 187). A tap
 * on a currency opens it, closes the sheet and stays on You (spec-G.md b5); every screen that reads the open currency
 * follows it. Remove and the delete dialog work in the sheet; "Add a currency" opens its screen.
 */
@Composable
private fun YouRoute(
    contentPadding: PaddingValues,
    onOpenAccounts: () -> Unit,
    onOpenWhatWeRead: () -> Unit,
    onOpenTrackingStart: () -> Unit,
    onTurnOnTracking: () -> Unit,
    onOpenAccount: () -> Unit,
    onSignIn: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenLent: (side: LoanDirection) -> Unit,
    onOpenAppUpdate: () -> Unit,
    onOpenFamily: (hasFamily: Boolean) -> Unit,
    onOpenPaymentNotifications: (hasAccess: Boolean) -> Unit,
    onOpenAddCurrency: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val viewModel = appViewModel { app ->
        YouViewModel(
            app.settings, app.accounts, app.readSms, app.clock, app.auth.state, app.family.observeFamily(),
            customCategories = app.customCategories.observeAll(),
            update = app.appUpdates.overview,
            // 1.0.0 part E3 (S13b): both sides for MORE's "Lent and borrowed" (spec-E.md b12, E 148).
            lendSummary = app.loans::observeLendSummary,
            // 1.0.0 part A (S8): TRACKING's Payment notifications row follows the feature, Android's access and the
            // apps found.
            paymentNotifications = { checks ->
                observePayNotifStatus(
                    settings = app.settings.settings,
                    checks = checks,
                    hasAccess = { NotificationAccess.hasAccess(appContext) },
                    foundApps = { PaymentApps.found(appContext.packageManager) },
                )
            },
            // 1.0.0 part G (W8 review): the Currency sheet stays open under Add a currency, also after Android ends the app.
            savedState = createSavedStateHandle(),
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    // 1.0.0 part G: the Currency sheet's own ViewModel; it reads what the currencies hold only while the sheet is open.
    val currencySheetModel = currencySheetViewModel()
    CollectEffects(currencySheetModel.effect) { effect ->
        when (effect) {
            // A currency was chosen (b5): the sheet closes and You stays; its lines go with it.
            CurrencySheetEffect.Close -> {
                currencySheetModel.onEvent(CurrencySheetEvent.Close)
                viewModel.onEvent(YouEvent.CloseCurrency)
            }
        }
    }
    // Back in front: payment notifications' access and apps are read again (part A).
    LifecycleResumeEffect(viewModel) {
        viewModel.onResumed()
        onPauseOrDispose {}
    }
    state?.let { shown ->
        val currencySheet = if (shown.currencySheetOpen) {
            currencySheetModel.state.collectAsStateWithLifecycle().value
        } else {
            null
        }
        YouScreen(
            state = shown,
            contentPadding = contentPadding,
            currencySheet = currencySheet,
            onCurrencySheetEvent = { event ->
                when (event) {
                    CurrencySheetEvent.AddCurrency -> onOpenAddCurrency()
                    CurrencySheetEvent.Close -> {
                        currencySheetModel.onEvent(event)
                        viewModel.onEvent(YouEvent.CloseCurrency)
                    }
                    is CurrencySheetEvent.Choose, is CurrencySheetEvent.Remove, is CurrencySheetEvent.Undo,
                    is CurrencySheetEvent.ConfirmDelete, CurrencySheetEvent.CancelDelete,
                    -> currencySheetModel.onEvent(event)
                }
            },
            onEvent = { event ->
                when (event) {
                    YouEvent.OpenAccountsAndCards -> onOpenAccounts()
                    YouEvent.OpenWhatWeRead -> onOpenWhatWeRead()
                    YouEvent.OpenTrackingStartDate -> onOpenTrackingStart()
                    YouEvent.OpenAccount -> onOpenAccount()
                    YouEvent.SignIn -> onSignIn()
                    YouEvent.OpenImport -> onOpenImport()
                    YouEvent.OpenCategories -> onOpenCategories()
                    is YouEvent.OpenLent -> onOpenLent(event.side)
                    YouEvent.OpenAppUpdate -> onOpenAppUpdate()
                    YouEvent.OpenFamily -> onOpenFamily(shown.family != YouFamily.None)
                    YouEvent.OpenSourceCode -> openSourceCode(context)
                    YouEvent.OpenPaymentNotifications -> onOpenPaymentNotifications(NotificationAccess.hasAccess(appContext))
                    is YouEvent.SetSmsTracking -> when {
                        !event.on -> viewModel.onEvent(event)
                        context.hasSmsAccess() -> viewModel.onSmsAccessGranted()
                        else -> onTurnOnTracking()
                    }
                    // Android's add-tile dialog (B 32), only while the app is in front; its answer goes to the sheet.
                    YouEvent.AddQuickTile -> if (QuickAdd.canRequestTile() && viewModel.startTileRequest()) {
                        QuickAdd.requestTile(context, viewModel::onTileAnswer)
                    }
                    is YouEvent.SetReminders, YouEvent.OpenTheme, is YouEvent.ChooseTheme, YouEvent.CloseTheme,
                    YouEvent.OpenQuickAdd, YouEvent.CloseQuickAdd, YouEvent.OpenCurrency, YouEvent.CloseCurrency,
                    -> viewModel.onEvent(event)
                }
            },
        )
    }
}

/**
 * Account with its ViewModel. Save, Sign out and Delete go back to You when they are done, with the confirm haptic;
 * a session the server ended opens Sign in, which comes back here.
 */
@Composable
private fun YouAccountRoute(navController: NavController, entry: NavBackStackEntry) {
    val viewModel = appViewModel { app ->
        YouAccountViewModel(app.auth, app.groups.observeUnsentCount(), app.network.online, createSavedStateHandle())
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    CollectEffects(viewModel.effect) { effect ->
        if (!navController.isCurrent(entry)) return@CollectEffects
        when (effect) {
            YouAccountEffect.Leave -> {
                // Save, Sign out or Delete is done (`haptic/confirm`).
                haptics.confirm()
                navController.leave(entry)
            }
            YouAccountEffect.SignIn -> navController.navigate(SignIn()) { launchSingleTop = true }
        }
    }
    val refusals by viewModel.refusals.collectAsStateWithLifecycle()
    ActionProblemHaptic(state.problem, state.problemCount)
    // While a save, sign-out or delete runs, Back waits for it: leaving would clear the ViewModel half way, and a
    // profile the server took would then not be kept on this phone (Account, Home's name).
    val mustFinish = state.busy
    BackHandler(enabled = mustFinish) {}
    YouAccountScreen(
        state = state,
        onEvent = { event ->
            if (event == YouAccountEvent.Back) {
                if (!mustFinish) navController.leave(entry)
            } else {
                viewModel.onEvent(event)
            }
        },
        refusals = refusals,
    )
}

/**
 * Tracking start date with its ViewModel. "Pick a date" opens the system date picker, which offers only days
 * before the current start and stays open across rotation; older messages are read by [WorkOlderPaymentsScanner].
 *
 * @param onBack leaves the screen.
 */
@Composable
private fun TrackingStartRoute(onBack: () -> Unit) {
    val context = LocalContext.current
    val viewModel = appViewModel { app ->
        TrackingStartViewModel(app.settings, WorkOlderPaymentsScanner(context), app.clock, createSavedStateHandle())
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    state?.let { shown ->
        TrackingStartScreen(
            state = shown,
            onEvent = { event -> if (event == TrackingStartEvent.Back) onBack() else viewModel.onEvent(event) },
        )
        if (shown.pickingDate) {
            SystemDatePicker(
                initial = shown.pickedDate ?: shown.latestPickable,
                latest = shown.latestPickable,
                onPicked = { viewModel.onEvent(TrackingStartEvent.DatePicked(it)) },
                onDismiss = { viewModel.onEvent(TrackingStartEvent.DatePickerClosed) },
            )
        }
    }
}
