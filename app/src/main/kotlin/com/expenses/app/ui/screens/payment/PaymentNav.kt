package com.expenses.app.ui.screens.payment

import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.expenses.app.ExpensesApplication
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.income.MoneyInHints
import com.expenses.app.di.appViewModel
import com.expenses.app.lend.LendNotifications
import com.expenses.app.photo.PhotoImage
import com.expenses.app.ui.format.LocalOpenCurrency
import com.expenses.app.ui.nav.CATEGORY_CHANGED_KEY
import com.expenses.app.ui.nav.CHOSEN_CATEGORY_KEY
import com.expenses.app.ui.nav.AddExpense
import com.expenses.app.ui.nav.AddToExpenses
import com.expenses.app.ui.nav.BorrowPayment
import com.expenses.app.ui.nav.CardBillView
import com.expenses.app.ui.nav.ChooseCategory
import com.expenses.app.ui.nav.CountAsIncome
import com.expenses.app.ui.nav.ExpenseAdded
import com.expenses.app.ui.nav.ExpenseDetail
import com.expenses.app.ui.nav.ExpensePhoto
import com.expenses.app.ui.nav.Home
import com.expenses.app.ui.nav.INCOME_COUNTED_KEY
import com.expenses.app.ui.nav.LendPayment
import com.expenses.app.ui.nav.LentPerson
import com.expenses.app.ui.nav.LoanPage
import com.expenses.app.ui.nav.NEW_CATEGORY_KEY
import com.expenses.app.ui.nav.NewCategory
import com.expenses.app.ui.nav.PayBack
import com.expenses.app.ui.nav.RecurringSplitOffer
import com.expenses.app.ui.nav.RepaidMatch
import com.expenses.app.ui.nav.SplitPayment
import com.expenses.app.ui.nav.SplitTyped
import com.expenses.app.ui.nav.isCurrent
import com.expenses.app.ui.nav.leave
import com.expenses.app.ui.nav.rememberNavigateOnce
import com.expenses.app.ui.theme.LocalAppHaptics
import com.expenses.app.ui.time.undoBarMillis
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Registers the payment screens: Add to expenses, Choose category, Expense added, Expense detail and Add expense.
 * Owned by the split-flow area (docs/groups-build-plan.md). Needs review is registered by the activity feature with
 * [NeedsReviewRoute].
 */
fun NavGraphBuilder.paymentDestinations(navController: NavController) {
    composable<AddToExpenses> { entry -> AddToExpensesRoute(navController, entry) }
    composable<ChooseCategory> { entry -> ChooseCategoryRoute(navController, entry) }
    composable<ExpenseAdded> { entry -> ExpenseAddedRoute(navController, entry) }
    composable<ExpenseDetail> { entry -> ExpenseDetailRoute(navController, entry) }
    composable<AddExpense> { entry -> AddExpenseRoute(navController, entry) }
}

/**
 * Needs review (design 02-everyday/19-needs-review) with its ViewModel, for the destination `NeedsReview`.
 *
 * @param onBack leaves the screen.
 */
@Composable
fun NeedsReviewRoute(onBack: () -> Unit) {
    val viewModel = appViewModel { app ->
        NeedsReviewViewModel(
            app.reviews,
            app.expenses,
            app.transactions,
            app.clock,
            createSavedStateHandle(),
            // 1.0.0 part G (S18, b8, G 228): a message in an added currency is stored in it; "Add US dollars" otherwise.
            currencies = app.currencies.open.map { it.added },
            addCurrency = app.currencies::add,
            fromPhoneIn = { code -> app.currencies.observeUse().first()[code]?.fromPhone ?: 0 },
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    NeedsReviewScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                NeedsReviewEvent.Back -> onBack()
                else -> viewModel.onEvent(event)
            }
        },
    )
}

