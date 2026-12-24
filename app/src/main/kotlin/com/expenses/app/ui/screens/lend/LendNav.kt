package com.expenses.app.ui.screens.lend

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.expenses.app.di.appViewModel
import com.expenses.app.groups.match.observeGroupDetails
import com.expenses.app.groups.sync.GroupNotifications
import com.expenses.app.lend.LendNotifications
import com.expenses.app.lend.LendRemindShare
import com.expenses.app.lend.LoanDirection
import com.expenses.app.ui.format.LocalOpenCurrency
import com.expenses.app.ui.nav.AddLoan
import com.expenses.app.ui.nav.BorrowPayment
import com.expenses.app.ui.nav.EditLoan
import com.expenses.app.ui.nav.AddToExpenses
import com.expenses.app.ui.nav.ExpenseDetail
import com.expenses.app.ui.nav.LendPayment
import com.expenses.app.ui.nav.Lent
import com.expenses.app.ui.nav.LentPerson
import com.expenses.app.ui.nav.LoanAdded
import com.expenses.app.ui.nav.LoanPage
import com.expenses.app.ui.nav.LoanRepaid
import com.expenses.app.ui.nav.PaymentMatch
import com.expenses.app.ui.nav.RepaidMatch
import com.expenses.app.ui.nav.isCurrent
import com.expenses.app.ui.nav.leave
import com.expenses.app.ui.nav.rememberNavigateOnce
import com.expenses.app.ui.theme.LocalAppHaptics

/**
 * Registers the screens of money lent to friends (0.4.0, build/keep/v0.4.0/spec.md (e)): Lent to a friend, a modal,
 * and Lent (result); Money received for a loan and Paid back (result); the Lent section's push screens Lent, a
 * person's page and a loan's page; Add a loan and Edit loan, modals. Owned by the lend feature.
 */
fun NavGraphBuilder.lendDestinations(navController: NavController) {
    composable<LendPayment> { entry -> LendPaymentRoute(navController, entry) }
    composable<LoanAdded> { entry -> LoanAddedRoute(navController, entry) }
    composable<RepaidMatch> { entry -> RepaidMatchRoute(navController, entry) }
    composable<LoanRepaid> { entry -> LoanRepaidRoute(navController, entry) }
    composable<Lent> { entry -> LentRoute(navController, entry) }
    composable<LentPerson> { entry -> LentPersonRoute(navController, entry) }
    composable<LoanPage> { entry -> LoanPageRoute(navController, entry) }
    composable<AddLoan> { entry -> AddLoanRoute(navController, entry) }
    composable<EditLoan> { entry -> EditLoanRoute(navController, entry) }
    // 1.0.0 part E1 (S11): Borrowed from a friend, a modal.
    composable<BorrowPayment> { entry -> BorrowPaymentRoute(navController, entry) }
}

/**
 * The Lent screen with its ViewModel (design/spec/screens/03-getting-paid-back 33, 35 to 37, 39, 40). A row opens the
 * person's page; "Add" and "Add a loan" open Add a loan.
 *
 * 1.0.0 part E3 (S13a; spec-E.md E 128 to E 132, b10): the section "Lent and borrowed" opens on the route's side; the
 * toggle switches it in place, and the person's page and Add a loan are opened with the side shown.
 */
