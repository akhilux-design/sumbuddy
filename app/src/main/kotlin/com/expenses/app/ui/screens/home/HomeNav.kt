package com.expenses.app.ui.screens.home

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import com.expenses.app.BuildConfig
import com.expenses.app.data.model.Expense
import com.expenses.app.di.appViewModel
import com.expenses.app.notify.NotificationAccess
import com.expenses.app.notify.PaymentApps
import com.expenses.app.quickadd.QuickAdd
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.nav.AddToExpenses
import com.expenses.app.ui.nav.CardBillView
import com.expenses.app.ui.nav.CountAsIncome
import com.expenses.app.ui.nav.ExpenseDetail
import com.expenses.app.ui.nav.FamilyMonthView
import com.expenses.app.ui.nav.FamilySettings
import com.expenses.app.ui.nav.Home
import com.expenses.app.ui.nav.INCOME_COUNTED_KEY
import com.expenses.app.ui.nav.LendPayment
import com.expenses.app.ui.nav.Lent
import com.expenses.app.ui.nav.MonthView
import com.expenses.app.ui.nav.NeedsReview
import com.expenses.app.ui.nav.PayBack
import com.expenses.app.ui.nav.ReviewPayments
import com.expenses.app.ui.nav.SetUpFamily
import com.expenses.app.ui.nav.SplitPayment
import com.expenses.app.ui.nav.TurnOnSmsTracking
import com.expenses.app.ui.nav.mainTab
import com.expenses.app.ui.nav.openAdd
import com.expenses.app.ui.nav.openTab
import com.expenses.app.ui.nav.rememberNavigateOnce
import com.expenses.app.ui.screens.activity.ActivityItemId
import com.expenses.app.ui.screens.currency.BackToTopInANewCurrency
import com.expenses.app.ui.screens.onboarding.hasSmsAccess
import com.expenses.app.ui.screens.paynotif.observePayNotifStatus
import com.expenses.app.ui.screens.paynotif.payNotifRoute
import com.expenses.app.ui.theme.LocalAppHaptics
import com.expenses.app.ui.time.undoBarMillis
import kotlinx.coroutines.flow.map

/** Registers the Home tab. Owned by the home feature. */
fun NavGraphBuilder.homeDestinations(navController: NavController) {
    mainTab<Home>(MainTab.Home, navController) { padding ->
        HomeRoute(contentPadding = padding, navController = navController)
    }
}

/**
 * The Home tab with its ViewModel. Add on a detected payment opens Add to expenses for it; Split opens Split it (Sign
 * in first when signed out; Not now leaves the payment waiting). "Review all" opens Review payments when more than one
 * payment waits. "Owed to you" and "You owe" open the Groups tab. "Turn on" on the tip opens the Privacy promise,
 * which asks for SMS access right after it; when access is already allowed, tracking turns on at once. On the Family
 * side, "Set up Family" opens Set up Family, "Send link again" and "Invite partner" open Family settings, which shares
 * the link at once, and the spent card opens Month view (Family) when there is a family. Each navigation runs once,
 * however fast the person taps. "Payment ignored" offers Undo for about 6 seconds (longer with Android's "Time to take
 * action", no limit with TalkBack on) and goes when Home leaves the screen; Undo plays `haptic/confirm`. After an
 * update, "Updated to <version>" shows once with the notes this build ships ([ShippedWhatsNew]). The LENT AND BORROWED
 * card's rows open Lent and borrowed, the first on its Lent side and the second on its Borrowed side
 * (design/spec/screens/02-everyday 248; 1.0.0 part E3, E 146). The note about the banks' SMS for small payments opens as a sheet; its
 * first row asks Android to add the Quick add tile (design/spec/v1.0.0 B 32) on Android 13 and later. "Add one
 * by hand" opens the Add tab (1.0.0 part J, spec-J.md R37), a fresh form with Family chosen on the Family side
 * (build/keep/v1.0.0/spec-F.md b1). "Income" on "Is this income?" opens the Count as income sheet over Home, whose count
 * comes back for "Counted as income" and its Undo (1.0.0 part I, spec-I.md b3); the question's Tag and title open the
 * money in's page. The note's "Try payment notifications" opens Payment notifications (part A:
 * the settings with Android's access, else the intro).
 *
 * @param contentPadding the space to keep clear of the status bar and the bottom navigation.
 * @param navController moves to the screens Home opens.
 */