@Composable
private fun AddToExpensesRoute(navController: NavController, entry: NavBackStackEntry) {
    val viewModel = appViewModel { app ->
        val route = createSavedStateHandle().toRoute<AddToExpenses>()
        AddToExpensesViewModel(
            route.expenseId,
            app.expenses,
            app.clock,
            createSavedStateHandle(),
            // 1.0.0 part E2 (S12, E 114).
            borrowedOpen = app.loans::observeBorrowedOpen,
            // 1.0.0 part G (S18; questions.md CL-2): lent only in rupees or an added currency.
            added = app.loans.observeAddedCurrencies(),
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val once = rememberNavigateOnce()
    val expenseId = entry.toRoute<AddToExpenses>().expenseId
    val added = state as? AddToExpensesUiState.Added
    LaunchedEffect(added) {
        if (added != null && navController.isCurrent(entry)) {
            navController.navigate(ExpenseAdded(added.expenseId)) {
                popUpTo<AddToExpenses> { inclusive = true }
            }
        }
    }
    AddToExpensesScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                AddToExpensesEvent.Back -> navController.leave(entry)
                AddToExpensesEvent.MoreCategories -> once {
                    navController.navigate(ChooseCategory(expenseId)) { launchSingleTop = true }
                }
                // Split it for this payment; Add to expenses stays under it (Sign in first when signed out).
                AddToExpensesEvent.Split -> once {
                    navController.navigate(SplitPayment(expenseId)) { launchSingleTop = true }
                }
                // Lent to a friend for this payment; Add to expenses stays under it and leaves once it is lent.
                AddToExpensesEvent.Lend -> once {
                    navController.navigate(LendPayment(expenseId)) { launchSingleTop = true }
                }
                // 1.0.0 part E2 (S12, E 114): marking there takes this screen away too (PayBackNav).
                AddToExpensesEvent.PayBack -> once {
                    navController.navigate(PayBack(expenseId)) { launchSingleTop = true }
                }
                AddToExpensesEvent.SeeExpense -> once {
                    navController.navigate(ExpenseDetail(expenseId)) {
                        popUpTo<AddToExpenses> { inclusive = true }
                        launchSingleTop = true
                    }
                }
                else -> viewModel.onEvent(event)
            }
        },
    )
}

@Composable
private fun ChooseCategoryRoute(navController: NavController, entry: NavBackStackEntry) {
    val viewModel = appViewModel { app ->
        val route = createSavedStateHandle().toRoute<ChooseCategory>()
        val writer = CategoryWriter(app.expenses, app.groups)
        ChooseCategoryViewModel(
            expenseId = route.expenseId,
            draft = CategoryChoice.decode(route.draft),
            expenses = app.expenses,
            customCategories = app.customCategories.observeAll(),
            added = app.currencies.open.map { it.added },
            store = writer::store,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val once = rememberNavigateOnce()
    val isDraft = entry.toRoute<ChooseCategory>().draft != null
    LaunchedEffect(state.done) {
        val chosen = state.chosen
        if (!state.done || chosen == null || !navController.isCurrent(entry)) return@LaunchedEffect
        val below = navController.previousBackStackEntry
        if (isDraft) below?.savedStateHandle?.set(CHOSEN_CATEGORY_KEY, chosen.encode())
        // Stored and changed for Expense detail: it asks about the payee's older payments (v0.3.3 76).
        val replaced = state.replaced
        if (replaced != null && below?.destination?.hasRoute<ExpenseDetail>() == true) {
            below.savedStateHandle[CATEGORY_CHANGED_KEY] = replaced.encode()
        }
        navController.leave(entry)
    }
    // New category saved from here comes back with its id: it is picked for the payment, as if its row was tapped.
    val created by entry.savedStateHandle.getStateFlow<Long?>(NEW_CATEGORY_KEY, null).collectAsStateWithLifecycle()
    LaunchedEffect(created) {
        val id = created ?: return@LaunchedEffect
        entry.savedStateHandle[NEW_CATEGORY_KEY] = null
        viewModel.onEvent(ChooseCategoryEvent.Chosen(CategoryChoice.custom(id)))
    }
    ChooseCategoryScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                ChooseCategoryEvent.Back -> navController.leave(entry)
                ChooseCategoryEvent.NewCategory -> once {
                    navController.navigate(NewCategory(pick = true)) { launchSingleTop = true }
                }
                is ChooseCategoryEvent.Chosen -> viewModel.onEvent(event)
            }
        },
    )
}