@Composable
private fun LentRoute(navController: NavController, entry: NavBackStackEntry) {
    val open = LocalOpenCurrency.current
    val viewModel = appViewModel { app ->
        val savedState = createSavedStateHandle()
        LentViewModel(
            app.loans, app.clock, savedState, app.groups.observeAvatarColors(), app.settings.openCurrency,
            initialCurrency = open,
            initialSide = savedState.toRoute<Lent>().side,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val currency by viewModel.currency.collectAsStateWithLifecycle()
    val side by viewModel.side.collectAsStateWithLifecycle()
    val once = rememberNavigateOnce()
    LentScreen(
        state = state,
        currency = currency,
        side = side,
        onEvent = { event ->
            when (event) {
                LentEvent.Back -> navController.leave(entry)
                is LentEvent.OpenPerson -> once { navController.navigate(LentPerson(event.personId, side)) { launchSingleTop = true } }
                LentEvent.AddLoan -> once { navController.navigate(AddLoan(side = side)) { launchSingleTop = true } }
                is LentEvent.Filter, is LentEvent.Side -> viewModel.onEvent(event)
            }
        },
    )
}

/**
 * A person's page with its ViewModel (C 60, C 61, C 72). A loan's row opens its page; "Add" opens Add a loan with them
 * chosen; "Remind Rahul" opens the reminder sheet, whose "Share reminder" opens Android's share sheet. Once the person
 * has no loan left the page goes back, to Lent when it came from there.
 */
@Composable
private fun LentPersonRoute(navController: NavController, entry: NavBackStackEntry) {
    val openedFrom = entry.toRoute<LentPerson>().side
    val viewModel = appViewModel { app ->
        LentPersonViewModel(createSavedStateHandle().toRoute<LentPerson>().personId, app.loans, app.clock, app.settings.openCurrency)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LeaveWhenGone(navController, entry, gone = state == LentPersonUiState.Gone)
    val once = rememberNavigateOnce()
    val context = LocalContext.current
    LentPersonScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                LentPersonEvent.Back -> navController.leave(entry)
                is LentPersonEvent.OpenLoan -> once { navController.navigate(LoanPage(event.loanId)) { launchSingleTop = true } }
                LentPersonEvent.AddLoan -> (state as? LentPersonUiState.Shown)?.let { shown ->
                    // 1.0.0 (spec-E.md b10): Borrowed when the page was opened from the Borrowed side, or when only
                    // borrowed loans are on it (E 121's "Paid Sneha back" row).
                    val side = if (openedFrom == LoanDirection.BORROWED || shown.lent == null) LoanDirection.BORROWED else LoanDirection.LENT
                    once { navController.navigate(AddLoan(shown.personId, side)) { launchSingleTop = true } }
                }
                is LentPersonEvent.ShareReminder -> {
                    viewModel.onEvent(event)
                    LendRemindShare.share(context, event.text)
                }
                else -> viewModel.onEvent(event)
            }
        },
    )
}

/**
 * A loan's page with its ViewModel (C 62 to C 71). The payment row opens its Expense detail; Edit opens Edit loan; a
 * repayment written by hand plays `haptic/confirm`, a refused one `haptic/reject`; "Share reminder" opens Android's share
 * sheet. Once the loan is deleted ("Not lent" on its payment, or Delete loan) the page goes back: to the person's page,
 * which goes back to Lent in turn when they have no loan left.
 */
@Composable
private fun LoanPageRoute(navController: NavController, entry: NavBackStackEntry) {
    val loanId = entry.toRoute<LoanPage>().loanId
    val viewModel = appViewModel { app ->
        val savedState = createSavedStateHandle()
        LoanViewModel(
            loanId = savedState.toRoute<LoanPage>().loanId,
            loans = app.loans,
            clock = app.clock,
            savedState = savedState,
            groupColors = app.groups.observeAvatarColors(),
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LeaveWhenGone(navController, entry, gone = state == LoanUiState.Gone)
    val once = rememberNavigateOnce()
    val haptics = LocalAppHaptics.current
    val context = LocalContext.current
    val shown = state as? LoanUiState.Shown
    val done = shown?.done ?: 0
    LaunchedEffect(done) { if (done > 0) haptics.confirm() }
    val refused = (shown?.sheet as? LoanSheet.AddRepayment)?.refusedSubmits ?: 0
    LaunchedEffect(refused) { if (refused > 0) haptics.reject() }
    LoanScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                LoanEvent.Back -> navController.leave(entry)
                is LoanEvent.OpenPayment -> once { navController.navigate(ExpenseDetail(event.expenseId)) { launchSingleTop = true } }
                LoanEvent.Edit -> once { navController.navigate(EditLoan(loanId)) { launchSingleTop = true } }
                is LoanEvent.ShareReminder -> {
                    viewModel.onEvent(event)
                    LendRemindShare.share(context, event.text)
                }
                else -> viewModel.onEvent(event)
            }
        },
    )
}

/**
 * Add a loan with its ViewModel (C 73 to C 75). "Add loan" plays `haptic/confirm` and replaces the screen with the new
 * loan's page; a refused one plays `haptic/reject`.
 *
 * 1.0.0 part E3 (E 142, E 143): the form opens on the route's side; a money in picked from "Came into your bank?"
 * replaces Add a loan with Borrowed from a friend for it.
 */