@Composable
private fun HomeRoute(contentPadding: PaddingValues, navController: NavController) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val viewModel = appViewModel { app ->
        HomeViewModel(
            app.expenses, app.settings, app.clock, app.groups, app.auth.state, app.network.online, app.family, app.homeView,
            cardBills = { today -> app.cardBillReader.observeHomeBills(today) },
            paidNotices = { today -> app.cardBillReader.observePaidNotices(today) },
            undoTimeout = { undoBarMillis(appContext) },
            whatsNew = {
                whatsNewToAnnounce(
                    notes = ShippedWhatsNew,
                    installedVersionCode = BuildConfig.VERSION_CODE,
                    updated = { appWasUpdated(appContext) },
                    claim = app.settings::claimWhatsNew,
                )
            },
            lendLabels = app.loans.observePaymentLabels(),
            // 1.0.0 part E3 (S13b): both sides for the LENT AND BORROWED card (spec-E.md b12, E 146).
            lendSummary = app.loans::observeLendSummary,
            // 1.0.0 part A (S8): the note's second row follows the feature, Android's access and the apps found.
            paymentNotifications = { checks ->
                observePayNotifStatus(
                    settings = app.settings.settings,
                    checks = checks,
                    hasAccess = { NotificationAccess.hasAccess(appContext) },
                    foundApps = { PaymentApps.found(appContext.packageManager) },
                ).map(PaymentNotificationsNote::of)
            },
            // 1.0.0 part E2 (S12): "Lent or paid back" and its hint on the payment card (E 112).
            borrowedOpen = app.loans::observeBorrowedOpen,
            // 1.0.0 part G5 (S17, G 199): the switched bar the links set.
            switchedByLink = app.switchedByLink,
        )
    }
    val haptics = LocalAppHaptics.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    // 1.0.0 part G (W8 review): the currency open now, never a value kept from before Home left.
    val openCurrency by viewModel.openCurrencyNow.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    // Another tab or screen opened, or the app went to the background: "Payment ignored" goes. Turning the phone
    // stops the screen too, but Home comes straight back, so the bar stays.
    LifecycleStartEffect(viewModel) {
        onStopOrDispose { if (activity?.isChangingConfigurations != true) viewModel.onHomeLeft() }
    }
    // 1.0.0 part I (I 262): the Count as income sheet opened from Home's question counted the money in: what it changed
    // comes back for the bar's Undo. The sheet hands it to the entry under it, which is this tab's (the NavHost gives it
    // as the owner of its content).
    val results = (LocalViewModelStoreOwner.current as? NavBackStackEntry)?.savedStateHandle
    val takeCounted = {
        results?.get<String>(INCOME_COUNTED_KEY)?.let { token ->
            results[INCOME_COUNTED_KEY] = null
            viewModel.onIncomeCounted(token)
        }
    }
    // Back in front: payment notifications' access and apps are read again (part A). What the sheet counted comes first:
    // with Remove animations on, the sheet can be gone before the effect below ran (W11 review, BW11-1).
    LifecycleResumeEffect(viewModel) {
        takeCounted()
        viewModel.onResumed()
        onPauseOrDispose { viewModel.onPaused() }
    }
    if (results != null) {
        val counted by results.getStateFlow<String?>(INCOME_COUNTED_KEY, null).collectAsStateWithLifecycle()
        LaunchedEffect(counted) { takeCounted() }
    }
    val once = rememberNavigateOnce()
    val listState = rememberLazyListState()
    HomeInOpenCurrency(state = state, openCurrency = openCurrency, listState = listState) { shown ->
        HomeScreen(
            state = shown,
            contentPadding = contentPadding,
            listState = listState,
            onEvent = { event ->
                when (event) {
                    // Add expense starts in this Home's context: Family chosen on the Family side (spec-F.md b1), as from
                    // the plus tapped here (part J, R20).
                    HomeEvent.AddExpense -> once {
                        navController.openAdd(MainTab.Home, family = shown.addsToFamily && shown.currency == Expense.INR)
                    }
                    HomeEvent.SpentClicked -> once {
                        // The Family side with a family opens the family month; otherwise the person's own month.
                        if (shown.content is HomeContent.FamilyMonth) {
                            navController.navigate(FamilyMonthView.of(shown.month))
                        } else {
                            navController.navigate(MonthView.of(shown.month))
                        }
                    }
                    HomeEvent.SetUpFamily -> once { navController.navigate(SetUpFamily) { launchSingleTop = true } }
                    HomeEvent.SendFamilyLink -> once { navController.navigate(FamilySettings(sendLink = true)) { launchSingleTop = true } }
                    is HomeEvent.FamilyRowTapped -> once {
                        navController.navigate(ExpenseDetail(event.expenseId)) { launchSingleTop = true }
                    }
                    is HomeEvent.AddDetectedPayment -> once {
                        navController.navigate(AddToExpenses(event.paymentId)) { launchSingleTop = true }
                    }
                    is HomeEvent.LendDetectedPayment -> once {
                        navController.navigate(LendPayment(event.paymentId)) { launchSingleTop = true }
                    }
                    // 1.0.0 part E2 (S12, E 112): Lent or paid back rises as a modal; Done comes back here.
                    is HomeEvent.PayBackDetectedPayment -> once {
                        navController.navigate(PayBack(event.paymentId)) { launchSingleTop = true }
                    }
                    HomeEvent.ReviewAll -> once { navController.navigate(ReviewPayments) { launchSingleTop = true } }
                    is HomeEvent.SplitDetectedPayment -> once {
                        navController.navigate(SplitPayment(event.paymentId)) { launchSingleTop = true }
                    }
                    is HomeEvent.ExpenseTapped -> once {
                        when (val id = event.id) {
                            is ActivityItemId.Expense ->
                                navController.navigate(ExpenseDetail(id.expenseId)) { launchSingleTop = true }
                            is ActivityItemId.Review -> navController.navigate(NeedsReview) { launchSingleTop = true }
                        }
                    }
                    HomeEvent.SplitTotalsClicked -> once { navController.openTab(MainTab.Groups) }
                    is HomeEvent.OpenCardBill -> once { navController.navigate(CardBillView(event.billId)) { launchSingleTop = true } }
                    // 1.0.0 part E3 (S13b, E 146): each row of LENT AND BORROWED opens its side.
                    is HomeEvent.OpenLent -> once { navController.navigate(Lent(event.side)) { launchSingleTop = true } }
                    HomeEvent.TurnOnTracking -> if (context.hasSmsAccess()) {
                        viewModel.onSmsAccessGranted()
                    } else {
                        once { navController.navigate(TurnOnSmsTracking) { launchSingleTop = true } }
                    }
                    // 1.0.0 part I (I 261): the sheet rises over Home, which keeps the question under it.
                    is HomeEvent.CountIncome -> once {
                        viewModel.onEvent(event)
                        navController.navigate(CountAsIncome(event.expenseId)) { launchSingleTop = true }
                    }
                    // The bill is open again, the payment waits again, or the answer is taken back: the person's undo is
                    // done (`haptic/confirm`).
                    is HomeEvent.UndoBillPaid,
                    is HomeEvent.UndoIgnore,
                    is HomeEvent.UndoIncome,
                    -> {
                        haptics.confirm()
                        viewModel.onEvent(event)
                    }
                    // The note's first row (spec b7): Android's add-tile dialog on Android 13 and later, only while the
                    // app is in front, its answer back to the note; the steps to add it by hand before (B 37).
                    HomeEvent.NoteAddTile -> if (QuickAdd.canRequestTile()) {
                        if (viewModel.startTileRequest()) QuickAdd.requestTile(context, viewModel::onTileAnswer)
                    } else {
                        viewModel.onEvent(event)
                    }
                    // The note's second row closes the sheet and opens part A's screen: the settings while Android's
                    // access is given (A 05), else the intro (A 02, A 09).
                    HomeEvent.TryPaymentNotifications -> {
                        viewModel.onEvent(event)
                        once {
                            navController.navigate(payNotifRoute(NotificationAccess.hasAccess(appContext))) {
                                launchSingleTop = true
                            }
                        }
                    }
                    is HomeEvent.ViewChanged,
                    is HomeEvent.IgnoreDetectedPayment,
                    is HomeEvent.NotIncome,
                    HomeEvent.DismissTrackingTip,
                    HomeEvent.SeeWhatsNew,
                    HomeEvent.CloseWhatsNew,
                    HomeEvent.OpenNote,
                    HomeEvent.CloseNote,
                    HomeEvent.NoteGotIt,
                    -> viewModel.onEvent(event)
                }
            },
        )
    }
}