@Composable
private fun ExpenseAddedRoute(navController: NavController, entry: NavBackStackEntry) {
    val viewModel = appViewModel { app ->
        val route = createSavedStateHandle().toRoute<ExpenseAdded>()
        // 1.0.0 part F4 (S15): a photo Add expense could not keep is told under the row.
        ExpenseAddedViewModel(route.expenseId, app.expenses, app.clock, photoNotKept = route.photoNotKept, phoneFull = route.phoneFull)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val once = rememberNavigateOnce()
    val expenseId = entry.toRoute<ExpenseAdded>().expenseId
    val undone = state as? ExpenseAddedUiState.Undone
    LaunchedEffect(undone) {
        if (undone == null || !navController.isCurrent(entry)) return@LaunchedEffect
        if (undone.backToForm) {
            navController.navigate(AddToExpenses(undone.expenseId)) {
                popUpTo<ExpenseAdded> { inclusive = true }
            }
        } else {
            navController.popBackStack()
        }
    }
    ExpenseAddedScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                ExpenseAddedEvent.Done -> if (navController.isCurrent(entry)) navController.backToHome()
                ExpenseAddedEvent.OpenExpense -> once {
                    navController.navigate(ExpenseDetail(expenseId)) {
                        popUpTo<ExpenseAdded> { inclusive = true }
                        launchSingleTop = true
                    }
                }
                ExpenseAddedEvent.Undo -> viewModel.onEvent(event)
            }
        },
    )
}