@Composable
private fun AddLoanRoute(navController: NavController, entry: NavBackStackEntry) {
    val route = entry.toRoute<AddLoan>()
    val viewModel = appViewModel { app ->
        val savedState = createSavedStateHandle()
        val opened = savedState.toRoute<AddLoan>()
        AddLoanViewModel(
            personId = opened.personId,
            loans = app.loans,
            clock = app.clock,
            savedState = savedState,
            groupColors = app.groups.observeAvatarColors(),
            openCurrency = app.settings.openCurrency,
            initialSide = opened.side,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    val added = state as? AddLoanUiState.Added
    LaunchedEffect(added) {
        if (added == null || !navController.isCurrent(entry)) return@LaunchedEffect
        haptics.confirm()
        navController.navigate(LoanPage(added.loanId)) { popUpTo<AddLoan> { inclusive = true } }
    }
    val borrow = state as? AddLoanUiState.OpenBorrow
    LaunchedEffect(borrow) {
        if (borrow == null || !navController.isCurrent(entry)) return@LaunchedEffect
        navController.navigate(BorrowPayment(borrow.creditExpenseId, route.personId)) { popUpTo<AddLoan> { inclusive = true } }
    }
    val refused = (state as? AddLoanUiState.Form)?.form?.refusedSubmits ?: 0
    LaunchedEffect(refused) { if (refused > 0) haptics.reject() }
    AddLoanScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                LoanFormEvent.Back -> navController.leave(entry)
                else -> viewModel.onEvent(event)
            }
        },
    )
}

/**
 * Edit loan with its ViewModel (C 76 to C 78). "Save changes" plays `haptic/confirm` and goes back to the loan. After
 * "Delete loan" (or "Not lent") the loan's page goes too: the app is back on the person's page, which leaves for Lent in
 * turn when they have no loan left (spec "Behaviour not drawn"), or wherever the loan was opened from. A loan deleted
 * elsewhere meanwhile just closes the screen.
 */
@Composable
private fun EditLoanRoute(navController: NavController, entry: NavBackStackEntry) {
    val loanId = entry.toRoute<EditLoan>().loanId
    val viewModel = appViewModel { app ->
        val savedState = createSavedStateHandle()
        EditLoanViewModel(
            loanId = savedState.toRoute<EditLoan>().loanId,
            loans = app.loans,
            clock = app.clock,
            savedState = savedState,
            groupColors = app.groups.observeAvatarColors(),
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    LaunchedEffect(state) {
        if (!navController.isCurrent(entry)) return@LaunchedEffect
        when (state) {
            EditLoanUiState.Saved -> {
                haptics.confirm()
                navController.leave(entry)
            }
            EditLoanUiState.Deleted -> {
                haptics.confirm()
                // The loan's page goes with this screen when it is right under it.
                if (!navController.popBackStack(LoanPage(loanId), inclusive = true)) navController.leave(entry)
            }
            EditLoanUiState.Gone -> navController.leave(entry)
            else -> Unit
        }
    }
    val refused = (state as? EditLoanUiState.Form)?.form?.refusedSubmits ?: 0
    LaunchedEffect(refused) { if (refused > 0) haptics.reject() }
    EditLoanScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                LoanFormEvent.Back -> navController.leave(entry)
                else -> viewModel.onEvent(event)
            }
        },
    )
}

/**
 * Goes back from [entry] once [gone] and the screen is on top again: a loan deleted while its Expense detail was open
 * over it leaves its page as soon as the person comes back to it, not while another screen is shown.
 */
@Composable
private fun LeaveWhenGone(navController: NavController, entry: NavBackStackEntry, gone: Boolean) {
    val lifecycle by entry.lifecycle.currentStateFlow.collectAsState()
    val resumed = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(gone, resumed) {
        if (gone && resumed) navController.leave(entry)
    }
}

/**
 * Lent to a friend with its ViewModel. "Mark as lent" plays `haptic/confirm` (as Add does) and replaces the screen
 * with Lent (result). Opened from Add to expenses, that screen goes too: the payment is sorted, so Done and Undo go
 * back to where the person was before it (Home, or the notification's way in).
 */
@Composable
private fun LendPaymentRoute(navController: NavController, entry: NavBackStackEntry) {
    val viewModel = appViewModel { app ->
        val savedState = createSavedStateHandle()
        val route = savedState.toRoute<LendPayment>()
        LendPaymentViewModel(
            expenseId = route.expenseId,
            expenses = app.expenses,
            loans = app.loans,
            clock = app.clock,
            savedState = savedState,
            groupColors = app.groups.observeAvatarColors(),
            personId = route.personId,
            added = app.loans.observeAddedCurrencies(),
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    val lent = state as? LendPaymentUiState.Lent
    LaunchedEffect(lent) {
        if (lent == null || !navController.isCurrent(entry)) return@LaunchedEffect
        haptics.confirm()
        val fromAddToExpenses = navController.previousBackStackEntry?.destination?.hasRoute<AddToExpenses>() == true
        navController.navigate(LoanAdded(lent.loanId)) {
            if (fromAddToExpenses) popUpTo<AddToExpenses> { inclusive = true } else popUpTo<LendPayment> { inclusive = true }
        }
    }
    val refused = (state as? LendPaymentUiState.Form)?.refusedSubmits ?: 0
    LaunchedEffect(refused) { if (refused > 0) haptics.reject() }
    LendPaymentScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                LendPaymentEvent.Back -> navController.leave(entry)
                else -> viewModel.onEvent(event)
            }
        },
    )
}

