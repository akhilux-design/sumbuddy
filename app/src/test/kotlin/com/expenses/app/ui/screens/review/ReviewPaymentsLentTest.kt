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
import com.expenses.app.lend.PersonChoice
import com.expenses.parser.Direction
import java.io.File
import java.nio.file.Files
import java.time.Instant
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * "Lent" on Review payments (design/spec/screens/02-everyday 34, 252; spec b3 5): a lent card counts as decided, All
 * sorted says "Lent 1", and Undo takes the loan back without asking so the payment waits again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ReviewPaymentsLentTest {
    private val test = TestDatabase()
    private val repo = test.expenses
    private val folder: File = Files.createTempDirectory("review-lent").toFile()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    /** The database first: its last reads go on into Main, which must not be taken back meanwhile. */
    @After fun tearDown() {
        test.close()
        Dispatchers.resetMain()
        folder.deleteRecursively()
    }

    private fun TestScope.viewModel(): ReviewPaymentsViewModel {
        val store = ReviewSessionStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "review.preferences_pb") })
        val vm = ReviewPaymentsViewModel(repo, test.clock, store, backgroundScope, loans = test.loans)
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun waiting(amountMinor: Long, at: Instant, category: Category = Category.OTHER): Long = repo.insert(
        Expense(
            amountMinor = amountMinor, direction = Direction.DEBIT, counterparty = "Payee $amountMinor", category = category,
            occurredAt = at, source = ExpenseSource.SMS, status = ExpenseStatus.DETECTED, paidWith = PaidWith.UPI, smsReceivedAt = at,
        ),
    )

    private suspend fun ReviewPaymentsViewModel.awaitReviewing(cardId: Long): ReviewPaymentsUiState.Reviewing =
        state.first { it is ReviewPaymentsUiState.Reviewing && it.card.id == cardId } as ReviewPaymentsUiState.Reviewing

    @Test fun aLentCardCountsAsDecidedAndUndoPutsItBackWithoutTheLoan() = runTest {
        val a = waiting(250_000, nov(9))
        val b = waiting(45_000, nov(10))
        val vm = viewModel()
        assertTrue(vm.awaitReviewing(a).card.lendable)

        // "Lent" alone decides nothing: the card stays until the payment is lent.
        vm.onEvent(ReviewPaymentsEvent.Lend(a))
        assertEquals(1, vm.awaitReviewing(a).position)

        test.loans.lendPayment(a, PersonChoice.Typed("Priya"), null)
        val next = vm.awaitReviewing(b)
        assertEquals(2, next.position)
        assertEquals(2, next.total)
        assertTrue(next.canUndo)

        vm.onEvent(ReviewPaymentsEvent.Undo)
        val back = vm.awaitReviewing(a)
        assertEquals(1, back.position)
        // Drawn as waiting at once: its footer offers "Lent" again.
        assertTrue(back.card.lendable)
        repo.observe(a).first { it?.expense?.status == ExpenseStatus.DETECTED }
        assertNull(test.db.lendDao().loanOfPayment(a))
        assertTrue(test.db.lendDao().people().isEmpty())
    }

    @Test fun allSortedCountsTheLentPaymentApart() = runTest {
        val a = waiting(250_000, nov(9))
        val b = waiting(45_000, nov(10), Category.FOOD)
        val vm = viewModel()
        vm.awaitReviewing(a)
        vm.onEvent(ReviewPaymentsEvent.Lend(a))
        test.loans.lendPayment(a, PersonChoice.Typed("Priya"), null)
        vm.awaitReviewing(b)
        vm.onEvent(ReviewPaymentsEvent.Decide(b, ReviewDecision.Add))

        val sorted = vm.state.first { it is ReviewPaymentsUiState.Sorted } as ReviewPaymentsUiState.Sorted
        assertEquals(1, sorted.addedCount)
        assertEquals(45_000L, sorted.addedMinor)
        assertEquals(0, sorted.ignoredCount)
        assertEquals(1, sorted.lentCount)
        assertEquals(2, sorted.sortedCount)

        // Undo on All sorted takes back the last decision (the Add), then the lent one.
        vm.onEvent(ReviewPaymentsEvent.Undo)
        vm.awaitReviewing(b)
        vm.onEvent(ReviewPaymentsEvent.Undo)
        vm.awaitReviewing(a)
        repo.observe(a).first { it?.expense?.status == ExpenseStatus.DETECTED }
    }

    @Test fun aLoanTakenBackElsewhereMakesTheCardWaitAgain() = runTest {
        val a = waiting(250_000, nov(9))
        val b = waiting(45_000, nov(10))
        val vm = viewModel()
        vm.awaitReviewing(a)
        vm.onEvent(ReviewPaymentsEvent.Lend(a))
        test.loans.lendPayment(a, PersonChoice.Typed("Priya"), null)
        vm.awaitReviewing(b)

        // Undo on Lent (result): the payment waits again, so it is a card again, not a decision.
        test.loans.deleteLoanOfPayment(a)
        val again = vm.awaitReviewing(a)
        assertEquals(1, again.position)
        assertFalse(again.canUndo)
    }

    @Test fun aCardBillPaymentHasNoLent() = runTest {
        val bill = waiting(2_430_000, nov(9), Category.CARD_BILL)
        assertFalse(viewModel().awaitReviewing(bill).card.lendable)
    }

    @Test fun withoutLendingTheFooterHasNoLent() = runTest {
        val a = waiting(250_000, nov(9))
        val store = ReviewSessionStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "plain.preferences_pb") })
        val vm = ReviewPaymentsViewModel(repo, test.clock, store, backgroundScope)
        backgroundScope.launch { vm.state.collect {} }
        assertFalse(vm.awaitReviewing(a).card.lendable)
    }
}
