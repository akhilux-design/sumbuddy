package com.expenses.app.ui.screens.settle

import android.app.Application
import com.expenses.app.data.category.Category
import com.expenses.app.groups.G1
import com.expenses.app.groups.G2
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.M_ME
import com.expenses.app.groups.M_ME2
import com.expenses.app.groups.M_RAHUL
import com.expenses.app.groups.M_RAHUL2
import com.expenses.app.groups.RAHUL_USER
import com.expenses.app.groups.data.SettleMethod
import com.expenses.app.groups.match.groupExpense
import com.expenses.app.groups.match.seedGoaWithRahul
import com.expenses.app.groups.match.smsCredit
import com.expenses.app.groups.match.smsDebit
import com.expenses.app.groups.match.untrackedAccount
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.PersonChoice
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.components.AvatarColor
import java.time.Duration
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Money received (design 03-getting-paid-back/02; docs/groups-build-plan.md 4.4 task 4). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class PaymentMatchViewModelTest {
    private val env = GroupsTestEnv()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        env.close()
        Dispatchers.resetMain()
    }

    private fun viewModel(creditId: Long) = PaymentMatchViewModel(creditId, env.groups, env.expenses, env.clock)

    private suspend fun PaymentMatchViewModel.settled(): PaymentMatchUiState = state.first { it != PaymentMatchUiState.Loading }

    /** [id]'s row as money read from [app]'s notification (1.0.0 part A): no SMS id, no text, the app named. */
    private suspend fun fromNotification(id: Long, app: String): Long {
        val row = env.expenses.get(id)!!
        env.expenses.update(row.copy(notificationApp = app, smsSender = app, smsId = null, originalMessage = null))
        return id
    }

    @Test fun anUnclearCreditAsksAboutTheFriendWhoOwesThatAmount() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        val credit = env.smsCredit(120_000, "IMPS 1234", at = env.clock.instant().minus(Duration.ofMinutes(5)))
        val vm = viewModel(credit)
        backgroundScope.launch { vm.state.collect {} }

        val shown = vm.settled() as PaymentMatchUiState.Shown

        assertEquals(120_000L, shown.amountMinor)
        assertEquals(5L, shown.minutesAgo)
        assertEquals("Rahul", shown.friendName)
        assertEquals("R", shown.friendInitial)
        assertEquals(OwedFor.Group("Flat 302"), shown.owedFor)
        assertEquals(120_000L, shown.owedMinor)
        // Rahul's colour, as on the Group page and Groups: the first friend stored is green.
        assertEquals(AvatarColor.Green, shown.friendAvatar)
    }

    @Test fun yesClearsItAndOpensAllSquare() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        val credit = env.smsCredit(120_000, "IMPS 1234")
        val vm = viewModel(credit)
        backgroundScope.launch { vm.state.collect {} }
        vm.settled()

        vm.onEvent(PaymentMatchEvent.Yes)

        assertEquals(PaymentMatchUiState.Cleared(G1, M_RAHUL, 120_000), vm.state.first { it is PaymentMatchUiState.Cleared })
        val settlement = env.groups.observeGroup(G1).first()!!.settlements.single()
        assertEquals(M_RAHUL, settlement.fromMemberId)
        assertEquals(M_ME, settlement.toMemberId)
        assertEquals(SettleMethod.UPI, settlement.method)
        assertTrue(settlement.matchedFromSms)
        assertNotNull(settlement.confirmedAt)
    }

    /** 1.0.0 part I (build/keep/v1.0.0/spec-I.md b10): "Yes, clear it" is the second way a credit settles a balance. */
    @Test fun yesTakesTheMoneyInOutOfIncomeAndOffTheQuestionList() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        val credit = env.smsCredit(120_000, "IMPS 1234")
        assertNotNull(env.expenses.countAsIncome(credit, Category.OTHER_INCOME, everyTime = false))
        val forgotten = ArrayList<Long>()
        val vm = PaymentMatchViewModel(credit, env.groups, env.expenses, env.clock, forgetIncomeAsk = { forgotten += it })
        backgroundScope.launch { vm.state.collect {} }
        vm.settled()
        // Asked only: still income until the answer.
        assertEquals(120_000L, env.expenses.observeMonthIncome(YearMonth.of(2026, 11)).first())
        assertTrue(forgotten.isEmpty())

        vm.onEvent(PaymentMatchEvent.Yes)
        vm.state.first { it is PaymentMatchUiState.Cleared }

        assertEquals(0L, env.expenses.observeMonthIncome(YearMonth.of(2026, 11)).first())
        assertEquals(Category.OTHER, env.expenses.get(credit)!!.category)
        assertEquals(listOf(credit), forgotten)
        env.groups.deleteSettlement(env.groups.observeGroup(G1).first()!!.settlements.single().id)
        assertEquals(0L, env.expenses.observeMonthIncome(YearMonth.of(2026, 11)).first())
    }

    @Test fun aFriendOwingInTwoGroupsIsAskedAboutBoth() = runTest {
        env.seedGroup()
        env.seedGoaWithRahul()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        env.groupExpense(G2, M_ME2, 160_000, listOf(M_ME2, M_RAHUL2))
        val credit = env.smsCredit(200_000, null)
        val vm = viewModel(credit)
        backgroundScope.launch { vm.state.collect {} }

        assertEquals(OwedFor.Several(2), (vm.settled() as PaymentMatchUiState.Shown).owedFor)

        vm.onEvent(PaymentMatchEvent.Yes)

        // One screen, naming the group with the largest transfer.
        assertEquals(PaymentMatchUiState.Cleared(G1, M_RAHUL, 200_000), vm.state.first { it is PaymentMatchUiState.Cleared })
        assertEquals(1, env.groups.observeGroup(G1).first()!!.settlements.size)
        assertEquals(1, env.groups.observeGroup(G2).first()!!.settlements.size)
    }

    @Test fun moneyThatMatchesNobodyIsGone() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        val credit = env.smsCredit(99_900, "Rahul")
        val vm = viewModel(credit)
        backgroundScope.launch { vm.state.collect {} }

        assertEquals(PaymentMatchUiState.Gone, vm.settled())
    }

    @Test fun moneyIntoAnAccountSwitchedOffIsGoneAndCannotBeCleared() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        val credit = env.smsCredit(120_000, "IMPS 1234", accountId = env.untrackedAccount())
        val vm = viewModel(credit)
        backgroundScope.launch { vm.state.collect {} }

        assertEquals(PaymentMatchUiState.Gone, vm.settled())
        vm.onEvent(PaymentMatchEvent.Yes)

        assertTrue(env.groups.observeGroup(G1).first()!!.settlements.isEmpty())
    }

    /** W4 review (BW4-1): an SMS's money names no app; the name was unclear, so the reason row is "Same amount". */
    @Test fun anSmsCreditNamesNoAppAndAnUnclearNameIsSameAmount() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        val vm = viewModel(env.smsCredit(120_000, "IMPS 1234"))
        backgroundScope.launch { vm.state.collect {} }

        val shown = vm.settled() as PaymentMatchUiState.Shown
        assertNull(shown.app)
        assertNull(shown.payerName)
    }

    /** W4 review (BW4-1): money read from Google Pay's notification names the app; an unclear name stays "Same amount". */
    @Test fun aPaymentAppsCreditNamesTheApp() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        val vm = viewModel(fromNotification(env.smsCredit(120_000, null), GPAY))
        backgroundScope.launch { vm.state.collect {} }

        val shown = vm.settled() as PaymentMatchUiState.Shown
        assertEquals(PaymentApps.of(GPAY), shown.app)
        assertNull(shown.payerName)
    }

    /**
     * W4 review (BW4-2): an HDFC alert email "Rahul Menon paid you ₹1,200" names Rahul clearly; it is asked about only
     * because it came by email (BW3-6), so the reason row is "Same name" with the name, not "the name was unclear".
     */
    @Test fun anEmailCreditWithAClearNameIsAskedAboutBySameName() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        val vm = viewModel(fromNotification(env.smsCredit(120_000, "Rahul Menon"), GMAIL))
        backgroundScope.launch { vm.state.collect {} }

        val shown = vm.settled() as PaymentMatchUiState.Shown
        assertEquals(PaymentApps.of(GMAIL), shown.app)
        assertEquals("Rahul Menon", shown.payerName)
    }

    /** W4 review (BW4-2): an SMS naming Rahul clearly, asked about because a loan is open with him: "Same name". */
    @Test fun anSmsCreditWithAClearNameIsSameName() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        val vm = viewModel(env.smsCredit(120_000, "RAHUL MENON"))
        backgroundScope.launch { vm.state.collect {} }

        val shown = vm.settled() as PaymentMatchUiState.Shown
        assertNull(shown.app)
        assertEquals("RAHUL MENON", shown.payerName)
    }

    /** W4 review (BW4-3): Yes on money read from a notification tells All square which app it was. */
    @Test fun yesOnANotificationsCreditTellsAllSquareTheApp() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        val vm = viewModel(fromNotification(env.smsCredit(120_000, null), GPAY))
        backgroundScope.launch { vm.state.collect {} }
        vm.settled()

        vm.onEvent(PaymentMatchEvent.Yes)

        assertEquals(PaymentMatchUiState.Cleared(G1, M_RAHUL, 120_000, app = GPAY), vm.state.first { it is PaymentMatchUiState.Cleared })
    }

    // ---- W14 review, BW14a-2 and BW14a-14: money in a loan uses is no friend settling up ----

    private val loans by lazy { LendRepository(env.db.lendDao(), env.expenses, env.transactions, env.clock) }

    private fun withLoans(creditId: Long) =
        PaymentMatchViewModel(creditId, env.groups, env.expenses, env.clock, usedByLoan = loans.observeUsesMoneyIn(creditId))

    private suspend fun settlements() = env.groups.observeGroup(G1).first()!!.settlements

    /** Asked, then the person says Rahul lent it: the question is over, and "Yes, clear it" on a page left open settles nothing. */
    @Test fun moneyThatWasBorrowedIsGoneUntilItIsNotBorrowed() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        val credit = env.smsCredit(120_000, "RAHUL MENON")
        val vm = withLoans(credit)
        // A page that does not know of the loan (the check in Yes stands alone).
        val leftOpen = viewModel(credit)
        backgroundScope.launch { vm.state.collect {} }
        backgroundScope.launch { leftOpen.state.collect {} }
        assertTrue(vm.settled() is PaymentMatchUiState.Shown)
        assertTrue(leftOpen.settled() is PaymentMatchUiState.Shown)

        val loan = loans.borrowPayment(credit, PersonChoice.Known(RAHUL_USER, "Rahul"), note = null)!!
        assertEquals(PaymentMatchUiState.Gone, vm.state.first { it !is PaymentMatchUiState.Shown })
        vm.onEvent(PaymentMatchEvent.Yes)
        leftOpen.onEvent(PaymentMatchEvent.Yes)
        assertTrue(settlements().isEmpty())
        // Opened anew from the notification.
        assertEquals(PaymentMatchUiState.Gone, withLoans(credit).also { again -> backgroundScope.launch { again.state.collect {} } }.settled())

        // "Not borrowed": it may be Rahul settling up again.
        loans.deleteLoan(loan)
        vm.state.first { it is PaymentMatchUiState.Shown }
        vm.onEvent(PaymentMatchEvent.Yes)
        vm.state.first { it is PaymentMatchUiState.Cleared }
        assertEquals(120_000L, settlements().single().amountMinor)
    }

    @Test fun moneyThatPaidALoanBackIsGoneUntilItIsNotARepayment() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        val lent = loans.lendPayment(env.smsPayment(120_000, "Rahul"), PersonChoice.Typed("Asha"), note = null)!!
        val credit = env.smsCredit(120_000, "RAHUL MENON")
        val vm = withLoans(credit)
        backgroundScope.launch { vm.state.collect {} }
        vm.state.first { it is PaymentMatchUiState.Shown }

        assertNotNull(loans.repayFromCredit(credit, lent))
        assertEquals(PaymentMatchUiState.Gone, vm.state.first { it !is PaymentMatchUiState.Shown })
        vm.onEvent(PaymentMatchEvent.Yes)
        assertTrue(settlements().isEmpty())

        assertTrue(loans.unmarkCredit(credit))
        assertTrue(vm.state.first { it is PaymentMatchUiState.Shown } is PaymentMatchUiState.Shown)
    }

    /**
     * W14 review (BW14a-13): "No, something else" is remembered whatever the money was read from, so that no later report of
     * it, the bank's SMS or an app's alert, settles the balance.
     */
    @Test fun noIsRememberedForEveryLaterReport() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        val fromEmail = fromNotification(env.smsCredit(120_000, "RAHUL MENON"), GMAIL)
        val fromTheBank = env.smsCredit(120_001, "RAHUL MENON")

        for (credit in listOf(fromEmail, fromTheBank)) viewModel(credit).onEvent(PaymentMatchEvent.No)

        // The answer is saved on the database's own threads.
        withContext(Dispatchers.Default) {
            withTimeout(5_000) { while (!env.expenses.saidNotPaidBack(fromEmail) || !env.expenses.saidNotPaidBack(fromTheBank)) delay(10) }
        }
        assertTrue(env.groups.observeGroup(G1).first()!!.settlements.isEmpty())
        // The mark is no payer rule, and the money in is what it was.
        assertNull(env.expenses.incomeRuleOf(env.expenses.get(fromEmail)!!))
        assertEquals(Category.OTHER, env.expenses.get(fromEmail)!!.category)
    }

    @Test fun aDebitIsNeverMoneyReceived() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        val debit = env.smsDebit(120_000, "rahul@okhdfc", env.clock.instant())
        val vm = viewModel(debit)
        backgroundScope.launch { vm.state.collect {} }

        assertEquals(PaymentMatchUiState.Gone, vm.settled())
    }

    private companion object {
        const val GMAIL = "com.google.android.gm"
        const val GPAY = "com.google.android.apps.nbu.paisa.user"
    }
}
