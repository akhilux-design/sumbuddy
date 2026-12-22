package com.expenses.app.ui.screens.lend

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.lend.ExtraAnswer
import com.expenses.app.lend.LendReminder
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.Overall
import com.expenses.app.ui.screens.family.ClearedViewModels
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 1.0.0 part E3 (S13a; build/keep/v1.0.0/spec-E.md E 128 to E 141, E 149, b10, b11, R5): the section's two sides, the
 * person page both ways, and the loan page of a borrowed loan, on the database. Today is 16 Nov 2026.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LentAndBorrowedViewModelTest {
    private val test = TestDatabase()
    private val viewModels = ClearedViewModels()
    private val november = YearMonth.of(2026, 11)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
    }

    private fun TestScope.section(savedState: SavedStateHandle = SavedStateHandle(), side: LoanDirection = LoanDirection.LENT): LentViewModel {
        val vm = viewModels.keep { LentViewModel(test.loans, test.clock, savedState, initialSide = side) }
        backgroundScope.launch { vm.state.collect {} }
        backgroundScope.launch { vm.side.collect {} }
        return vm
    }

    private suspend fun LentViewModel.shown(predicate: (LentUiState.Shown) -> Boolean = { true }): LentUiState.Shown =
        state.first { it is LentUiState.Shown && predicate(it) } as LentUiState.Shown

    private fun TestScope.person(personId: Long): LentPersonViewModel {
        val vm = viewModels.keep { LentPersonViewModel(personId, test.loans, test.clock) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun LentPersonViewModel.shown(predicate: (LentPersonUiState.Shown) -> Boolean = { true }): LentPersonUiState.Shown =
        state.first { it is LentPersonUiState.Shown && predicate(it) } as LentPersonUiState.Shown

    private fun TestScope.loan(loanId: Long): LoanViewModel {
        val vm = viewModels.keep { LoanViewModel(loanId, test.loans, test.clock, SavedStateHandle()) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun LoanViewModel.shown(predicate: (LoanUiState.Shown) -> Boolean = { true }): LoanUiState.Shown =
        state.first { it is LoanUiState.Shown && predicate(it) } as LoanUiState.Shown

    // ---- The section (E 128 to E 132) ----

    @Test fun theBorrowedSideHasItsOwnTotalsAndLendersNeverNettedWithTheLentSide() = runTest {
        test.writeBorrowedSample()
        val shown = section(side = LoanDirection.BORROWED).shown()
        assertEquals(LoanDirection.BORROWED, shown.side)
        assertEquals(400_000L, shown.stillOutMinor)
        assertEquals(2, shown.openPeople)
        assertEquals(550_000L, shown.lentInAllMinor)
        assertEquals(150_000L, shown.gotBackMinor)
        assertEquals(listOf("Sneha" to 300_000L, "Rahul" to 100_000L), shown.open.map { it.name to it.outMinor })
    }

    @Test fun theLentSideStaysWhatWasLentOnlyWithSomethingBorrowed() = runTest {
        test.writeBorrowedSample()
        val shown = section().shown()
        assertEquals(LoanDirection.LENT, shown.side)
        assertEquals(700_000L, shown.stillOutMinor)
        assertEquals(listOf("Rahul", "Priya"), shown.open.map { it.name })
    }

    @Test fun theToggleSwitchesTheSideInPlaceAndBackReturnsToIt() = runTest {
        test.writeBorrowedSample()
        val saved = SavedStateHandle()
        val vm = section(saved)
        vm.shown { it.side == LoanDirection.LENT }
        vm.onEvent(LentEvent.Side(LoanDirection.BORROWED))
        assertEquals(LoanDirection.BORROWED, vm.side.value)
        assertEquals(400_000L, vm.shown { it.side == LoanDirection.BORROWED }.stillOutMinor)
        // The section is rebuilt after Back from a person's page, or after Android stopped the app: it opens on Borrowed.
        val again = section(saved)
        assertEquals(LoanDirection.BORROWED, again.side.value)
        assertEquals(LoanDirection.BORROWED, again.shown().side)
    }

    @Test fun theChipChoiceServesBothSides() = runTest {
        test.writeBorrowedSample()
        val vm = section()
        vm.onEvent(LentEvent.Filter(LentFilter.All))
        vm.onEvent(LentEvent.Side(LoanDirection.BORROWED))
        val shown = vm.shown { it.side == LoanDirection.BORROWED }
        assertEquals(LentFilter.All, shown.filter)
        assertEquals(listOf("Vikram"), shown.repaid.map { it.name })
        assertEquals(LocalDate.of(2026, 11, 1), shown.repaid.single().repaidOn)
    }

    @Test fun nothingBorrowedIsTheBorrowedSidesEmptyCard() = runTest {
        test.writeLentSample()
        assertEquals(LentUiState.Empty(LoanDirection.BORROWED), section(side = LoanDirection.BORROWED).state.first { it is LentUiState.Empty })
    }

    // ---- The person page (E 133 to E 135; CL-1) ----

    @Test fun someoneOnlyBorrowedFromHasTheirBorrowedLoansAndNoRemind() = runTest {
        // E 121's "Paid Sneha back" row opens her page: it must show the loans it names (CL-1).
        val sample = test.writeBorrowedSample()
        val shown = person(sample.sneha).shown()
        assertNull(shown.lent)
        assertEquals(PersonSide(300_000, 300_000, 0, shown.borrowed!!.loans), shown.borrowed)
        assertEquals(listOf(sample.snehaLoan), shown.borrowed!!.loans.map { it.loanId })
        assertNull(shown.overall)
        assertFalse(shown.canRemind)
        assertNull(shown.reminder)
    }

    @Test fun lentToAndBorrowedFromShowsBothTheOverallLineAndRemindsOfTheLentOnly() = runTest {
        val sample = test.writeBorrowedSample()
        val shown = person(sample.lent.rahul).shown()
        assertEquals(450_000L, shown.lent?.outMinor)
        assertEquals(100_000L, shown.borrowed?.outMinor)
        assertEquals(listOf(sample.rahulBorrowed), shown.borrowed?.loans?.map { it.loanId })
        assertEquals(Overall.TheyOwe(350_000), shown.overall)
        assertTrue(shown.bothWays)
        assertEquals(LendReminder.Person("Rahul", 450_000), shown.reminder)
    }

    @Test fun theOverallLineGoesOnceOneSideIsSquare() = runTest {
        val sample = test.writeBorrowedSample()
        test.loans.markRepaid(sample.rahulBorrowed)
        val shown = person(sample.lent.rahul).shown()
        assertEquals(0L, shown.borrowed?.outMinor)
        assertNull(shown.overall)
        assertTrue(shown.canRemind)
    }

    @Test fun everythingGivenBackKeepsTheBorrowedLoansWithNothingOut() = runTest {
        val sample = test.writeBorrowedSample()
        val shown = person(sample.vikram).shown()
        assertNull(shown.lent)
        assertEquals(0L, shown.borrowed?.outMinor)
        assertEquals(150_000L, shown.borrowed?.totalMinor)
        assertEquals(150_000L, shown.borrowed?.backMinor)
        assertFalse(shown.canRemind)
    }

    // ---- The loan page (E 136 to E 141, E 149) ----

    @Test fun aBorrowedLoanSaysSoAndHasNoRemind() = runTest {
        val sample = test.writeBorrowedSample()
        val vm = loan(sample.snehaLoan)
        val shown = vm.shown()
        assertEquals(LoanDirection.BORROWED, shown.direction)
        assertTrue(shown.borrowed)
        assertTrue(shown.source is LoanSource.Payment)
        vm.onEvent(LoanEvent.Remind)
        assertNull(vm.shown().sheet)
    }

    @Test fun moreThanIsStillToGiveBackIsWordedForBorrowed() = runTest {
        val sample = test.writeBorrowedSample()
        val vm = loan(sample.snehaLoan)
        vm.shown()
        vm.onEvent(LoanEvent.AddRepayment)
        vm.onEvent(LoanEvent.RepaymentAmountChanged("3500"))
        vm.onEvent(LoanEvent.SaveRepayment)
        val sheet = vm.shown { (it.sheet as? LoanSheet.AddRepayment)?.error != null }.sheet as LoanSheet.AddRepayment
        assertEquals(AmountError.MoreThanOut(300_000, borrowed = true), sheet.error)
    }

    @Test fun aPartGivenBackByAPaymentNamesThatPaymentForRemove() = runTest {
        val sample = test.writeBorrowedSample()
        test.paySneha(200_000, sample.snehaLoan)
        val row = loan(sample.snehaLoan).shown { it.repayments.isNotEmpty() }.repayments.single()
        assertTrue(row.fromSms)
        assertEquals(RepaymentPayment(200_000, "Sneha Rao", november, ExpenseStatus.ADDED), row.payment)
    }

    @Test fun aPaymentOverTwoLoansWithTheRestLentSaysAllItTakesBack() = runTest {
        val sample = test.writeBorrowedSample()
        val older = test.loans.addLoan(
            com.expenses.app.lend.PersonChoice.Existing(sample.sneha), 100_000, LocalDate.of(2026, 10, 10), null, LoanDirection.BORROWED,
        )!!
        // ₹5,000 against ₹3,000 + ₹1,000 owed: ₹1,000 over, lent to Sneha.
        test.paySneha(500_000, sample.snehaLoan, ExtraAnswer.LEND_IT, status = ExpenseStatus.DETECTED)
        val row = loan(sample.snehaLoan).shown { it.repayments.isNotEmpty() }.repayments.single()
        assertEquals(
            RepaymentPayment(500_000, "Sneha Rao", november, ExpenseStatus.DETECTED, listOf(LocalDate.of(2026, 10, 10)), 100_000),
            row.payment,
        )
        assertEquals(1, test.loans.observeLoan(older).first()!!.repayments.size)
    }

    /**
     * W6 review (BW6-4): two other loans of one day are two loans, so E 141's Remove says "It also comes off 2 other
     * loans." rather than "the loan of 10 Oct".
     */
    @Test fun twoOtherLoansOfOneDayCountAsTwo() = runTest {
        val sample = test.writeBorrowedSample()
        val oct10 = LocalDate.of(2026, 10, 10)
        repeat(2) {
            test.loans.addLoan(com.expenses.app.lend.PersonChoice.Existing(sample.sneha), 100_000, oct10, null, LoanDirection.BORROWED)!!
        }
        // ₹5,000 gives back all three: ₹3,000 of 2 Nov and ₹1,000 twice on 10 Oct.
        test.paySneha(500_000, sample.snehaLoan, status = ExpenseStatus.DETECTED)
        val row = loan(sample.snehaLoan).shown { it.repayments.isNotEmpty() }.repayments.single()
        assertEquals(listOf(oct10, oct10), row.payment!!.otherLoanDays)
    }

    @Test fun aLentLoanHasNoPaymentOnItsRepaymentRows() = runTest {
        val sample = test.writeLentSample()
        val row = loan(sample.bikeRepair).shown().repayments.single()
        assertNull(row.payment)
    }

    @Test fun theLentLoanFromAPayingBackExtraNamesThatPayment() = runTest {
        val sample = test.writeBorrowedSample()
        val payment = test.paySneha(400_000, sample.snehaLoan, ExtraAnswer.LEND_IT)
        val extra = test.db.lendDao().loans().single { it.fromDebitId == payment }
        val shown = loan(extra.id).shown()
        assertEquals(LoanDirection.LENT, shown.direction)
        val source = shown.source as LoanSource.PaidBackRest
        assertEquals(payment, source.payment.expenseId)
        assertEquals(400_000L, source.paymentMinor)
        assertEquals("Sneha Rao", source.payment.payee)
    }
}
