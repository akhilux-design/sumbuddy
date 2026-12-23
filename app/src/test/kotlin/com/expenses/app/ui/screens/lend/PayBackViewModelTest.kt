package com.expenses.app.ui.screens.lend

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.lend.ExtraAnswer
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.MatchReason
import com.expenses.app.lend.PayBackRefusal
import com.expenses.app.lend.PersonChoice
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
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
 * Lent or paid back (1.0.0, build/keep/v1.0.0/spec-E.md b6 to b8, b13, E 115 to E 118, E 107) on the database: which
 * card starts chosen, why and each outcome line, Continue with each card, Who did you pay back?, More than you owed and
 * "Choose one.", the loan closed meanwhile, Nothing to mark here, the payment's currency, and the step kept while
 * Android stops the app. Today is 16 Nov 2026; the payment is today at 9:12.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PayBackViewModelTest {
    private val test = TestDatabase()
    private val expenses = test.expenses
    private val loans = test.loans
    private val dao = test.db.lendDao()
    private val viewModels = ClearedViewModels()
    private var nextSms = 900L

    /**
     * Main is one thread, as on a phone: the test's own. With an unconfined Main the page after a tap could still be
     * worked out on a database thread when the next tap came, so "Mark as repaid" did not see the answer just picked and
     * the test waited for Marked until its limit.
     */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        test.close()
    }

    private suspend fun debit(
        amount: Long,
        payee: String? = "Sneha Rao",
        vpa: String? = null,
        status: ExpenseStatus = ExpenseStatus.DETECTED,
        category: Category = Category.OTHER,
        currency: String = Expense.INR,
        direction: Direction = Direction.DEBIT,
        movedTo: String? = null,
        app: String? = null,
    ): Long = expenses.insert(
        Expense(
            amountMinor = amount, currency = currency, direction = direction, counterparty = payee, counterpartyVpa = vpa,
            category = category, occurredAt = nov(16, 9, 12), source = ExpenseSource.SMS, status = status, paidWith = PaidWith.UPI,
            smsId = if (app == null) nextSms++ else null, smsReceivedAt = nov(16, 9, 12), smsSender = app ?: "VM-HDFCBK",
            originalMessage = if (app == null) "Rs debited" else null, movedTo = movedTo, notificationApp = app,
        ),
    )

    private suspend fun borrowed(amount: Long, name: String = "Sneha Rao", day: Int = 2, note: String? = null, currency: String = Expense.INR): Long =
        loans.addLoan(PersonChoice.Typed(name), amount, LocalDate.of(2026, 11, day), note, LoanDirection.BORROWED, currency)!!

    private suspend fun personId(name: String): Long = dao.people().single { it.name == name }.id

    private fun TestScope.open(debitId: Long, saved: SavedStateHandle = SavedStateHandle()): PayBackViewModel {
        val vm = viewModels.keep { PayBackViewModel(debitId, expenses, loans, test.clock, saved) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    /** Does [event], and lets Main show what it changed before the next. */
    private fun PayBackViewModel.does(event: PayBackEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    private suspend fun PayBackViewModel.shown(): PayBackUiState.Shown =
        state.first { it is PayBackUiState.Shown } as PayBackUiState.Shown

    private suspend inline fun <reified T : PayBackStep> PayBackViewModel.step(): T =
        (state.first { (it as? PayBackUiState.Shown)?.step is T } as PayBackUiState.Shown).step as T

    /** 1.0.0 part A (A 16, questions.md BS8-7): the header names the app a payment was read from, as Lent to a friend. */
    @Test fun theHeaderNamesTheAppOfAPaymentReadFromANotification() = runTest {
        borrowed(300_000)

        assertEquals(PaymentApps.of(PaymentApps.GMAIL), open(debit(300_000, app = PaymentApps.GMAIL)).shown().header.app)
        assertNull(open(debit(300_000)).shown().header.app)
    }

    @Test fun oneLenderByNameStartsOnPayingThemBackWithWhyAndWhatItDoes() = runTest {
        val sneha = borrowed(300_000, note = "Rent share")
        borrowed(100_000, name = "Rahul Menon", day = 16)

        val shown = open(debit(300_000)).shown()

        assertEquals(300_000L, shown.header.amountMinor)
        assertEquals("Sneha Rao", shown.header.payee)
        assertEquals(false, shown.canStepBack)
        val choose = shown.step as PayBackStep.Choose
        assertEquals(PayBackSide.PAYING_BACK, choose.chosen)
        assertEquals(400_000L, choose.owedMinor)
        assertEquals(2, choose.lenders)
        assertNull(choose.onlyLender)
        assertEquals(
            PayBackMatch(
                personId = personId("Sneha Rao"),
                friend = "Sneha",
                loanId = sneha,
                loanMinor = 300_000,
                borrowedOn = LocalDate.of(2026, 11, 2),
                lenderOutMinor = 300_000,
                lenderLoans = 1,
                reason = MatchReason.SAME_NAME,
                outcome = PayBackOutcome.InFull,
            ),
            choose.match,
        )
    }

    @Test fun severalLendersStartOnPayingAFriendBackAndNoneOnLent() = runTest {
        borrowed(100_000)
        borrowed(100_000, name = "Rahul Menon", day = 10)

        // Both lenders are owed exactly ₹1,000 and the payment names nobody: several by amount.
        val several = open(debit(100_000, payee = null)).step<PayBackStep.Choose>()
        assertEquals(PayBackSide.PAYING_BACK, several.chosen)
        assertNull(several.match)
        assertEquals(200_000L, several.owedMinor)
        assertEquals(2, several.lenders)

        val none = open(debit(45_000, payee = "Raj Kumar")).step<PayBackStep.Choose>()
        assertEquals(PayBackSide.LENT, none.chosen)
        assertNull(none.match)
    }

    @Test fun oneLenderOpenIsNamedOnPayingAFriendBack() = runTest {
        borrowed(300_000)

        val choose = open(debit(45_000, payee = "Raj Kumar")).step<PayBackStep.Choose>()

        assertEquals("Sneha", choose.onlyLender)
        assertEquals(1, choose.lenders)
        assertEquals(300_000L, choose.owedMinor)
    }

    @Test fun eachOutcomeLineFollowsWhereTheMoneyGoes() = runTest {
        borrowed(300_000)
        assertEquals(PayBackOutcome.StillOut(100_000), open(debit(200_000)).step<PayBackStep.Choose>().match?.outcome)
        assertEquals(
            PayBackOutcome.MoreThanOwed(listOf(PartFace(300_000, LocalDate.of(2026, 11, 2))), 100_000),
            open(debit(400_000)).step<PayBackStep.Choose>().match?.outcome,
        )

        borrowed(100_000, day = 10)
        val spread = open(debit(400_000)).step<PayBackStep.Choose>().match!!
        assertEquals(
            PayBackOutcome.Spread(listOf(PartFace(300_000, LocalDate.of(2026, 11, 2)), PartFace(100_000, LocalDate.of(2026, 11, 10)))),
            spread.outcome,
        )
        // Two loans open with Sneha: the reason row says what is still to give back, not one loan.
        assertEquals(2, spread.lenderLoans)
        assertEquals(400_000L, spread.lenderOutMinor)
    }

    @Test fun continueWithLentHandsOverWithTheFriendAndWritesNothing() = runTest {
        borrowed(300_000)
        val id = debit(300_000)
        val vm = open(id)
        vm.shown()

        vm.does(PayBackEvent.SidePicked(PayBackSide.LENT))
        assertEquals(PayBackSide.LENT, vm.step<PayBackStep.Choose>().chosen)
        vm.does(PayBackEvent.Continue)

        assertEquals(PayBackUiState.OpenLend(personId("Sneha Rao")), vm.state.first { it is PayBackUiState.OpenLend })
        assertEquals(ExpenseStatus.DETECTED, expenses.get(id)!!.status)
        assertTrue(dao.repaymentsOfCredit(id).isEmpty())
    }

    @Test fun continueWithPayingSnehaBackMarksTheSuggestedLoan() = runTest {
        val sneha = borrowed(300_000)
        borrowed(100_000, name = "Rahul Menon", day = 10)
        val id = debit(300_000)
        val vm = open(id)
        vm.shown()

        vm.does(PayBackEvent.Continue)

        assertEquals(PayBackUiState.Marked, vm.state.first { it == PayBackUiState.Marked })
        assertEquals(ExpenseStatus.GAVE_BACK, expenses.get(id)!!.status)
        assertEquals(listOf(sneha to 300_000L), dao.repaymentsOfCredit(id).map { it.loanId to it.amountMinor })
    }

    @Test fun anotherLoanOpensWhoWithTheSuggestedLoanFirstAndChosenAndBackReturns() = runTest {
        val older = borrowed(50_000, day = 1)
        val sneha = borrowed(300_000, note = "Rent share")
        val rahul = borrowed(100_000, name = "Rahul Menon", day = 16)
        val asha = borrowed(70_000, name = "Asha Iyer", day = 5)
        val vm = open(debit(300_000))
        vm.shown()

        vm.does(PayBackEvent.AnotherLoan)

        val who = vm.step<PayBackStep.Who>()
        assertEquals(listOf(sneha, older, asha, rahul), who.loans.map { it.loanId })
        assertEquals(LoanOption(sneha, "Sneha", 300_000, LocalDate.of(2026, 11, 2), "Rent share", 300_000), who.loans.first())
        assertEquals(sneha, who.chosenLoanId)
        // Sneha's ₹3,000 goes to the loan chosen alone.
        assertEquals(PayBackOutcome.InFull, who.outcome)
        assertTrue(vm.shown().canStepBack)

        vm.does(PayBackEvent.StepBack)
        assertEquals(PayBackSide.PAYING_BACK, vm.step<PayBackStep.Choose>().chosen)
    }

    @Test fun whoRefusesWithNoLoanChosenThenMarksTheOneChosen() = runTest {
        borrowed(300_000)
        val rahul = borrowed(100_000, name = "Rahul Menon", day = 10)
        val id = debit(45_000, payee = "Raj Kumar")
        val vm = open(id)
        vm.shown()

        vm.does(PayBackEvent.SidePicked(PayBackSide.PAYING_BACK))
        vm.does(PayBackEvent.Continue)
        assertNull(vm.step<PayBackStep.Who>().chosenLoanId)

        vm.does(PayBackEvent.MarkAsRepaid)
        val refused = vm.state.first { (it as? PayBackUiState.Shown)?.refusedSubmits == 1 } as PayBackUiState.Shown
        assertEquals(WhoError.CHOOSE, (refused.step as PayBackStep.Who).error)
        assertEquals(ExpenseStatus.DETECTED, expenses.get(id)!!.status)

        vm.does(PayBackEvent.LoanPicked(rahul))
        val picked = vm.step<PayBackStep.Who>()
        assertNull(picked.error)
        assertEquals(PayBackOutcome.StillOut(55_000), picked.outcome)

        vm.does(PayBackEvent.MarkAsRepaid)
        assertEquals(PayBackUiState.Marked, vm.state.first { it == PayBackUiState.Marked })
        assertEquals(listOf(rahul to 45_000L), dao.repaymentsOfCredit(id).map { it.loanId to it.amountMinor })
    }

    @Test fun moreThanOwedAsksWhatTheRestWasAndChooseOneBeforeLendingIt() = runTest {
        val sneha = borrowed(300_000)
        val id = debit(400_000)
        val vm = open(id)
        vm.shown()

        vm.does(PayBackEvent.Continue)

        val extra = vm.step<PayBackStep.Extra>()
        assertEquals(
            PayBackStep.Extra(
                friend = "Sneha",
                owedMinor = 300_000,
                leftoverMinor = 100_000,
                parts = listOf(PartFace(300_000, LocalDate.of(2026, 11, 2))),
                chosen = null,
            ),
            extra,
        )
        // Nothing is written until the rest is answered.
        assertEquals(ExpenseStatus.DETECTED, expenses.get(id)!!.status)

        vm.does(PayBackEvent.MarkAsRepaid)
        val refused = vm.state.first { (it as? PayBackUiState.Shown)?.refusedSubmits == 1 } as PayBackUiState.Shown
        assertTrue((refused.step as PayBackStep.Extra).showError)

        vm.does(PayBackEvent.ExtraPicked(ExtraAnswer.LEND_IT))
        assertEquals(false, vm.step<PayBackStep.Extra>().showError)
        vm.does(PayBackEvent.MarkAsRepaid)

        assertEquals(PayBackUiState.Marked, vm.state.first { it == PayBackUiState.Marked })
        assertEquals(listOf(sneha to 300_000L), dao.repaymentsOfCredit(id).map { it.loanId to it.amountMinor })
        val rest = dao.loans().single { it.fromDebitId == id }
        assertEquals(LoanDirection.LENT, rest.direction)
        assertEquals(100_000L, rest.amountMinor)
    }

    @Test fun backOnMoreThanOwedReturnsToTheStepBeforeAndNotALoanLendsNothing() = runTest {
        borrowed(300_000)
        val rahul = borrowed(100_000, name = "Rahul Menon", day = 10)
        val id = debit(400_000)
        val vm = open(id)
        vm.shown()

        vm.does(PayBackEvent.AnotherLoan)
        vm.does(PayBackEvent.LoanPicked(rahul))
        vm.does(PayBackEvent.MarkAsRepaid)
        assertEquals(300_000L, vm.step<PayBackStep.Extra>().leftoverMinor)

        // Opened from Who did you pay back?, Back returns there; from there, to the choice.
        vm.does(PayBackEvent.StepBack)
        assertEquals(rahul, vm.step<PayBackStep.Who>().chosenLoanId)

        vm.does(PayBackEvent.MarkAsRepaid)
        vm.step<PayBackStep.Extra>()
        vm.does(PayBackEvent.ExtraPicked(ExtraAnswer.LEAVE_OUT))
        vm.does(PayBackEvent.MarkAsRepaid)

        assertEquals(PayBackUiState.Marked, vm.state.first { it == PayBackUiState.Marked })
        assertEquals(ExpenseStatus.GAVE_BACK, expenses.get(id)!!.status)
        assertTrue(dao.loans().none { it.fromDebitId == id })
    }

    @Test fun aLoanClosedMeanwhileReturnsToWhoWithNoLoanChosen() = runTest {
        val sneha = borrowed(300_000)
        borrowed(100_000, name = "Rahul Menon", day = 10)
        val id = debit(300_000)
        val vm = viewModels.keep { PayBackViewModel(id, expenses, loans, test.clock, SavedStateHandle()) }
        val watching: Job = backgroundScope.launch { vm.state.collect {} }
        vm.shown()
        vm.does(PayBackEvent.AnotherLoan)
        assertEquals(sneha, vm.step<PayBackStep.Who>().chosenLoanId)

        // The page stops reading (nobody watches it), and Sneha's loan is given back by hand meanwhile.
        watching.cancel()
        advanceTimeBy(STOP_TIMEOUT_MILLIS + 1)
        loans.markRepaid(sneha)
        vm.does(PayBackEvent.MarkAsRepaid)

        backgroundScope.launch { vm.state.collect {} }
        val shown = vm.state.first { ((it as? PayBackUiState.Shown)?.step as? PayBackStep.Who)?.error == WhoError.CHANGED } as PayBackUiState.Shown
        val who = shown.step as PayBackStep.Who
        assertNull(who.chosenLoanId)
        assertEquals(1, shown.refusedSubmits)
        assertEquals(ExpenseStatus.DETECTED, expenses.get(id)!!.status)
    }

    @Test fun aPaymentThatCannotPayBackSaysWhy() = runTest {
        borrowed(300_000)
        suspend fun reason(id: Long): PayBackUiState = open(id).state.first { it is PayBackUiState.Cannot }

        assertEquals(PayBackUiState.Cannot(PayBackRefusal.GONE), reason(9_999))
        // Money in is no payment: it says what a gone payment says.
        assertEquals(PayBackUiState.Cannot(PayBackRefusal.GONE), reason(debit(300_000, direction = Direction.CREDIT)))
        assertEquals(PayBackUiState.Cannot(PayBackRefusal.CARD_BILL), reason(debit(300_000, category = Category.CARD_BILL)))
        assertEquals(PayBackUiState.Cannot(PayBackRefusal.ALREADY), reason(debit(300_000, status = ExpenseStatus.GAVE_BACK)))
        assertEquals(
            PayBackUiState.Cannot(PayBackRefusal.MOVED, movedTo = "USD"),
            reason(debit(300_000, status = ExpenseStatus.MOVED, movedTo = "USD")),
        )
        assertEquals(PayBackUiState.Cannot(PayBackRefusal.CURRENCY), reason(debit(300_000, currency = "EUR")))
        val lent = debit(300_000)
        loans.lendPayment(lent, PersonChoice.Typed("Priya Nair"), null)
        assertEquals(PayBackUiState.Cannot(PayBackRefusal.LENT), reason(lent))
    }

    @Test fun nothingBorrowedOpenSaysSoAndAPaymentMarkedElsewhereTurnsToNothingToMark() = runTest {
        assertEquals(PayBackUiState.Cannot(PayBackRefusal.NOTHING_OPEN), open(debit(300_000)).state.first { it is PayBackUiState.Cannot })

        val sneha = borrowed(300_000)
        val id = debit(300_000)
        val vm = open(id)
        vm.shown()
        loans.repayFromDebit(id, sneha, extra = null)

        assertEquals(PayBackUiState.Cannot(PayBackRefusal.ALREADY), vm.state.first { it is PayBackUiState.Cannot })
    }

    @Test fun onlyLoansInThePaymentsCurrencyAreOffered() = runTest {
        val rupees = borrowed(300_000)
        borrowed(5_000, currency = "USD")
        borrowed(9_000, name = "Rahul Menon", currency = "USD")
        val vm = open(debit(45_000, payee = "Raj Kumar"))

        val choose = vm.step<PayBackStep.Choose>()
        assertEquals(300_000L, choose.owedMinor)
        assertEquals(1, choose.lenders)
        assertEquals("Sneha", choose.onlyLender)

        vm.does(PayBackEvent.SidePicked(PayBackSide.PAYING_BACK))
        vm.does(PayBackEvent.Continue)
        assertEquals(listOf(rupees), vm.step<PayBackStep.Who>().loans.map { it.loanId })
    }

    @Test fun theStepAndTheChoicesAreKeptWhileAndroidStopsTheApp() = runTest {
        borrowed(300_000)
        val rahul = borrowed(100_000, name = "Rahul Menon", day = 10)
        val id = debit(400_000)
        val saved = SavedStateHandle()
        val first = open(id, saved)
        first.shown()
        first.does(PayBackEvent.AnotherLoan)
        first.does(PayBackEvent.LoanPicked(rahul))
        first.does(PayBackEvent.MarkAsRepaid)
        first.step<PayBackStep.Extra>()
        first.does(PayBackEvent.ExtraPicked(ExtraAnswer.LEAVE_OUT))
        first.step<PayBackStep.Extra>()

        val again = open(id, saved)

        assertEquals(ExtraAnswer.LEAVE_OUT, again.step<PayBackStep.Extra>().chosen)
        again.does(PayBackEvent.StepBack)
        assertEquals(rahul, again.step<PayBackStep.Who>().chosenLoanId)
    }

    /** The app stopped between the marking and the result: it comes back to the result, not to "already" paid back. */
    @Test fun aPaymentMarkedAsAndroidStopsTheAppEndsInItsResult() = runTest {
        borrowed(300_000)
        val id = debit(300_000)
        val saved = SavedStateHandle()
        val first = open(id, saved)
        first.shown()
        first.does(PayBackEvent.Continue)
        first.state.first { it == PayBackUiState.Marked }
        assertEquals(ExpenseStatus.GAVE_BACK, expenses.get(id)!!.status)

        val shown = mutableListOf<PayBackUiState>()
        val again = open(id, saved)
        backgroundScope.launch { again.state.collect { shown += it } }
        again.state.first { it == PayBackUiState.Marked }

        assertEquals("nothing else is shown on the way", emptyList<PayBackUiState>(), shown - setOf(PayBackUiState.Loading, PayBackUiState.Marked))
        // The same page opened anew has nothing to finish: it says why there is nothing to mark.
        assertEquals(PayBackUiState.Cannot(PayBackRefusal.ALREADY), open(id).state.first { it is PayBackUiState.Cannot })
    }

    /** The app stopped before anything was stored: the page is back as it was left, and can be marked. */
    @Test fun aPaymentNotYetMarkedAsAndroidStopsTheAppCanBeMarkedAgain() = runTest {
        borrowed(300_000)
        val rahul = borrowed(100_000, name = "Rahul Menon", day = 10)
        val id = debit(100_000)
        val again = open(id, SavedStateHandle(mapOf("payback_choosing" to true, "payback_chosen_loan" to rahul, "payback_saving" to true)))

        assertEquals(rahul, again.step<PayBackStep.Who>().chosenLoanId)
        again.does(PayBackEvent.MarkAsRepaid)
        again.state.first { it == PayBackUiState.Marked }
        assertEquals(ExpenseStatus.GAVE_BACK, expenses.get(id)!!.status)
    }

    private companion object {
        /** How long the screen's state keeps reading after nobody watches it (PayBackViewModel). */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
