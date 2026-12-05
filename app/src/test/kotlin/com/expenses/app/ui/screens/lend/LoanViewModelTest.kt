package com.expenses.app.ui.screens.lend

import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.lend.LoanStatus
import com.expenses.app.ui.components.AvatarColor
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
 * A loan's page (design/spec/v0.4.0 C 62 to C 66): each status, what came back, and the payment row in its three forms
 * (the payment, by hand, no longer on this phone).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LoanViewModelTest {
    private val test = TestDatabase()
    private val viewModels = ClearedViewModels()
    private val hdfc = PaymentAccount(name = "HDFC", type = AccountType.BANK_ACCOUNT, last4 = "4521", upiId = null)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
    }

    private fun TestScope.open(loanId: Long): LoanViewModel {
        val vm = viewModels.keep { LoanViewModel(loanId, test.loans, test.clock) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun LoanViewModel.shown(): LoanUiState.Shown = state.first { it is LoanUiState.Shown } as LoanUiState.Shown

    @Test fun notRepaidFromAPaymentNamesThePaymentAndHasNothingBack() = runTest {
        val sample = test.writeLentSample()
        val shown = open(sample.priyaLoan).shown()
        assertEquals(
            LoanUiState.Shown(
                loanId = sample.priyaLoan,
                personId = sample.priya,
                shortName = "Priya",
                initial = "P",
                avatarColor = AvatarColor.Blue,
                amountMinor = 250_000,
                status = LoanStatus.NOT_REPAID,
                outMinor = 250_000,
                backMinor = 0,
                lentOn = LocalDate.of(2026, 11, 16),
                note = null,
                source = LoanSource.Payment(sample.priyaPayment, "Priya Nair", PayeeWording.TO, hdfc, PaidWith.UPI),
                repaidOn = null,
                repayments = emptyList(),
                today = LocalDate.of(2026, 11, 16),
            ),
            shown,
        )
        assertTrue(shown.open)
    }

    @Test fun partRepaidListsTheRepaymentFromSmsWithItsAccount() = runTest {
        val sample = test.writeLentSample()
        val shown = open(sample.bikeRepair).shown()
        assertEquals(LoanStatus.PART_REPAID, shown.status)
        assertEquals(300_000L, shown.outMinor)
        assertEquals(200_000L, shown.backMinor)
        assertEquals("Bike repair", shown.note)
        val paid = shown.repayments.single()
        assertEquals(200_000L, paid.amountMinor)
        assertEquals(LocalDate.of(2026, 11, 16), paid.paidOn)
        assertTrue(paid.fromSms)
        assertEquals(hdfc, paid.account)
        assertTrue(shown.open)
    }

    @Test fun repaidByHandSaysWhenAndHasNoFooter() = runTest {
        val sample = test.writeLentSample()
        val shown = open(sample.kiranLoan).shown()
        assertEquals(LoanStatus.REPAID, shown.status)
        assertEquals(LocalDate.of(2026, 11, 1), shown.repaidOn)
        assertEquals(LoanSource.ByHand, shown.source)
        val paid = shown.repayments.single()
        assertFalse(paid.fromSms)
        assertNull(paid.account)
        assertFalse(shown.open)
    }

    @Test fun byHandNotRepaid() = runTest {
        val sample = test.writeLentSample()
        val shown = open(sample.concert).shown()
        assertEquals(LoanStatus.NOT_REPAID, shown.status)
        assertEquals(LoanSource.ByHand, shown.source)
        assertEquals("Concert tickets", shown.note)
        assertEquals(LocalDate.of(2026, 11, 14), shown.lentOn)
    }

    @Test fun aPaymentDeletedLaterIsNoLongerOnThisPhone() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.priyaLoan)
        vm.shown()
        test.expenses.delete(sample.priyaPayment)
        val shown = vm.state.first { (it as? LoanUiState.Shown)?.source == LoanSource.PaymentGone } as LoanUiState.Shown
        assertEquals(250_000L, shown.amountMinor)
        assertEquals(LoanStatus.NOT_REPAID, shown.status)
    }

    @Test fun repaymentsAreOldestFirstAndTheStatusFollowsThem() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.concert)
        vm.shown()
        test.loans.addRepayment(sample.concert, 50_000, LocalDate.of(2026, 11, 15))
        test.loans.addRepayment(sample.concert, 100_000, LocalDate.of(2026, 11, 14))
        val shown = vm.state.first { (it as? LoanUiState.Shown)?.status == LoanStatus.REPAID } as LoanUiState.Shown
        assertEquals(listOf(LocalDate.of(2026, 11, 14), LocalDate.of(2026, 11, 15)), shown.repayments.map { it.paidOn })
        assertEquals(LocalDate.of(2026, 11, 15), shown.repaidOn)
    }

    @Test fun aDeletedLoanIsGone() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.bikeRepair)
        vm.shown()
        test.loans.deleteLoan(sample.bikeRepair)
        assertEquals(LoanUiState.Gone, vm.state.first { it !is LoanUiState.Shown })
    }
}