@Composable
private fun ExpenseDetailRoute(navController: NavController, entry: NavBackStackEntry) {
    val appContext = LocalContext.current.applicationContext
    val viewModel = appViewModel { app ->
        val savedState = createSavedStateHandle()
        ExpenseDetailViewModel(
            savedState.toRoute<ExpenseDetail>().expenseId, app.expenses, app.groups, app.clock, savedState,
            billPaidBy = { id -> app.cardBillReader.observeBillPaidBy(id) },
            customCategories = app.customCategories.observeAll(),
            undoTimeout = { undoBarMillis(appContext) },
            loans = app.loans,
            // 1.0.0 part F4 (S15, F 176): the photo kept with it, looked up off the main thread.
            keptPhoto = { name -> withContext(app.dispatchers.io) { app.photoFiles.kept(name) } },
            // 1.0.0 part G (S18, G 221, G 224): the added currencies, "Add US dollars" and its question's count.
            currencies = app.currencies.open.map { it.added },
            addCurrency = app.currencies::add,
            fromPhoneIn = { code -> app.currencies.observeUse().first()[code]?.fromPhone ?: 0 },
            // 1.0.0 part I (S21): the bank's words, read again in memory from the kept SMS (never stored or logged),
            // and Home's question list for the Undo of a count that took the money in off it.
            hintOf = { expense -> withContext(app.dispatchers.default) { MoneyInHints.of(expense, app.parser) } },
            payerOf = { expense -> withContext(app.dispatchers.default) { MoneyInHints.payer(expense, app.parser) } },
            askAgain = app.settings::addIncomeAsk,
        )
    }
    val activity = LocalActivity.current
    // Another screen opened over it, or the app went to the background: "5 payments moved" goes. Turning the phone
    // stops the screen too, but it comes straight back, so the bar stays.
    LifecycleStartEffect(viewModel) {
        onStopOrDispose { if (activity?.isChangingConfigurations != true) viewModel.onLeft() }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val once = rememberNavigateOnce()
    val expenseId = entry.toRoute<ExpenseDetail>().expenseId
    val removed = state == ExpenseDetailUiState.Removed
    val haptics = LocalAppHaptics.current
    LaunchedEffect(removed) {
        // Only the person's Delete removes it: their dialog action is done (`haptic/confirm`).
        if (removed) {
            haptics.confirm()
            navController.leave(entry)
        }
    }
    // A category picked on Choose category for an unsaved edit comes back here, not to the database.
    val draftCategory by entry.savedStateHandle.getStateFlow<String?>(CHOSEN_CATEGORY_KEY, null)
        .collectAsStateWithLifecycle()
    LaunchedEffect(draftCategory) {
        val text = draftCategory ?: return@LaunchedEffect
        CategoryChoice.decode(text)?.let { viewModel.onEvent(ExpenseDetailEvent.CategoryChosen(it.category, it.customId)) }
        entry.savedStateHandle[CHOSEN_CATEGORY_KEY] = null
    }
    // A category Choose category stored comes back as the one it replaced: "Change the others too?" (v0.3.3 76).
    val replacedCategory by entry.savedStateHandle.getStateFlow<String?>(CATEGORY_CHANGED_KEY, null)
        .collectAsStateWithLifecycle()
    LaunchedEffect(replacedCategory) {
        val text = replacedCategory ?: return@LaunchedEffect
        entry.savedStateHandle[CATEGORY_CHANGED_KEY] = null
        CategoryChoice.decode(text)?.let { viewModel.onEvent(ExpenseDetailEvent.CategoryChanged(it)) }
    }
    // 1.0.0 part I (I 288): the Count as income sheet counted this money in: what it changed comes back for the bar's Undo.
    val counted by entry.savedStateHandle.getStateFlow<String?>(INCOME_COUNTED_KEY, null).collectAsStateWithLifecycle()
    LaunchedEffect(counted) {
        val token = counted ?: return@LaunchedEffect
        entry.savedStateHandle[INCOME_COUNTED_KEY] = null
        viewModel.onEvent(ExpenseDetailEvent.IncomeCounted(token))
    }
    // The loan page comes with the Lent section; until it is registered the loan's row only informs.
    val canOpenLoan = remember(navController) { navController.graph.findNode<LoanPage>() != null }
    val canOpenPerson = remember(navController) { navController.graph.findNode<LentPerson>() != null }
    val context = LocalContext.current
    val container = (appContext as ExpensesApplication).container
    val photo = rememberKeptPhoto((state as? ExpenseDetailUiState.Shown)?.photo, container.dispatchers.io)
    ExpenseDetailScreen(
        state = state,
        canOpenLoan = canOpenLoan,
        canOpenPerson = canOpenPerson,
        photo = photo,
        onEvent = { event ->
            when (event) {
                ExpenseDetailEvent.Back -> navController.leave(entry)
                // 1.0.0 part F4 (S15): the photo card opens the photo (F 177).
                ExpenseDetailEvent.OpenPhoto -> once {
                    navController.navigate(ExpensePhoto(expenseId)) { launchSingleTop = true }
                }
                ExpenseDetailEvent.ChangeCategory -> once {
                    val draft = ((state as? ExpenseDetailUiState.Shown)?.edit)?.choice?.encode()
                    navController.navigate(ChooseCategory(expenseId, draft)) { launchSingleTop = true }
                }
                ExpenseDetailEvent.Split -> once {
                    navController.navigate(SplitPayment(expenseId)) { launchSingleTop = true }
                }
                // A split that splits itself: Same split?, with "Ask me each time" to turn it off.
                ExpenseDetailEvent.OpenSplitRule -> once {
                    navController.navigate(RecurringSplitOffer(expenseId)) { launchSingleTop = true }
                }
                ExpenseDetailEvent.Review -> once {
                    navController.navigate(AddToExpenses(expenseId)) {
                        popUpTo<ExpenseDetail> { inclusive = true }
                        launchSingleTop = true
                    }
                }
                ExpenseDetailEvent.Lend -> once {
                    navController.navigate(LendPayment(expenseId)) { launchSingleTop = true }
                }
                // Not lent: the loan goes and the payment is put back (`haptic/confirm`, the person's dialog action).
                ExpenseDetailEvent.ConfirmNotLent -> {
                    haptics.confirm()
                    viewModel.onEvent(event)
                }
                is ExpenseDetailEvent.OpenCardBill -> once {
                    navController.navigate(CardBillView(event.billId)) { launchSingleTop = true }
                }
                // "Lent to Priya" on a lent payment (design/spec/screens/02-everyday 263) opens its loan, as does
                // "Rahul paid you back" on money in that repaid one loan (B 42).
                is ExpenseDetailEvent.OpenLoan -> if (canOpenLoan) {
                    once { navController.navigate(LoanPage(event.loanId)) { launchSingleTop = true } }
                }
                // "Rahul paid you back" on money in that repaid several loans (B 46) opens the friend's page.
                is ExpenseDetailEvent.OpenPerson -> if (canOpenPerson) {
                    once { navController.navigate(LentPerson(event.personId)) { launchSingleTop = true } }
                }
                // "Mark as repaid" on money in (B 41): the same screens as the "Money you lent" notification.
                ExpenseDetailEvent.MarkRepaid -> once {
                    navController.navigate(RepaidMatch(expenseId)) { launchSingleTop = true }
                }
                // Not a repayment: the person's dialog action is done (`haptic/confirm`); a question about it is answered.
                ExpenseDetailEvent.ConfirmNotRepayment -> {
                    haptics.confirm()
                    LendNotifications.cancel(context, expenseId)
                    viewModel.onEvent(event)
                }
                // Deleted money in is not asked about any more (spec b10).
                ExpenseDetailEvent.ConfirmDelete -> {
                    LendNotifications.cancel(context, expenseId)
                    viewModel.onEvent(event)
                }
                // 1.0.0 part E1 (S11): "Borrowed from a friend" on money in (E 100, E 101) opens Borrowed from a friend.
                ExpenseDetailEvent.Borrow -> once {
                    navController.navigate(BorrowPayment(expenseId)) { launchSingleTop = true }
                }
                // Not borrowed (E 110): the person's dialog action is done (`haptic/confirm`); the loan goes.
                ExpenseDetailEvent.ConfirmNotBorrowed -> {
                    haptics.confirm()
                    viewModel.onEvent(event)
                }
                // 1.0.0 part E2 (S12): "Lent or paid back" on an added or ignored payment opens the chooser as a modal.
                ExpenseDetailEvent.PayBack -> once {
                    navController.navigate(PayBack(expenseId)) { launchSingleTop = true }
                }
                // Not a repayment (E 122): the person's dialog action is done (`haptic/confirm`); the payment goes back.
                ExpenseDetailEvent.ConfirmNotGaveBack -> {
                    haptics.confirm()
                    viewModel.onEvent(event)
                }
                // 1.0.0 part I (I 283): the "Count as income" card opens the sheet over this page.
                ExpenseDetailEvent.CountAsIncome -> once {
                    navController.navigate(CountAsIncome(expenseId)) { launchSingleTop = true }
                }
                // 1.0.0 part I (I 292): "Not income", or an income bar's Undo: the person's action is done (`haptic/confirm`).
                ExpenseDetailEvent.ConfirmNotIncome, ExpenseDetailEvent.UndoIncome -> {
                    haptics.confirm()
                    viewModel.onEvent(event)
                }
                // The others moved, or went back: the person's dialog action or undo is done (`haptic/confirm`).
                ExpenseDetailEvent.MoveOthers, ExpenseDetailEvent.UndoMove -> {
                    haptics.confirm()
                    viewModel.onEvent(event)
                }
                else -> viewModel.onEvent(event)
            }
        },
    )
}

@Composable
private fun AddExpenseRoute(navController: NavController, entry: NavBackStackEntry) {
    // Known before the first screen is drawn, so the form's first frame already has its Count it in (F 159).
    val open = LocalOpenCurrency.current
    val context = LocalContext.current.applicationContext
    val viewModel = appViewModel { app ->
        val savedState = createSavedStateHandle()
        val route = savedState.toRoute<AddExpense>()
        AddExpenseViewModel(
            route.groupId, app.expenses, app.groups, app.clock, savedState,
            customCategories = app.customCategories.observeAll(),
            family = route.family,
            openCurrency = open,
            // 1.0.0 part F (S14): fill in from a photo.
            photoTools = PhotoTools(
                reader = app.formPhotoReader,
                files = app.photoFiles,
                canTakePhoto = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY),
                cleanup = app.appScope,
                work = app.dispatchers.default,
                words = context::getString,
            ),
            // 1.0.0 part G (S18, G 216): the added currencies, for the chip row.
            currencies = app.currencies.open,
            // 1.0.0 part I (S21 passes them through; the Add income form is S22's).
            income = route.income,
            day = route.day,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    AddExpensePhotoLaunchers(state.launch, viewModel::onEvent)
    val thumbnail = rememberFormThumbnail(state.photoName)
    val once = rememberNavigateOnce()
    val addedId = state.addedId
    LaunchedEffect(addedId) {
        if (addedId != null && navController.isCurrent(entry)) {
            // 1.0.0 part F4 (S15, spec-F.md b9): a photo Keep this photo could not keep is told on Expense added.
            navController.navigate(ExpenseAdded(addedId, photoNotKept = state.photoNotKept, phoneFull = state.photoPhoneFull)) {
                popUpTo<AddExpense> { inclusive = true }
            }
        }
    }
    AddExpenseScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                AddExpenseEvent.Back -> navController.leave(entry)
                // Split it for the typed expense; Add expense stays under it and leaves with Split. Sorted.'s Done.
                AddExpenseEvent.Next -> viewModel.splitDraft()?.let { draft ->
                    once { navController.navigate(SplitTyped(draft.encode())) { launchSingleTop = true } }
                }
                else -> viewModel.onEvent(event)
            }
        },
        thumbnail = thumbnail,
    )
}

