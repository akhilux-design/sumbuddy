package com.expenses.app.ui.screens.review

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.data.settings.ReviewSessionStore
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ReviewPaymentsViewModelTest {
    private val test = TestDatabase()
    private val repo = test.expenses
    private val folder: File = Files.createTempDirectory("review").toFile()

    /** Cleared before Main is reset, so no ViewModel's reads go on into the next test. */
    private val viewModels = ClearedViewModels()

    /** Main is one thread that also runs the test, as in the app; see [ReviewPaymentsViewModelRunTest]. */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        test.close()
        folder.deleteRecursively()
    }

    /** A ViewModel with a run of its own, written in the test's background. */
    private fun TestScope.viewModel(): ReviewPaymentsViewModel {
        val store = ReviewSessionStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "review.preferences_pb") })
        return viewModels.keep { ReviewPaymentsViewModel(repo, test.clock, store, backgroundScope) }
    }

    /** Does [event], and lets Main show what it changed before the next. */
    private fun ReviewPaymentsViewModel.does(event: ReviewPaymentsEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    private fun debit(amountMinor: Long, at: Instant, category: Category = Category.FOOD, direction: Direction = Direction.DEBIT) =
        Expense(
            amountMinor = amountMinor,
            direction = direction,
            counterparty = "Shop $amountMinor",
            category = category,
            occurredAt = at,
            source = ExpenseSource.SMS,
            status = if (direction == Direction.DEBIT) ExpenseStatus.DETECTED else ExpenseStatus.ADDED,
            paidWith = PaidWith.UPI,
            smsReceivedAt = at,
        )

    private suspend fun ReviewPaymentsViewModel.awaitReviewing(cardId: Long): ReviewPaymentsUiState.Reviewing =
        state.first { it is ReviewPaymentsUiState.Reviewing && it.card.id == cardId } as ReviewPaymentsUiState.Reviewing

    private suspend fun awaitStatus(id: Long, status: ExpenseStatus) {
        repo.observe(id).first { it?.expense?.status == status }
    }

    @Test fun swipesUndoAndAddAll() = runTest {
        val a = repo.insert(debit(10_000, nov(9), Category.FOOD))
        val b = repo.insert(debit(20_000, nov(10), Category.TRAVEL))
        val c = repo.insert(debit(30_000, nov(11), Category.FOOD))
        repo.insert(debit(99_000, nov(8), direction = Direction.CREDIT))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }

        // Oldest first; money in is not in the stack.
        var shown = vm.awaitReviewing(a)
        assertEquals(1, shown.position)
        assertEquals(3, shown.total)
        assertEquals(2, shown.cardsBehind)
        assertFalse(shown.canUndo)

        vm.does(ReviewPaymentsEvent.Decide(a, ReviewDecision.Add))
        shown = vm.awaitReviewing(b)
        assertEquals(2, shown.position)
        assertEquals(3, shown.total)
        assertTrue(shown.canUndo)
        awaitStatus(a, ExpenseStatus.ADDED)

        vm.does(ReviewPaymentsEvent.Decide(b, ReviewDecision.Ignore))
        shown = vm.awaitReviewing(c)
        assertEquals(3, shown.position)
        assertEquals(0, shown.cardsBehind)
        awaitStatus(b, ExpenseStatus.IGNORED)

        // Undo takes back the ignore only.
        vm.does(ReviewPaymentsEvent.Undo)
        shown = vm.awaitReviewing(b)
        assertEquals(2, shown.position)
        awaitStatus(b, ExpenseStatus.DETECTED)
        assertEquals(ExpenseStatus.ADDED, repo.get(a)!!.status)

        // Add all: the sheet sums up what is left, by category in Choose category order.
        vm.does(ReviewPaymentsEvent.OpenAddAll)
        val sheet = (vm.state.first { (it as? ReviewPaymentsUiState.Reviewing)?.addAll != null } as ReviewPaymentsUiState.Reviewing).addAll!!
        assertEquals(2, sheet.count)
        assertEquals(50_000L, sheet.totalMinor)
        assertEquals(listOf(Category.FOOD, Category.TRAVEL), sheet.byCategory.map { it.category })

        vm.does(ReviewPaymentsEvent.ConfirmAddAll)
        val sorted = vm.state.first { it is ReviewPaymentsUiState.Sorted } as ReviewPaymentsUiState.Sorted
        assertEquals(3, sorted.addedCount)
        assertEquals(0, sorted.ignoredCount)
        assertEquals(60_000L, sorted.addedMinor)
        assertEquals(YearMonth.of(2026, 11), sorted.month)
        assertTrue(sorted.addedAllInMonth)
        awaitStatus(c, ExpenseStatus.ADDED)
        // The month so far follows the database: all three are November spending now.
        vm.state.first { (it as? ReviewPaymentsUiState.Sorted)?.monthTotalMinor == 60_000L }

        // Undo on All sorted puts every payment of Add all back to waiting, and only those.
        vm.does(ReviewPaymentsEvent.Undo)
        shown = vm.awaitReviewing(b)
        assertEquals(2, shown.position)
        assertEquals(3, shown.total)
        awaitStatus(b, ExpenseStatus.DETECTED)
        awaitStatus(c, ExpenseStatus.DETECTED)
        assertEquals(ExpenseStatus.ADDED, repo.get(a)!!.status)
    }

    @Test fun allSortedLeavesACardBillPaymentOutOfTheAmountAndCountsItInWords() = runTest {
        val swiggy = repo.insert(debit(45_000, nov(9), Category.FOOD))
        val cred = repo.insert(debit(2_430_000, nov(10), Category.CARD_BILL))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }

        vm.awaitReviewing(swiggy)
        vm.does(ReviewPaymentsEvent.Decide(swiggy, ReviewDecision.Add))
        vm.awaitReviewing(cred)
        vm.does(ReviewPaymentsEvent.Decide(cred, ReviewDecision.Add))

        val sorted = vm.state.first { it is ReviewPaymentsUiState.Sorted } as ReviewPaymentsUiState.Sorted
        assertEquals(2, sorted.addedCount)
        assertEquals(45_000L, sorted.addedMinor)
        assertEquals(1, sorted.notCountedCount)
        assertEquals(1, sorted.countedCount)
        // The same as November so far, which leaves the card bill out too.
        awaitStatus(cred, ExpenseStatus.ADDED)
        vm.state.first { (it as? ReviewPaymentsUiState.Sorted)?.monthTotalMinor == 45_000L }
    }

    /**
     * W4 review (BW4-4): manual mode with no SMS access and payment notifications on (A 17's "Review all N"): every
     * payment of the run came from a notification, and All sorted says so; a run with an SMS too counts them apart.
     */
    @Test fun allSortedKnowsHowManyCameFromANotification() = runTest {
        val googlePay = "com.google.android.apps.nbu.paisa.user"
        val a = repo.insert(debit(10_000, nov(9)).copy(notificationApp = googlePay, smsSender = googlePay))
        val b = repo.insert(debit(20_000, nov(10)).copy(notificationApp = googlePay, smsSender = googlePay))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }

        vm.awaitReviewing(a)
        vm.does(ReviewPaymentsEvent.Decide(a, ReviewDecision.Add))
        vm.awaitReviewing(b)
        vm.does(ReviewPaymentsEvent.Decide(b, ReviewDecision.Ignore))
        var sorted = vm.state.first { it is ReviewPaymentsUiState.Sorted } as ReviewPaymentsUiState.Sorted
        assertEquals(2, sorted.sortedCount)
        assertEquals(2, sorted.notificationCount)

        // An SMS arrives and is decided in the same run: one of two came from a notification.
        vm.does(ReviewPaymentsEvent.Undo)
        vm.awaitReviewing(b)
        awaitStatus(b, ExpenseStatus.DETECTED)
        val sms = repo.insert(debit(30_000, nov(11)))
        vm.does(ReviewPaymentsEvent.Decide(b, ReviewDecision.Ignore))
        vm.awaitReviewing(sms)
        vm.does(ReviewPaymentsEvent.Decide(sms, ReviewDecision.Add))
        sorted = vm.state.first { it is ReviewPaymentsUiState.Sorted } as ReviewPaymentsUiState.Sorted
        assertEquals(3, sorted.sortedCount)
        assertEquals(2, sorted.notificationCount)
    }

    @Test fun anSmsOnlyRunCountsNoNotification() = runTest {
        val a = repo.insert(debit(10_000, nov(9)))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }
        vm.awaitReviewing(a)

        vm.does(ReviewPaymentsEvent.Decide(a, ReviewDecision.Add))

        assertEquals(0, (vm.state.first { it is ReviewPaymentsUiState.Sorted } as ReviewPaymentsUiState.Sorted).notificationCount)
    }

    @Test fun nothingWaitingLetsTheScreenLeave() = runTest {
        repo.insert(debit(99_000, nov(8), direction = Direction.CREDIT))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }

        assertEquals(ReviewPaymentsUiState.NothingWaiting, vm.state.first { it != ReviewPaymentsUiState.Loading })
    }

    @Test fun aPaymentUndoneHereAndThenDecidedElsewhereDoesNotComeBack() = runTest {
        val a = repo.insert(debit(10_000, nov(9)))
        val b = repo.insert(debit(20_000, nov(10)))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }
        vm.awaitReviewing(a)

        vm.does(ReviewPaymentsEvent.Decide(a, ReviewDecision.Ignore))
        vm.awaitReviewing(b)
        awaitStatus(a, ExpenseStatus.IGNORED)
        vm.does(ReviewPaymentsEvent.Undo)
        vm.awaitReviewing(a)
        awaitStatus(a, ExpenseStatus.DETECTED)
        // The stack shows it before the list says it waits again. Counted only once the list was read after the write, as
        // it was long before a person could add the payment elsewhere.
        repo.insert(debit(30_000, nov(11)))
        vm.state.first { (it as? ReviewPaymentsUiState.Reviewing)?.total == 3 }

        // Added from another screen (Split it instead, then Add to expenses).
        repo.addWaiting(listOf(a))
        val shown = vm.awaitReviewing(b)
        assertEquals(1, shown.position)
        assertEquals(2, shown.total)
        vm.does(ReviewPaymentsEvent.OpenAddAll)
        val sheet = (vm.state.first { (it as? ReviewPaymentsUiState.Reviewing)?.addAll != null } as ReviewPaymentsUiState.Reviewing).addAll!!
        assertEquals(2, sheet.count)
        assertEquals(50_000L, sheet.totalMinor)
    }

    @Test fun anUndoThatBringsNothingBackLetsTheScreenLeave() = runTest {
        val a = repo.insert(debit(10_000, nov(9)))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }
        vm.awaitReviewing(a)

        vm.does(ReviewPaymentsEvent.Decide(a, ReviewDecision.Add))
        vm.state.first { it is ReviewPaymentsUiState.Sorted }
        awaitStatus(a, ExpenseStatus.ADDED)
        // The payment is deleted meanwhile (a scan restarted from a later day), so Undo has nothing to put back.
        repo.delete(a)
        vm.does(ReviewPaymentsEvent.Undo)

        assertEquals(ReviewPaymentsUiState.NothingWaiting, vm.state.first { it == ReviewPaymentsUiState.NothingWaiting })
    }

    @Test fun cancelClosesTheSheetWithoutAdding() = runTest {
        val a = repo.insert(debit(10_000, nov(9)))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }
        vm.awaitReviewing(a)

        vm.does(ReviewPaymentsEvent.OpenAddAll)
        vm.state.first { (it as? ReviewPaymentsUiState.Reviewing)?.addAll != null }
        vm.does(ReviewPaymentsEvent.CancelAddAll)
        val shown = vm.state.first { (it as? ReviewPaymentsUiState.Reviewing)?.addAll == null } as ReviewPaymentsUiState.Reviewing

        assertEquals(a, shown.card.id)
        assertEquals(ExpenseStatus.DETECTED, repo.get(a)!!.status)
    }
}
