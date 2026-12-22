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
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PayBackHint
import com.expenses.app.lend.PayBackResult
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Review payments and money borrowed (1.0.0 part E2, build/keep/v1.0.0/spec-E.md b6, b7, b9; E 113, E 123; step S12): the
 * card's hint, "Lent" opening Lent or paid back, a paid-back card counted as decided and listed as "Paid back 1", and
 * Undo taking it back as "Not a repayment" does.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ReviewPaymentsPayBackTest {
    private val test = TestDatabase()
    private val repo = test.expenses
    private val folder: File = Files.createTempDirectory("review-pay-back").toFile()
    private val viewModels = ClearedViewModels()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
        folder.deleteRecursively()
    }

    private fun TestScope.store(): ReviewSessionStore =
        ReviewSessionStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "review.preferences_pb") })

    /** One visit of the screen on [store] (one store per file: a new ViewModel on it is the screen opened again). */
    private fun TestScope.viewModel(store: ReviewSessionStore = store()): ReviewPaymentsViewModel {
        val vm = viewModels.keep { ReviewPaymentsViewModel(repo, test.clock, store, backgroundScope, loans = test.loans) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun waiting(amountMinor: Long, at: Instant, to: String = "Payee $amountMinor"): Long = repo.insert(
        Expense(
            amountMinor = amountMinor, direction = Direction.DEBIT, counterparty = to, category = Category.OTHER,
            occurredAt = at, source = ExpenseSource.SMS, status = ExpenseStatus.DETECTED, paidWith = PaidWith.UPI, smsReceivedAt = at,
        ),
    )

    private suspend fun borrowFromSneha(): Long =
        test.loans.addLoan(PersonChoice.Typed("Sneha Rao"), 300_000, LocalDate.of(2026, 11, 2), null, LoanDirection.BORROWED)!!

    private suspend fun ReviewPaymentsViewModel.awaitReviewing(cardId: Long): ReviewPaymentsUiState.Reviewing =
        state.first { it is ReviewPaymentsUiState.Reviewing && it.card.id == cardId } as ReviewPaymentsUiState.Reviewing

    @Test fun theCardCarriesTheHintOnlyWhileSomethingBorrowedIsOpen() = runTest {
        val a = waiting(300_000, nov(9), to = "Sneha Rao")
        val vm = viewModel()
        assertNull(vm.awaitReviewing(a).card.payBack)

        borrowFromSneha()
        val card = (vm.state.first { (it as? ReviewPaymentsUiState.Reviewing)?.card?.payBack != null } as ReviewPaymentsUiState.Reviewing).card
        assertEquals(PayBackHint.BorrowedOn(300_000, "Sneha", LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 16)), card.payBack?.hint)
        // The footer's middle button opens Lent or paid back.
        assertTrue(card.lendEvent() is ReviewPaymentsEvent.PayBack)
    }

    @Test fun aPaidBackCardCountsAsDecidedAndUndoTakesItBackWithoutAsking() = runTest {
        val loan = borrowFromSneha()
        val a = waiting(300_000, nov(9), to = "Sneha Rao")
        val b = waiting(45_000, nov(10))
        val vm = viewModel()
        assertNotNull(vm.awaitReviewing(a).card.payBack)

        // Opening Lent or paid back decides nothing: the card stays until the payment is marked.
        vm.onEvent(ReviewPaymentsEvent.PayBack(a))
        assertEquals(1, vm.awaitReviewing(a).position)

        assertTrue(test.loans.repayFromDebit(a, loan, null) is PayBackResult.Done)
        val next = vm.awaitReviewing(b)
        assertEquals(2, next.position)
        assertTrue(next.canUndo)

        vm.onEvent(ReviewPaymentsEvent.Undo)
        val back = vm.awaitReviewing(a)
        assertEquals(1, back.position)
        repo.observe(a).first { it?.expense?.status == ExpenseStatus.DETECTED }
        assertTrue(test.db.lendDao().repayments().isEmpty())
        // The loan is open again, so the card offers paying back again.
        assertNotNull(vm.state.first { (it as? ReviewPaymentsUiState.Reviewing)?.card?.payBack != null })
    }

    @Test fun allSortedListsThePaidBackPaymentApart() = runTest {
        val loan = borrowFromSneha()
        val a = waiting(300_000, nov(9), to = "Sneha Rao")
        val b = waiting(45_000, nov(10))
        val vm = viewModel()
        vm.awaitReviewing(a)
        vm.onEvent(ReviewPaymentsEvent.PayBack(a))
        test.loans.repayFromDebit(a, loan, null)
        vm.awaitReviewing(b)
        vm.onEvent(ReviewPaymentsEvent.Decide(b, ReviewDecision.Add))

        val sorted = vm.state.first { it is ReviewPaymentsUiState.Sorted } as ReviewPaymentsUiState.Sorted
        assertEquals(1, sorted.addedCount)
        assertEquals(45_000L, sorted.addedMinor)
        assertEquals(0, sorted.ignoredCount)
        assertEquals(0, sorted.lentCount)
        assertEquals(1, sorted.paidBackCount)
        assertEquals(2, sorted.sortedCount)
    }

    @Test fun thePaidBackDecisionIsKeptWhenTheScreenOpensAgain() = runTest {
        val loan = borrowFromSneha()
        val a = waiting(300_000, nov(9), to = "Sneha Rao")
        val b = waiting(45_000, nov(10))
        val store = store()
        val first = viewModel(store)
        first.awaitReviewing(a)
        first.onEvent(ReviewPaymentsEvent.PayBack(a))
        test.loans.repayFromDebit(a, loan, null)
        first.awaitReviewing(b)
        first.onEvent(ReviewPaymentsEvent.Decide(b, ReviewDecision.Ignore))
        first.state.first { it is ReviewPaymentsUiState.Sorted }

        val again = viewModel(store)
        val sorted = again.state.first { it is ReviewPaymentsUiState.Sorted } as ReviewPaymentsUiState.Sorted
        assertEquals(1, sorted.paidBackCount)
        assertEquals(1, sorted.ignoredCount)
    }
}
