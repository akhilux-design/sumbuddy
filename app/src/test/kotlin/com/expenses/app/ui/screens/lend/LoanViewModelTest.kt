package com.expenses.app.ui.screens.lend

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.lend.LoanStatus
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.format.PayeeWording
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.app.ui.screens.payment.PaymentAccount
import java.time.LocalDate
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A loan's page (design/spec/screens/03-getting-paid-back 47, 48, 50 to 52): each status, what came back, and the
 * payment row in its three forms (the payment, by hand, no longer on this phone).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LoanViewModelTest {
    private val test = TestDatabase()
    private val viewModels = ClearedViewModels()
    private val hdfc = PaymentAccount(name = "HDFC", type = AccountType.BANK_ACCOUNT, last4 = "4521", upiId = null)

    /** One thread, as a phone's Main is: the test's own, so a tap's change is on the page before the next line reads it. */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        test.close()
    }

    /** Does [event], and lets Main show what it changed before the next. */
    private fun LoanViewModel.does(event: LoanEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    private fun TestScope.open(loanId: Long, savedState: SavedStateHandle = SavedStateHandle()): LoanViewModel {
        val vm = viewModels.keep { LoanViewModel(loanId, test.loans, test.clock, savedState) }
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
    // Part D: by hand (C 67 to C 71).

    /**
     * The loan once [check] holds. A repayment is on the list as soon as the database has it, a moment before the write
     * comes back and closes the sheet or the question: after a save, wait for `done` too.
     */
    private suspend fun LoanViewModel.shown(check: (LoanUiState.Shown) -> Boolean): LoanUiState.Shown =
        state.first { it is LoanUiState.Shown && check(it) } as LoanUiState.Shown

    @Test fun markAsRepaidAsksThenWritesWhatIsStillOutTodayAndTheFooterGoes() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.bikeRepair)
        vm.shown()
        vm.does(LoanEvent.MarkRepaid)
        assertEquals(LoanQuestion.MarkRepaid, vm.shown { it.asking != null }.asking)
        vm.does(LoanEvent.DismissQuestion)
        vm.shown { it.asking == null }
        assertEquals(LoanStatus.PART_REPAID, vm.shown().status)
        vm.does(LoanEvent.MarkRepaid)
        vm.does(LoanEvent.ConfirmMarkRepaid)
        val repaid = vm.shown { it.status == LoanStatus.REPAID && it.done == 1 }
        assertFalse(repaid.open)
        assertNull(repaid.asking)
        assertEquals(1, repaid.done)
        val last = repaid.repayments.last()
        assertEquals(300_000L, last.amountMinor)
        assertEquals(LocalDate.of(2026, 11, 16), last.paidOn)
        assertFalse(last.fromSms)
    }

    @Test fun addARepaymentOpensWithWhatIsStillOutAndToday() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.bikeRepair)
        vm.shown()
        vm.does(LoanEvent.AddRepayment)
        val sheet = vm.shown { it.sheet != null }.sheet as LoanSheet.AddRepayment
        assertEquals("3000", sheet.amountText)
        assertEquals(LocalDate.of(2026, 11, 16), sheet.date)
        assertNull(sheet.error)
    }

    /** W11 review (BW11-10): $12,000 still out, less its last 0, is a repayment of $1,200, not of $12.00. */
    @Test fun aDollarRepaymentLosesItsLastDigitAsDrawn() = runTest {
        val loan = test.loans.addLoan(PersonChoice.Typed("Rahul"), 1_200_000, LocalDate.of(2026, 11, 1), null, currency = "USD")!!
        val vm = open(loan)
        vm.shown()
        vm.does(LoanEvent.AddRepayment)
        val filled = (vm.shown { it.sheet != null }.sheet as LoanSheet.AddRepayment).amountText
        vm.does(LoanEvent.RepaymentAmountChanged(filled.dropLast(1)))
        vm.does(LoanEvent.SaveRepayment)
        assertEquals(120_000L, vm.shown { it.repayments.isNotEmpty() }.repayments.single().amountMinor)
    }

    /** What [saved] holds, in a new handle: what a new process gets after Android stopped the app. */
    private fun keptOf(saved: SavedStateHandle) = SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) })

    @Test fun aTypedRepaymentComesBackAfterAndroidStopsTheApp() = runTest {
        val sample = test.writeLentSample()
        val saved = SavedStateHandle()
        val first = open(sample.bikeRepair, saved)
        first.shown()
        first.does(LoanEvent.AddRepayment)
        first.does(LoanEvent.RepaymentAmountChanged("1,250"))
        first.does(LoanEvent.RepaymentDatePicked(LocalDate.of(2026, 11, 12)))
        first.does(LoanEvent.PickRepaymentDate)
        first.shown { (it.sheet as? LoanSheet.AddRepayment)?.pickingDate == true }

        val again = open(sample.bikeRepair, keptOf(saved))
        val sheet = again.shown { it.sheet != null }.sheet as LoanSheet.AddRepayment
        assertEquals(LoanSheet.AddRepayment(amountText = "1,250", date = LocalDate.of(2026, 11, 12), pickingDate = true), sheet)
        // It saves as if it had never gone: ₹1,250 back on 12 Nov.
        again.does(LoanEvent.RepaymentDatePickerClosed)
        again.does(LoanEvent.SaveRepayment)
        val saved1250 = again.shown { it.repayments.size == 2 && it.done == 1 }
        assertEquals(175_000L, saved1250.outMinor)
        assertNull(saved1250.sheet)
    }

    @Test fun anOpenQuestionComesBackButNotForALoanRepaidMeanwhile() = runTest {
        val sample = test.writeLentSample()
        val saved = SavedStateHandle()
        val first = open(sample.bikeRepair, saved)
        val paid = first.shown().repayments.single()
        first.does(LoanEvent.RemoveRepayment(paid.repaymentId))
        first.shown { it.asking != null }
        assertEquals(
            LoanQuestion.RemoveRepayment(paid.repaymentId, 200_000, fromSms = true),
            open(sample.bikeRepair, keptOf(saved)).shown { it.asking != null }.asking,
        )

        val concert = SavedStateHandle()
        val asked = open(sample.concert, concert)
        asked.shown()
        asked.does(LoanEvent.MarkRepaid)
        asked.shown { it.asking == LoanQuestion.MarkRepaid }
        test.loans.markRepaid(sample.concert)
        // Repaid while the app was stopped: nothing to ask any more.
        val back = open(sample.concert, keptOf(concert)).shown { it.status == LoanStatus.REPAID }
        assertNull(back.asking)
    }

    @Test fun aBlankOrZeroRepaymentIsRefused() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.bikeRepair)
        vm.shown()
        vm.does(LoanEvent.AddRepayment)
        vm.does(LoanEvent.RepaymentAmountChanged(""))
        vm.does(LoanEvent.SaveRepayment)
        val blank = vm.shown { (it.sheet as? LoanSheet.AddRepayment)?.refusedSubmits == 1 }.sheet as LoanSheet.AddRepayment
        assertEquals(AmountError.AboveZero, blank.error)
        vm.does(LoanEvent.RepaymentAmountChanged("0"))
        assertNull((vm.shown { (it.sheet as? LoanSheet.AddRepayment)?.amountText == "0" }.sheet as LoanSheet.AddRepayment).error)
        vm.does(LoanEvent.SaveRepayment)
        val zero = vm.shown { (it.sheet as? LoanSheet.AddRepayment)?.refusedSubmits == 2 }.sheet as LoanSheet.AddRepayment
        assertEquals(AmountError.AboveZero, zero.error)
        assertEquals(1, vm.shown().repayments.size)
    }

    @Test fun moreThanIsStillOutIsRefusedWithWhatIsOut() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.bikeRepair)
        vm.shown()
        vm.does(LoanEvent.AddRepayment)
        vm.does(LoanEvent.RepaymentAmountChanged("3500"))
        vm.does(LoanEvent.SaveRepayment)
        val sheet = vm.shown { (it.sheet as? LoanSheet.AddRepayment)?.error != null }.sheet as LoanSheet.AddRepayment
        assertEquals(AmountError.MoreThanOut(300_000), sheet.error)
        assertEquals(1, vm.shown().repayments.size)
    }

    @Test fun exactlyWhatIsOutOnAnEarlierDayRepaysTheLoanAndClosesTheSheet() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.concert)
        vm.shown()
        vm.does(LoanEvent.AddRepayment)
        vm.does(LoanEvent.PickRepaymentDate)
        assertTrue((vm.shown { (it.sheet as? LoanSheet.AddRepayment)?.pickingDate == true }.sheet as LoanSheet.AddRepayment).pickingDate)
        vm.does(LoanEvent.RepaymentDatePicked(LocalDate.of(2026, 11, 15)))
        vm.does(LoanEvent.SaveRepayment)
        val repaid = vm.shown { it.status == LoanStatus.REPAID && it.done == 1 }
        assertNull(repaid.sheet)
        assertEquals(1, repaid.done)
        assertEquals(LocalDate.of(2026, 11, 15), repaid.repaidOn)
    }

    @Test fun aPartRepaymentLeavesThePageOpen() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.priyaLoan)
        vm.shown()
        vm.does(LoanEvent.AddRepayment)
        vm.does(LoanEvent.RepaymentAmountChanged("₹1,000"))
        vm.does(LoanEvent.SaveRepayment)
        val shown = vm.shown { it.status == LoanStatus.PART_REPAID && it.done == 1 }
        assertEquals(150_000L, shown.outMinor)
        assertTrue(shown.open)
        assertNull(shown.sheet)
    }

    @Test fun aRepaymentDayAfterTodayBecomesToday() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.concert)
        vm.shown()
        vm.does(LoanEvent.AddRepayment)
        vm.does(LoanEvent.RepaymentDatePicked(LocalDate.of(2026, 12, 2)))
        assertEquals(
            LocalDate.of(2026, 11, 16),
            (vm.shown { (it.sheet as? LoanSheet.AddRepayment)?.pickingDate == false }.sheet as LoanSheet.AddRepayment).date,
        )
    }

    @Test fun removeAsksThenRemovesThatRepaymentOnly() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.bikeRepair)
        val paid = vm.shown().repayments.single()
        vm.does(LoanEvent.RemoveRepayment(paid.repaymentId))
        assertEquals(LoanQuestion.RemoveRepayment(paid.repaymentId, 200_000, fromSms = true), vm.shown { it.asking != null }.asking)
        vm.does(LoanEvent.ConfirmRemove)
        val shown = vm.shown { it.repayments.isEmpty() }
        assertEquals(LoanStatus.NOT_REPAID, shown.status)
        assertNull(shown.asking)
        // The money in itself stays listed.
        assertEquals(com.expenses.app.data.model.ExpenseStatus.ADDED, test.expenses.get(sample.rahulCredit)!!.status)
    }

    @Test fun aRepaidLoanCanStillHaveARepaymentRemoved() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.kiranLoan)
        val paid = vm.shown().repayments.single()
        vm.does(LoanEvent.RemoveRepayment(paid.repaymentId))
        assertEquals(LoanQuestion.RemoveRepayment(paid.repaymentId, 300_000, fromSms = false), vm.shown { it.asking != null }.asking)
        vm.does(LoanEvent.ConfirmRemove)
        assertTrue(vm.shown { it.status == LoanStatus.NOT_REPAID }.open)
    }

    @Test fun remindOpensTheSheetAboutThisLoanAndSharingClosesIt() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.bikeRepair)
        vm.shown()
        vm.does(LoanEvent.Remind)
        val shown = vm.shown { it.sheet == LoanSheet.Remind }
        assertEquals(
            com.expenses.app.lend.LendReminder.OneLoan("Rahul", 500_000, LocalDate.of(2026, 11, 12), 300_000, LocalDate.of(2026, 11, 16)),
            shown.reminder(),
        )
        vm.does(LoanEvent.ShareReminder("text"))
        vm.shown { it.sheet == null }
    }

    @Test fun aRepaidLoanOffersNothingToMarkOrRemind() = runTest {
        val sample = test.writeLentSample()
        val vm = open(sample.kiranLoan)
        vm.shown()
        vm.does(LoanEvent.MarkRepaid)
        vm.does(LoanEvent.AddRepayment)
        vm.does(LoanEvent.Remind)
        val shown = vm.shown()
        assertNull(shown.asking)
        assertNull(shown.sheet)
    }
}
