package com.expenses.app.ui.screens.lend

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.lend.ExtraAnswer
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PayBackResult
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import java.time.LocalDate
import java.time.YearMonth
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Paid back (result) of a payment (1.0.0, build/keep/v1.0.0/spec-E.md E 119, E 120, b8, b9): what it says for a loan
 * given back in full, in part, over two loans and with the rest lent or not counted, and Undo putting the payment back
 * without asking. Today is 16 Nov 2026; Sneha Rao lent ₹3,000 on 2 Nov.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PaidBackViewModelTest {
    private val test = TestDatabase()
    private val loans = test.loans
    private val viewModels = ClearedViewModels()
    private val nov2 = LocalDate.of(2026, 11, 2)
    private val nov10 = LocalDate.of(2026, 11, 10)
    private var nextSms = 950L

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
    }

    private suspend fun debit(amount: Long, status: ExpenseStatus = ExpenseStatus.DETECTED): Long = test.expenses.insert(
        Expense(
            amountMinor = amount, direction = Direction.DEBIT, counterparty = "Sneha Rao", category = Category.OTHER,
            occurredAt = nov(16, 9, 12), source = ExpenseSource.SMS, status = status, paidWith = PaidWith.UPI, smsId = nextSms++,
            smsReceivedAt = nov(16, 9, 12), smsSender = "VM-HDFCBK", originalMessage = "Rs debited",
        ),
    )

    private suspend fun borrowed(amount: Long, day: LocalDate = nov2): Long =
        loans.addLoan(PersonChoice.Typed("Sneha Rao"), amount, day, null, LoanDirection.BORROWED)!!

    private suspend fun paid(amount: Long, loanId: Long, extra: ExtraAnswer? = null, status: ExpenseStatus = ExpenseStatus.DETECTED): Long {
        val id = debit(amount, status)
        assertTrue(loans.repayFromDebit(id, loanId, extra) is PayBackResult.Done)
        return id
    }

    private fun TestScope.open(debitId: Long): PaidBackViewModel {
        val vm = viewModels.keep { PaidBackViewModel(debitId, test.expenses, loans, test.clock) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun PaidBackViewModel.shown() = state.first { it is PaidBackUiState.Shown } as PaidBackUiState.Shown

    private val inFull = PaidBackUiState.Shown(
        friend = "Sneha",
        initial = "S",
        avatarColor = AvatarColor.Green,
        placedMinor = 300_000,
        allRepaid = true,
        line = RepaidLine.InFull(300_000, nov2),
        rest = null,
        stillToGiveMinor = 0,
        lentOutMinor = 0,
        paymentMinor = 300_000,
        month = YearMonth.of(2026, 11),
        today = LocalDate.of(2026, 11, 16),
    )

    @Test fun inFullSaysTheLoanIsGivenBackAndNothingIsStillToGiveBack() = runTest {
        val loanId = borrowed(300_000)

        assertEquals(inFull, open(paid(300_000, loanId)).shown())
    }

    @Test fun partSaysWhatIsStillToGiveBack() = runTest {
        val loanId = borrowed(300_000)

        assertEquals(
            inFull.copy(
                placedMinor = 200_000,
                allRepaid = false,
                line = RepaidLine.StillOut(100_000, 300_000, nov2),
                stillToGiveMinor = 100_000,
                paymentMinor = 200_000,
            ),
            open(paid(200_000, loanId)).shown(),
        )
    }

    @Test fun overTwoLoansSaysWhereEachPartWent() = runTest {
        val first = borrowed(300_000)
        borrowed(200_000, nov10)

        val shown = open(paid(400_000, first)).shown()

        assertEquals(RepaidLine.Spread(listOf(PartFace(300_000, nov2), PartFace(100_000, nov10))), shown.line)
        assertEquals(false, shown.allRepaid)
        assertEquals(400_000L, shown.placedMinor)
        assertEquals(100_000L, shown.stillToGiveMinor)
    }

    @Test fun theRestIsLentToTheLenderOrNotCountedAnywhere() = runTest {
        val first = borrowed(300_000)
        val lent = open(paid(400_000, first, ExtraAnswer.LEND_IT)).shown()

        assertEquals(PaidBackRest.Lent(100_000), lent.rest)
        assertEquals(100_000L, lent.lentOutMinor)
        assertEquals(400_000L, lent.paymentMinor)
        assertEquals(true, lent.allRepaid)

        val second = borrowed(300_000)
        val left = open(paid(400_000, second, ExtraAnswer.LEAVE_OUT)).shown()

        assertEquals(PaidBackRest.NotCounted(100_000), left.rest)
        assertEquals(0L, left.stillToGiveMinor)
        // The ₹1,000 lent from the first payment is still owed; this payment lent nothing.
        assertEquals(100_000L, left.lentOutMinor)
    }

    @Test fun undoPutsThePaymentBackWithoutAskingAndLeaves() = runTest {
        val loanId = borrowed(300_000)
        val id = paid(400_000, loanId, ExtraAnswer.LEND_IT, status = ExpenseStatus.ADDED)
        val vm = open(id)
        vm.shown()

        vm.onEvent(PaidBackEvent.Undo)

        assertEquals(PaidBackUiState.Undone, vm.state.first { it == PaidBackUiState.Undone })
        assertEquals(ExpenseStatus.ADDED, test.expenses.get(id)!!.status)
        assertTrue(test.db.lendDao().repaymentsOfCredit(id).isEmpty())
        assertTrue(test.db.lendDao().loans().none { it.fromDebitId == id })
    }

    @Test fun aPaymentTakenBackElsewhereIsGone() = runTest {
        val loanId = borrowed(300_000)
        val id = paid(300_000, loanId)
        val vm = open(id)
        vm.shown()

        loans.unmarkDebit(id)

        assertEquals(PaidBackUiState.Gone, vm.state.first { it == PaidBackUiState.Gone })
    }
}