/**
 * Borrowed from a friend with its ViewModel (1.0.0, spec-E.md E 102 to E 107). "Mark as borrowed" plays `haptic/confirm`
 * (as Add does), takes the "Money you lent" question about this money in away (spec-E.md b4 3) and replaces the screen
 * with Borrowed (result), whose Done and Undo go back to where the person started.
 */
@Composable
private fun BorrowPaymentRoute(navController: NavController, entry: NavBackStackEntry) {
    val viewModel = appViewModel { app ->
        val savedState = createSavedStateHandle()
        val route = savedState.toRoute<BorrowPayment>()
        BorrowPaymentViewModel(
            creditId = route.creditExpenseId,
            personId = route.personId,
            expenses = app.expenses,
            loans = app.loans,
            clock = app.clock,
            savedState = savedState,
            groupColors = app.groups.observeAvatarColors(),
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    val context = LocalContext.current
    val creditId = entry.toRoute<BorrowPayment>().creditExpenseId
    val borrowed = state as? BorrowPaymentUiState.Borrowed
    LaunchedEffect(borrowed) {
        if (borrowed == null || !navController.isCurrent(entry)) return@LaunchedEffect
        haptics.confirm()
        moneyInAnswered(context, creditId)
        navController.navigate(LoanAdded(borrowed.loanId)) { popUpTo<BorrowPayment> { inclusive = true } }
    }
    val refused = (state as? BorrowPaymentUiState.Form)?.refusedSubmits ?: 0
    LaunchedEffect(refused) { if (refused > 0) haptics.reject() }
    BorrowPaymentScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                BorrowPaymentEvent.Back -> navController.leave(entry)
                else -> viewModel.onEvent(event)
            }
        },
    )
}

/**
 * Lent (result) with its ViewModel. Done goes back to where lending started (Home, Activity, Expense detail or the
 * Review stack, which shows its next card); Undo does the same once the payment is put back (`haptic/confirm`). "See
 * everything you lent" opens the Lent section in the result's place.
 */
