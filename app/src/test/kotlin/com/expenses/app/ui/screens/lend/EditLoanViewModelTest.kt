package com.expenses.app.ui.screens.lend

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.LoanStatus
import com.expenses.app.lend.PersonChoice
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Edit loan (design/spec/screens/03-getting-paid-back 71, 74, 76; spec b4, b8) on the design's sample: what is
 * read-only for a loan from a payment, an amount below what is back, moving a loan to another person, and "Delete loan"
 * with both its questions.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class EditLoanViewModelTest {
    private val test = TestDatabase()
    private val loans = test.loans
    private val viewModels = ClearedViewModels()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
    }

    private fun TestScope.open(loanId: Long): EditLoanViewModel {
        val vm = viewModels.keep { EditLoanViewModel(loanId, loans, test.clock, SavedStateHandle()) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun EditLoanViewModel.form(check: (EditLoanUiState.Form) -> Boolean = { true }): EditLoanUiState.Form =
        state.first { it is EditLoanUiState.Form && check(it) } as EditLoanUiState.Form

    @Test fun aLoanFromAPaymentShowsTheAmountAndDayReadOnlyWithThePersonChosen() = runTest {
        val sample = test.writeLentSample()
        val shown = open(sample.bikeRepair).form()
        val fromPayment = shown.fromPayment!!
        assertEquals(500_000L, fromPayment.amountMinor)
        assertEquals(LocalDate.of(2026, 11, 12), fromPayment.lentOn)
        assertTrue(fromPayment.source is LoanSource.Payment)
        assertEquals("Rahul", shown.form.picker.rows.single { it.chosen }.name)
        assertEquals("Bike repair", shown.form.note)
    }

    @Test fun thePickerSaysWhatIsStillOutInTheLoansOwnCurrency() = runTest {
        // plan-1.0.md 1.3: a loan in US dollars lists each person's dollars still to come back, not their rupees.
        val sample = test.writeLentSample()
        val dollars = loans.addLoan(PersonChoice.Existing(sample.kiran), 5_000, LocalDate.of(2026, 11, 15), null, LoanDirection.LENT, "USD")!!
        val lines = open(dollars).form().form.picker.rows.associate { it.name to it.line }
        // Rahul and Priya still owe rupees, so they did not pay back everything (W14 review, BW14a-12).
        assertEquals(
            mapOf("Kiran" to PickerLine.StillOut(5_000, "USD"), "Rahul" to PickerLine.LentBefore, "Priya" to PickerLine.LentBefore),
            lines,
        )
        // A rupee loan still lists rupees; Kiran paid those back, but not the dollars.
        val rupees = open(sample.concert).form().form.picker.rows.associate { it.name to it.line }
        assertEquals(PickerLine.StillOut(450_000), rupees["Rahul"])
        assertEquals(PickerLine.LentBefore, rupees["Kiran"])
        loans.markRepaid(dollars)
        assertEquals(PickerLine.PaidBack, open(sample.concert).form().form.picker.rows.single { it.name == "Kiran" }.line)
    }

    @Test fun savingALoanFromAPaymentChangesTheNoteButNeverTheAmountOrDay() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.bikeRepair)
        vm.form()
        vm.onEvent(LoanFormEvent.AmountChanged("1"))
        vm.onEvent(LoanFormEvent.NoteChanged("Bike service"))
        vm.onEvent(LoanFormEvent.Submit)
        vm.state.first { it == EditLoanUiState.Saved }
        val loan = loans.observeLoan(sample.bikeRepair).first()!!.loan
        assertEquals(500_000L, loan.amountMinor)
        assertEquals(LocalDate.of(2026, 11, 12), loan.lentOn)
        assertEquals("Bike service", loan.note)
    }

    @Test fun aLoanByHandHasEveryFieldFilled() = runTest {
        val sample = test.writeLentSample()
        val shown = open(sample.concert).form()
        assertNull(shown.fromPayment)
        assertEquals("1500", shown.form.amountText)
        assertEquals(LocalDate.of(2026, 11, 14), shown.form.date)
        assertEquals("Concert tickets", shown.form.note)
    }

    @Test fun anAmountBelowWhatIsBackIsRefused() = runTest {
        val sample = test.writeLentSample()
        loans.addRepayment(sample.concert, 100_000, LocalDate.of(2026, 11, 15))
        val vm = open(sample.concert)
        vm.form()
        vm.onEvent(LoanFormEvent.AmountChanged("900"))
        vm.onEvent(LoanFormEvent.Submit)
        val refused = vm.form { it.form.refusedSubmits == 1 }
        assertEquals(AmountError.BelowBack("Rahul", 100_000), refused.form.amountError)
        assertEquals(150_000L, loans.observeLoan(sample.concert).first()!!.loan.amountMinor)
        vm.onEvent(LoanFormEvent.AmountChanged("1000"))
        vm.onEvent(LoanFormEvent.Submit)
        vm.state.first { it == EditLoanUiState.Saved }
        assertEquals(LoanStatus.REPAID, loans.observeLoan(sample.concert).first()!!.view.status)
    }

    @Test fun aBlankAmountIsRefused() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.concert)
        vm.form()
        vm.onEvent(LoanFormEvent.AmountChanged(""))
        vm.onEvent(LoanFormEvent.Submit)
        assertEquals(AmountError.AboveZero, vm.form { it.form.refusedSubmits == 1 }.form.amountError)
    }

    @Test fun byHandTheAmountAndDayChange() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.concert)
        vm.form()
        vm.onEvent(LoanFormEvent.AmountChanged("1800"))
        vm.onEvent(LoanFormEvent.DatePicked(LocalDate.of(2026, 11, 13)))
        vm.onEvent(LoanFormEvent.Submit)
        vm.state.first { it == EditLoanUiState.Saved }
        val loan = loans.observeLoan(sample.concert).first()!!.loan
        assertEquals(180_000L, loan.amountMinor)
        assertEquals(LocalDate.of(2026, 11, 13), loan.lentOn)
    }

    @Test fun movingALoanToAnotherPersonMovesItsRepayments() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.bikeRepair)
        vm.form()
        vm.onEvent(LoanFormEvent.PersonPicked(PickerChoices.keyOfPerson(sample.priya)))
        vm.onEvent(LoanFormEvent.Submit)
        vm.state.first { it == EditLoanUiState.Saved }
        val detail = loans.observeLoan(sample.bikeRepair).first()!!
        assertEquals(sample.priya, detail.person.id)
        assertEquals(200_000L, detail.view.backMinor)
        val priya = loans.observePerson(sample.priya).first()!!
        assertEquals(550_000L, priya.outMinor)
    }

    @Test fun movingTheLastLoanOfAPersonToANewNameRemovesThatPerson() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.kiranLoan)
        vm.form()
        vm.onEvent(LoanFormEvent.QueryChanged("Kiran Rao"))
        vm.onEvent(LoanFormEvent.Submit)
        vm.state.first { it == EditLoanUiState.Saved }
        assertNull(loans.observePerson(sample.kiran).first())
        assertEquals("Kiran Rao", loans.observeLoan(sample.kiranLoan).first()!!.person.name)
    }

    @Test fun deleteByHandAsksDeleteThisLoanWithItsRepaymentsThenRemovesIt() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.kiranLoan)
        vm.form()
        vm.onEvent(LoanFormEvent.Delete)
        val asked = vm.form { it.deleting != null }.deleting
        assertEquals(DeleteQuestion.ByHand("Kiran", 300_000, LocalDate.of(2026, 10, 20), repayments = 1), asked)
        vm.onEvent(LoanFormEvent.DismissDelete)
        vm.form { it.deleting == null }
        vm.onEvent(LoanFormEvent.Delete)
        vm.form { it.deleting != null }
        vm.onEvent(LoanFormEvent.ConfirmDelete)
        vm.state.first { it == EditLoanUiState.Deleted }
        assertNull(loans.observeLoan(sample.kiranLoan).first())
        assertNull(loans.observePerson(sample.kiran).first())
    }

    @Test fun deleteOfALoanFromAPaymentAsksNotLentAndPutsThePaymentBack() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.bikeRepair)
        vm.form()
        vm.onEvent(LoanFormEvent.Delete)
        val asked = vm.form { it.deleting != null }.deleting
        assertEquals(DeleteQuestion.NotLent("Rahul", 500_000, YearMonth.of(2026, 11), ExpenseStatus.DETECTED, repayments = 1), asked)
        vm.onEvent(LoanFormEvent.ConfirmDelete)
        vm.state.first { it == EditLoanUiState.Deleted }
        assertEquals(ExpenseStatus.DETECTED, test.expenses.get(sample.bikePayment)!!.status)
        assertNull(loans.observeCreditRepayment(sample.rahulCredit).first())
    }

    @Test fun aLoanWhosePaymentIsGoneIsAskedAsByHand() = runTest {
        val sample = test.writeLentSample()
        test.expenses.delete(sample.priyaPayment)
        val vm = open(sample.priyaLoan)
        val shown = vm.form()
        assertEquals(LoanSource.PaymentGone, shown.fromPayment?.source)
        vm.onEvent(LoanFormEvent.Delete)
        assertTrue(vm.form { it.deleting != null }.deleting is DeleteQuestion.ByHand)
    }

    @Test fun aLoanDeletedElsewhereClosesTheScreen() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.concert)
        vm.form()
        loans.deleteLoan(sample.concert)
        vm.state.first { it == EditLoanUiState.Gone }
    }

    @Test fun aLoanAlreadyGoneOpensGone() = runTest {
        val vm = open(9_999)
        vm.state.first { it == EditLoanUiState.Gone }
    }
}
