package com.expenses.app.ui.screens.lend

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.lend.ExtraAnswer
import com.expenses.app.lend.LoanDirection
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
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
 * 1.0.0 part E3 (S13a; build/keep/v1.0.0/spec-E.md b10, E 142 to E 145, E 149): Add a loan and Edit loan with a side, on
 * the database: the toggle, "Came into your bank?", the locked side, the read-only amount, the person listed first, and
 * the questions of "Delete loan". Today is 16 Nov 2026.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LoanFormSideViewModelTest {
    private val test = TestDatabase()
    private val loans = test.loans
    private val viewModels = ClearedViewModels()
    private val november = YearMonth.of(2026, 11)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
    }

    private fun TestScope.add(side: LoanDirection, personId: Long? = null, saved: SavedStateHandle = SavedStateHandle()): AddLoanViewModel {
        val vm = viewModels.keep { AddLoanViewModel(personId, loans, test.clock, saved, initialSide = side) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun AddLoanViewModel.shown(check: (AddLoanUiState.Form) -> Boolean = { true }): AddLoanUiState.Form =
        state.first { it is AddLoanUiState.Form && check(it) } as AddLoanUiState.Form

    private fun TestScope.edit(loanId: Long): EditLoanViewModel {
        val vm = viewModels.keep { EditLoanViewModel(loanId, loans, test.clock, SavedStateHandle()) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun EditLoanViewModel.form(check: (EditLoanUiState.Form) -> Boolean = { true }): EditLoanUiState.Form =
        state.first { it is EditLoanUiState.Form && check(it) } as EditLoanUiState.Form

    // ---- Add a loan (E 142, E 143) ----

    @Test fun addALoanOpensOnTheSideItWasOpenedFromAndWritesThatSide() = runTest {
        test.writeBorrowedSample()
        val vm = add(LoanDirection.BORROWED)
        val shown = vm.shown()
        assertEquals(LoanDirection.BORROWED, shown.form.direction)
        assertEquals(SideSwitch.Open, shown.form.side)
        // People borrowed from before, latest loan first (b5), with what is still to give back to each.
        assertEquals(listOf("Rahul", "Sneha", "Vikram"), shown.form.picker.rows.take(3).map { it.name })
        assertEquals(
            listOf(PickerLine.StillToGiveBack(100_000), PickerLine.StillToGiveBack(300_000), PickerLine.GaveBack),
            shown.form.picker.rows.take(3).map { it.line },
        )
        vm.onEvent(LoanFormEvent.AmountChanged("600"))
        vm.onEvent(LoanFormEvent.QueryChanged("Meera"))
        vm.onEvent(LoanFormEvent.NewPersonPicked)
        vm.onEvent(LoanFormEvent.Submit)
        val added = (vm.state.first { it is AddLoanUiState.Added } as AddLoanUiState.Added).loanId
        assertEquals(LoanDirection.BORROWED, loans.observeLoan(added).first()!!.loan.direction)
    }

    /**
     * W14 review (BW14a-12): with US dollars open, someone the person still owes rupees is "Borrowed from before", not
     * "Gave back everything"; Vikram, whose rupees went back, still is.
     */
    @Test fun gaveBackEverythingMeansInEveryCurrency() = runTest {
        test.writeBorrowedSample()
        val dollars = flowOf(OpenCurrency("USD", setOf(Expense.INR, "USD")))
        val vm = viewModels.keep {
            AddLoanViewModel(null, loans, test.clock, openCurrency = dollars, initialSide = LoanDirection.BORROWED)
        }
        backgroundScope.launch { vm.state.collect {} }
        val lines = vm.shown().form.picker.rows.take(3).associate { it.name to it.line }
        assertEquals(
            mapOf("Rahul" to PickerLine.BorrowedBefore, "Sneha" to PickerLine.BorrowedBefore, "Vikram" to PickerLine.GaveBack),
            lines,
        )
    }

    @Test fun theToggleMovesTheFormToTheOtherSideAndKeepsWhatWasTyped() = runTest {
        test.writeBorrowedSample()
        val vm = add(LoanDirection.LENT)
        assertEquals(LoanDirection.LENT, vm.shown().form.direction)
        vm.onEvent(LoanFormEvent.AmountChanged("1500"))
        vm.onEvent(LoanFormEvent.Side(LoanDirection.BORROWED))
        val shown = vm.shown { it.form.direction == LoanDirection.BORROWED }
        assertEquals("1500", shown.form.amountText)
        assertEquals(PickerLine.StillToGiveBack(100_000), shown.form.picker.rows.first().line)
    }

    @Test fun cameIntoYourBankListsRecentMoneyInNotLinkedOnTheBorrowedSideOnly() = runTest {
        test.writeBorrowedSample()
        val recent = test.smsLine(200_000, Direction.CREDIT, "Ankit Jain", nov(15, 10), null, ExpenseStatus.ADDED, smsId = 701)
        // Older than 30 days: not listed.
        test.smsLine(90_000, Direction.CREDIT, "Old friend", nov(15, 10).minusSeconds(40L * 24 * 3600), null, ExpenseStatus.ADDED, smsId = 702)
        val lent = add(LoanDirection.LENT).shown()
        assertFalse(lent.showsMoneyIn)

        val vm = add(LoanDirection.BORROWED)
        val shown = vm.shown { it.moneyIn.isNotEmpty() }
        assertTrue(shown.showsMoneyIn)
        // Sneha's money in is already a loan, and the money in that paid Rahul back is linked to his loan.
        assertEquals(listOf(recent), shown.moneyIn.map { it.expenseId })
        assertEquals(MoneyInRow(recent, "Ankit Jain", LocalDate.of(2026, 11, 15), 200_000, "INR", null, com.expenses.app.data.model.PaidWith.UPI), shown.moneyIn.single())

        vm.onEvent(LoanFormEvent.OpenMoneyIn)
        assertTrue(vm.shown { it.pickingMoneyIn }.pickingMoneyIn)
        vm.onEvent(LoanFormEvent.MoneyInPicked(recent))
        assertEquals(AddLoanUiState.OpenBorrow(recent), vm.state.first { it is AddLoanUiState.OpenBorrow })
    }

    @Test fun moneyInCannotBeOpenedOnTheLentSide() = runTest {
        test.writeBorrowedSample()
        test.smsLine(200_000, Direction.CREDIT, "Ankit Jain", nov(15, 10), null, ExpenseStatus.ADDED, smsId = 701)
        val vm = add(LoanDirection.LENT)
        vm.shown { it.moneyIn.isNotEmpty() }
        vm.onEvent(LoanFormEvent.OpenMoneyIn)
        assertFalse(vm.shown().pickingMoneyIn)
    }

    // ---- Edit loan (E 144, E 145, E 149) ----

    @Test fun aLoanByHandCanMoveToTheOtherSide() = runTest {
        val sample = test.writeLentSample()
        val vm = edit(sample.concert)
        assertEquals(SideSwitch.Open, vm.form().form.side)
        vm.onEvent(LoanFormEvent.Side(LoanDirection.BORROWED))
        assertTrue(vm.form { it.form.direction == LoanDirection.BORROWED }.form.borrowed)
        vm.onEvent(LoanFormEvent.Submit)
        vm.state.first { it == EditLoanUiState.Saved }
        assertEquals(LoanDirection.BORROWED, loans.observeLoan(sample.concert).first()!!.loan.direction)
    }

    @Test fun aRepaymentFromAPaymentLocksTheSide() = runTest {
        val sample = test.writeBorrowedSample()
        val vm = edit(sample.vikramLoan)
        val shown = vm.form()
        assertEquals(SideSwitch.Locked, shown.form.side)
        assertEquals(LoanDirection.BORROWED, shown.form.direction)
        assertNull(shown.fromPayment)
        vm.onEvent(LoanFormEvent.Side(LoanDirection.LENT))
        assertEquals(LoanDirection.BORROWED, vm.form().form.direction)
    }

    @Test fun editLoanListsTheLoansPersonFirstChosen() = runTest {
        val sample = test.writeBorrowedSample()
        val rows = edit(sample.vikramLoan).form().form.picker.rows
        assertEquals("Vikram", rows.first().name)
        assertTrue(rows.first().chosen)
        assertEquals(PickerLine.GaveBack, rows.first().line)
    }

    @Test fun belowWhatWasGivenBackIsWordedForBorrowed() = runTest {
        val sample = test.writeBorrowedSample()
        val vm = edit(sample.vikramLoan)
        vm.form()
        vm.onEvent(LoanFormEvent.AmountChanged("1000"))
        vm.onEvent(LoanFormEvent.Submit)
        assertEquals(AmountError.BelowBack("Vikram", 150_000, borrowed = true), vm.form { it.form.amountError != null }.form.amountError)
    }

    @Test fun aLoanFromMoneyInHasNoToggleItsAmountFromTheMoneyInAndAsksNotBorrowed() = runTest {
        val sample = test.writeBorrowedSample()
        val vm = edit(sample.snehaLoan)
        val shown = vm.form()
        assertEquals(SideSwitch.Hidden, shown.form.side)
        assertTrue(shown.fromPayment!!.borrowed)
        assertEquals(300_000L, shown.fromPayment!!.amountMinor)
        vm.onEvent(LoanFormEvent.Delete)
        assertEquals(DeleteQuestion.NotBorrowed("Sneha", 300_000, 0, 0), vm.form { it.deleting != null }.deleting)
    }

    @Test fun deletingABorrowedLoanByHandSaysWhatHappensToThePaymentItWasGivenBackWith() = runTest {
        val sample = test.writeBorrowedSample()
        val vm = edit(sample.vikramLoan)
        vm.form()
        vm.onEvent(LoanFormEvent.Delete)
        assertEquals(
            DeleteQuestion.ByHand(
                friend = "Vikram",
                amountMinor = 150_000,
                lentOn = LocalDate.of(2026, 10, 25),
                repayments = 1,
                borrowed = true,
                payment = RepaymentPayment(150_000, "Vikram Shah", november, ExpenseStatus.ADDED),
                payments = 1,
            ),
            vm.form { it.deleting != null }.deleting,
        )
    }

    @Test fun theLentExtraOfAPayingBackPaymentStaysLentWithItsAmountReadOnly() = runTest {
        val sample = test.writeBorrowedSample()
        val payment = test.paySneha(400_000, sample.snehaLoan, ExtraAnswer.LEND_IT)
        val extra = test.db.lendDao().loans().single { it.fromDebitId == payment }
        val vm = edit(extra.id)
        val shown = vm.form()
        assertEquals(SideSwitch.Hidden, shown.form.side)
        assertEquals("Sneha", shown.fromPayment!!.staysLentWith)
        assertTrue(shown.fromPayment!!.source is LoanSource.PaidBackRest)
        vm.onEvent(LoanFormEvent.Delete)
        val question = vm.form { it.deleting != null }.deleting as DeleteQuestion.ByHand
        assertTrue(question.paidBackRest)
        assertFalse(question.borrowed)
    }

    @Test fun aLentLoanByHandStillAsksDeleteThisLoan() = runTest {
        val sample = test.writeLentSample()
        val vm = edit(sample.concert)
        vm.form()
        vm.onEvent(LoanFormEvent.Delete)
        assertEquals(
            DeleteQuestion.ByHand("Rahul", 150_000, LocalDate.of(2026, 11, 14), 0),
            vm.form { it.deleting != null }.deleting,
        )
        assertEquals(LoanDirection.LENT, loans.observeLoan(sample.concert).first()!!.loan.direction)
    }
}