/**
 * Starts the phone's camera app or Android's photo picker for Add expense when [launch] asks (1.0.0 part F, spec-F.md
 * b4), and hands their answers to [onEvent]. The camera writes into the form's empty cache file through
 * `PhotoFileProvider`; the app asks for no camera permission. When no camera app answers, the picker opens instead,
 * with no message. A picker that cannot open changes nothing.
 */
@Composable
private fun AddExpensePhotoLaunchers(launch: PhotoLaunch?, onEvent: (AddExpenseEvent) -> Unit) {
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        onEvent(AddExpenseEvent.PhotoTaken(taken))
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        onEvent(AddExpenseEvent.PhotoPicked(uri?.toString()))
    }
    LaunchedEffect(launch) {
        when (launch) {
            is PhotoLaunch.Camera -> {
                onEvent(AddExpenseEvent.PhotoLaunched)
                try {
                    camera.launch(Uri.parse(launch.uri))
                } catch (_: ActivityNotFoundException) {
                    onEvent(AddExpenseEvent.CameraNotFound)
                }
            }
            PhotoLaunch.Picker -> {
                onEvent(AddExpenseEvent.PhotoLaunched)
                try {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                } catch (_: ActivityNotFoundException) {
                    // Nothing can pick a photo on this phone: the form stays as it was.
                }
            }
            null -> Unit
        }
    }
}

/** The thumbnail's longest side in pixels: the 44dp square at the densest screens, with room for the centre crop. */
private const val THUMB_LONG_SIDE = 400

/** The form's photo [name] decoded small and upright for the photo row, off the main thread; null while it decodes. */
@Composable
private fun rememberFormThumbnail(name: String?): ImageBitmap? {
    val app = (LocalContext.current.applicationContext as ExpensesApplication).container
    val thumbnail by produceState<ImageBitmap?>(initialValue = null, name) {
        value = null
        if (name == null) return@produceState
        value = withContext(app.dispatchers.io) {
            app.photoFiles.cacheFile(name)?.let { PhotoImage.decodeUpright(it, THUMB_LONG_SIDE) }?.asImageBitmap()
        }
    }
    return thumbnail
}

/** Back to Home after Expense added, removing the screens above it; when Home is not on the stack, back once. */
private fun NavController.backToHome() {
    if (!popBackStack<Home>(inclusive = false)) popBackStack()
}
