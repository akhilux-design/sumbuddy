package com.expenses.app.ui.screens.lend

import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.lend.LoanStatus
import com.expenses.app.ui.format.PayeeWording
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.app.ui.screens.payment.PaymentAccount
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A person's page (design/spec/screens/03-getting-paid-back 42, 45): the card, the loans newest first, and Remind only
 * while something is out.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LentPersonViewModelTest {
    private val test = TestDatabase()
    private val viewModels = ClearedViewModels()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
    }

    private fun TestScope.open(personId: Long): LentPersonViewModel {
        val vm = viewModels.keep { LentPersonViewModel(personId, test.loans, test.clock) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun LentPersonViewModel.shown(): LentPersonUiState.Shown =
        state.first { it is LentPersonUiState.Shown } as LentPersonUiState.Shown

    @Test fun rahulStillOwesWhatWasLentLessWhatCameBackAndHisLoansAreNewestFirst() = runTest {
        val sample = test.writeLentSample()
        val shown = open(sample.rahul).shown()
        assertEquals("Rahul Menon", shown.fullName)
        assertEquals("Rahul", shown.shortName)
        assertEquals(450_000L, shown.lent?.outMinor)
        assertEquals(650_000L, shown.lent?.totalMinor)
        assertEquals(200_000L, shown.lent?.backMinor)
        assertNull(shown.borrowed)
        assertNull(shown.overall)
        assertTrue(shown.canRemind)
        assertEquals(
            listOf(
                PersonLoan(sample.concert, "Concert tickets", 150_000, LocalDate.of(2026, 11, 14), LoanStatus.NOT_REPAID, 150_000, LoanSource.ByHand),
                PersonLoan(
                    sample.bikeRepair, "Bike repair", 500_000, LocalDate.of(2026, 11, 12), LoanStatus.PART_REPAID, 300_000,
                    LoanSource.Payment(
                        expenseId = sample.bikePayment,
                        payee = "Rahul Menon",
                        payeeWording = PayeeWording.TO,
                        account = PaymentAccount(name = "HDFC", type = AccountType.BANK_ACCOUNT, last4 = "4521", upiId = null),
                        paidWith = PaidWith.UPI,
                    ),
                ),
            ),
            shown.lent?.loans,
        )
    }

    @Test fun kiranHasPaidEverythingBackSoNoRemind() = runTest {
        val sample = test.writeLentSample()
        val shown = open(sample.kiran).shown()
        assertEquals(0L, shown.lent?.outMinor)
        assertEquals(300_000L, shown.lent?.totalMinor)
        assertFalse(shown.canRemind)
        val loan = shown.lent!!.loans.single()
        assertEquals(null, loan.note)
        assertEquals(LoanStatus.REPAID, loan.status)
        assertEquals(LoanSource.ByHand, loan.source)
    }

    @Test fun remindGoesOnceTheLastLoanIsRepaid() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.priya)
        assertTrue(vm.shown().canRemind)
        test.loans.markRepaid(sample.priyaLoan)
        assertFalse((vm.state.first { (it as? LentPersonUiState.Shown)?.canRemind == false } as LentPersonUiState.Shown).canRemind)
    }

    @Test fun withNoLoanLeftThePersonIsGone() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.priya)
        vm.shown()
        test.loans.deleteLoan(sample.priyaLoan)
        assertEquals(LentPersonUiState.Gone, vm.state.first { it !is LentPersonUiState.Shown })
    }

    @Test fun aPaymentNoLongerOnThisPhoneIsSaidSo() = runTest {
        val sample = test.writeLentSample()
        test.expenses.delete(sample.priyaPayment)
        val shown = open(sample.priya).shown()
        assertEquals(LoanSource.PaymentGone, shown.lent!!.loans.single().source)
        assertEquals(250_000L, shown.lent!!.loans.single().amountMinor)
    }
    @Test fun remindRahulOpensTheSheetAboutEverythingStillOut() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.rahul)
        vm.shown()
        vm.onEvent(LentPersonEvent.Remind)
        val shown = vm.state.first { (it as? LentPersonUiState.Shown)?.reminding == true } as LentPersonUiState.Shown
        assertEquals(com.expenses.app.lend.LendReminder.Person("Rahul", 450_000), shown.reminder)
        vm.onEvent(LentPersonEvent.CloseRemind)
        vm.state.first { (it as? LentPersonUiState.Shown)?.reminding == false }
    }

    @Test fun withOneLoanOpenTheReminderIsAboutThatLoan() = runTest {
        val sample = test.writeLentSample()
        test.loans.markRepaid(sample.bikeRepair)
        val shown = open(sample.rahul).shown()
        assertEquals(
            com.expenses.app.lend.LendReminder.OneLoan("Rahul", 150_000, java.time.LocalDate.of(2026, 11, 14), 150_000, java.time.LocalDate.of(2026, 11, 16)),
            shown.reminder,
        )
    }

    @Test fun nothingOutOffersNoReminder() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.kiran)
        vm.shown()
        vm.onEvent(LentPersonEvent.Remind)
        val shown = vm.shown()
        assertFalse(shown.reminding)
        assertNull(shown.reminder)
    }
}