@Composable
private fun LoanAddedRoute(navController: NavController, entry: NavBackStackEntry) {
    val viewModel = appViewModel { app ->
        LoanAddedViewModel(createSavedStateHandle().toRoute<LoanAdded>().loanId, app.loans, app.groups.observeAvatarColors())
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    val once = rememberNavigateOnce()
    val canSeeLent = remember(navController) { navController.graph.findNode<Lent>() != null }
    LaunchedEffect(state) {
        if (state == LoanAddedUiState.Undone) navController.leave(entry)
    }
    LoanAddedScreen(
        state = state,
        canSeeLent = canSeeLent,
        onEvent = { event ->
            when (event) {
                LoanAddedEvent.Done -> navController.leave(entry)
                LoanAddedEvent.Undo -> {
                    haptics.confirm()
                    viewModel.onEvent(event)
                }
                LoanAddedEvent.SeeLent -> if (canSeeLent) {
                    // 1.0.0 part E3: a borrowed loan opens the section on its Borrowed side.
                    val side = if ((state as? LoanAddedUiState.Shown)?.borrowed == true) LoanDirection.BORROWED else LoanDirection.LENT
                    once { navController.seeLentInPlaceOf<LoanAdded>(side) }
                }
            }
        },
    )
}

/**
 * A loan took money in [creditId] (borrowed, or a loan paid back): both questions about it are answered, "Money you
 * lent" and the group's "Was this Rahul paying you back?" (W14 review, BW14a-2). "No, something else" and the ways on to
 * another page leave the group's.
 */
internal fun moneyInAnswered(context: Context, creditId: Long) {
    LendNotifications.cancel(context, creditId)
    GroupNotifications(context).cancelAsk(creditId)
}

/**
 * Money received for a loan with its ViewModel (design/spec/screens/03-getting-paid-back 77, 81 to 84, 87, 89, 90).
 * Marking plays `haptic/confirm` and replaces the screen with Paid back (result); "Settling up in Flat 302" replaces it
 * with the group's Money received; 1.0.0, "Rahul lent me this" (spec-E.md E 111) replaces it with Borrowed from a friend,
 * Rahul chosen, writing nothing. Each answer, and "No, something else", takes the "Money you lent" notification away
 * (spec b10); Back leaves it.
 */
@Composable
private fun RepaidMatchRoute(navController: NavController, entry: NavBackStackEntry) {
    val viewModel = appViewModel { app ->
        val savedState = createSavedStateHandle()
        RepaidMatchViewModel(
            creditId = savedState.toRoute<RepaidMatch>().creditExpenseId,
            expenses = app.expenses,
            loans = app.loans,
            clock = app.clock,
            savedState = savedState,
            groupDetails = app.groups.observeGroupDetails(),
            groupColors = app.groups.observeAvatarColors(),
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    val context = LocalContext.current
    val creditId = entry.toRoute<RepaidMatch>().creditExpenseId
    LaunchedEffect(state) {
        if (!navController.isCurrent(entry)) return@LaunchedEffect
        when (state) {
            RepaidMatchUiState.Marked -> {
                haptics.confirm()
                moneyInAnswered(context, creditId)
                navController.navigate(LoanRepaid(creditId)) { popUpTo<RepaidMatch> { inclusive = true } }
            }
            RepaidMatchUiState.OpenGroup -> {
                LendNotifications.cancel(context, creditId)
                navController.navigate(PaymentMatch(creditId)) { popUpTo<RepaidMatch> { inclusive = true } }
            }
            is RepaidMatchUiState.OpenBorrow -> {
                val borrow = state as RepaidMatchUiState.OpenBorrow
                LendNotifications.cancel(context, creditId)
                navController.navigate(BorrowPayment(creditId, borrow.personId)) { popUpTo<RepaidMatch> { inclusive = true } }
            }
            else -> Unit
        }
    }
    val refused = (state as? RepaidMatchUiState.Shown)?.refusedSubmits ?: 0
    LaunchedEffect(refused) { if (refused > 0) haptics.reject() }
    RepaidMatchScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                RepaidMatchEvent.Back -> navController.leave(entry)
                RepaidMatchEvent.No -> {
                    LendNotifications.cancel(context, creditId)
                    navController.leave(entry)
                }
                else -> viewModel.onEvent(event)
            }
        },
    )
}

/**
 * Paid back (result) with its ViewModel (B 39, B 40, B 44, B 45). Done goes back to where the person came from (the
 * money in's Expense detail, or Home under the notification's way in); Undo does the same once the money in is plain
 * money in again (`haptic/confirm`). "See everything you lent" opens the Lent section in the result's place.
 */
@Composable
private fun LoanRepaidRoute(navController: NavController, entry: NavBackStackEntry) {
    val viewModel = appViewModel { app ->
        LoanRepaidViewModel(
            createSavedStateHandle().toRoute<LoanRepaid>().creditExpenseId,
            app.expenses,
            app.loans,
            app.clock,
            app.groups.observeAvatarColors(),
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    val once = rememberNavigateOnce()
    val canSeeLent = remember(navController) { navController.graph.findNode<Lent>() != null }
    LaunchedEffect(state) {
        if (state == LoanRepaidUiState.Undone) navController.leave(entry)
    }
    LoanRepaidScreen(
        state = state,
        canSeeLent = canSeeLent,
        onEvent = { event ->
            when (event) {
                LoanRepaidEvent.Done -> navController.leave(entry)
                LoanRepaidEvent.Undo -> {
                    haptics.confirm()
                    viewModel.onEvent(event)
                }
                LoanRepaidEvent.SeeLent -> if (canSeeLent) {
                    once { navController.seeLentInPlaceOf<LoanRepaid>(LoanDirection.LENT) }
                }
            }
        },
    )
}

/**
 * "See everything you lent and borrowed" on the result screen [R] (Lent, Paid back for a loan, Paid back for a payment):
 * the Lent section on [side] in the result's place.
 *
 * A Lent section right under the result goes too, so a new one opens on [side] (W6 review, questions.md BW6-3): kept
 * by `launchSingleTop`, its ViewModel would show the side it was opened on, or the one the person moved it to, instead
 * of [side] (BS11-2). Anywhere else in the back stack, a Lent section stays where it is.
 */
internal inline fun <reified R : Any> NavController.seeLentInPlaceOf(side: LoanDirection) {
    val lentUnder = previousBackStackEntry?.destination?.hasRoute<Lent>() == true
    navigate(Lent(side)) {
        if (lentUnder) popUpTo<Lent> { inclusive = true } else popUpTo<R> { inclusive = true }
        launchSingleTop = true
    }
}