/**
 * Home's [state] as it is drawn (1.0.0 part G, S16 BS16-2; W8 review, BW8-5): never one read for another currency than
 * [openCurrency], the one open now, and in a currency just opened (switched on You, or added) its list back at its top
 * ([BackToTopInANewCurrency]); back in the currency it last showed, it keeps its place.
 *
 * Home's state is kept while Home is away and stops being read 5 s after it left, so after a switch made meanwhile the
 * first state Home gets back is the old currency's. Drawn, it showed the other currency's Home for a moment and moved
 * the list (a shorter list even lost the place), and a switch and a switch back while Home was away took Home to its
 * top. It is not drawn: Home waits the moment until its state is read in the open currency.
 *
 * @param state Home's state as last read, or null before the first read.
 * @param openCurrency the open currency's code as it is now (`HomeViewModel.openCurrencyNow`), or null before it is read.
 * @param listState the list's scroll position.
 * @param content Home, given the state to draw.
 */
@Composable
internal fun HomeInOpenCurrency(
    state: HomeUiState?,
    openCurrency: String?,
    listState: LazyListState,
    content: @Composable (HomeUiState) -> Unit,
) {
    val shown = state?.takeUnless { it.readForAnotherCurrency(openCurrency) }
    if (shown != null) {
        // spec-G.md b4, b5: in a currency just opened, on You or by adding it, Home starts at its top.
        BackToTopInANewCurrency(currency = shown.currency, listState = listState)
        content(shown)
    }
}
