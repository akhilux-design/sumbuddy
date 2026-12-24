package com.expenses.app.ui.screens.lend

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.nov
import com.expenses.app.groups.G1
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.M_ME
import com.expenses.app.groups.M_RAHUL
import com.expenses.app.groups.match.groupExpense
import com.expenses.app.groups.match.observeGroupDetails
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.MatchReason
import com.expenses.app.lend.PersonChoice
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.app.ui.screens.settle.OwedFor
import com.expenses.parser.Direction
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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
 * Money received for a loan (design/spec/screens/03-getting-paid-back 77, 81 to 84, 87, 89, 90): which question opens,
 * the lines of B 31 to B 34, what Yes and Mark as repaid write, and that No and the group's way change nothing. Today
 * is Monday 16 Nov 2026 (TestClock); Rahul owes ₹6,500 (₹5,000 paid to "Rahul Menon" on 12 Nov, ₹1,500 by hand on 14
 * Nov), Priya ₹2,500 (16 Nov).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class RepaidMatchViewModelTest {
    private val env = GroupsTestEnv()
    private val loans = LendRepository(env.db.lendDao(), env.expenses, env.transactions, env.clock)
    private val viewModels = ClearedViewModels()
    private val nov12 = LocalDate.of(2026, 11, 12)
    private val nov14 = LocalDate.of(2026, 11, 14)
    private val nov16 = LocalDate.of(2026, 11, 16)

    /**
     * Main is one thread, as on a phone: the test's own. With an unconfined Main the page was still being worked out on
     * a database thread while the test tapped, so the tap's change waited for that thread and the page read just after
     * was the one from before it.
     */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        env.close()
    }

    private suspend fun payment(amount: Long, payee: String, day: Int): Long = env.expenses.insert(
        Expense(
            amountMinor = amount, direction = Direction.DEBIT, counterparty = payee, category = Category.OTHER,
            occurredAt = nov(day, 9, 12), source = ExpenseSource.SMS, status = ExpenseStatus.DETECTED, paidWith = PaidWith.UPI,
            smsId = amount + day, smsReceivedAt = nov(day, 9, 12), smsSender = "VM-HDFCBK", originalMessage = "Rs debited",
        ),
    )

    private suspend fun credit(
        amount: Long,
        from: String?,
        direction: Direction = Direction.CREDIT,
        currency: String = Expense.INR,
        smsId: Long = 900 + amount,
    ): Long = env.expenses.insert(
        Expense(
            amountMinor = amount, direction = direction, counterparty = from, category = Category.OTHER, occurredAt = nov(16, 11, 58),
            source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, paidWith = PaidWith.UPI, smsId = smsId, currency = currency,
            smsReceivedAt = nov(16, 11, 58), smsSender = "VM-HDFCBK", originalMessage = "Rs credited",
        ),
    )

    /** The sample: returns Rahul's two loans and Priya's, oldest first. */
    private suspend fun lend(): List<Long> = listOf(
        loans.lendPayment(payment(500_000, "Rahul Menon", 12), PersonChoice.Typed("Rahul Menon"), "Bike repair")!!,
        loans.addLoan(PersonChoice.Typed("Rahul Menon"), 150_000, nov14, "Concert tickets")!!,
        loans.lendPayment(payment(250_000, "Priya Nair", 16), PersonChoice.Typed("Priya Nair"), null)!!,
    )

    private fun TestScope.open(
        creditId: Long,
        savedState: SavedStateHandle = SavedStateHandle(),
        lending: LendRepository = loans,
    ): RepaidMatchViewModel {
        val vm = viewModels.keep {
            RepaidMatchViewModel(creditId, env.expenses, lending, env.clock, savedState, groupDetails = env.groups.observeGroupDetails())
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    /** Does [event], and lets Main show what it changed before the next. */
    private fun RepaidMatchViewModel.does(event: RepaidMatchEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    private suspend fun RepaidMatchViewModel.shown(): RepaidMatchUiState.Shown =
        state.first { it is RepaidMatchUiState.Shown } as RepaidMatchUiState.Shown

    private suspend fun RepaidMatchViewModel.step(): RepaidStep = shown().step

    @Test fun moneyNamingAFriendOpensOnTheQuestionWithTheLoanSuggested() = runTest {
        val (bike) = lend()
        val shown = open(credit(200_000, "RAHUL MENON")).shown()
        val rahul = loans.observeLoan(bike).first()!!.person.id

        assertEquals(
            RepaidStep.Question(
                loan = LoanFace(bike, "Rahul", "R", AvatarColor.Green, 500_000, nov12, 500_000, rahul),
                reason = MatchReason.SAME_NAME,
                smsName = "RAHUL MENON",
                outcome = RepaidOutcome.StillOut(300_000),
            ),
            shown.step,
        )
        assertEquals(200_000L, shown.header.amountMinor)
        assertEquals(2L, shown.header.minutesAgo)
        assertTrue(!shown.canStepBack)
    }

    @Test fun theLinesOfB32ToB34() = runTest {
        lend()
        // The amount Priya owes, from nobody named: in full, Same amount.
        val inFull = open(credit(250_000, "NEFT 0042")).step() as RepaidStep.Question
        assertEquals(MatchReason.SAME_AMOUNT, inFull.reason)
        assertEquals("Priya", inFull.loan.friend)
        assertEquals(RepaidOutcome.InFull, inFull.outcome)
        // More than the loan: the rest goes to Rahul's loan of 14 Nov.
        val spread = open(credit(600_000, "RAHUL MENON")).step() as RepaidStep.Question
        assertEquals(RepaidOutcome.Spread(listOf(PartFace(500_000, nov12), PartFace(100_000, nov14))), spread.outcome)
        // More than everything Rahul owes.
        val leftOver = open(credit(700_000, "RAHUL MENON")).step() as RepaidStep.Question
        assertEquals(RepaidOutcome.LeftOver("Rahul", 650_000, 50_000), leftOver.outcome)
    }

    /**
     * W4 review (BW4-1; the A 15 / H 246 sample): ₹2,000 in from "Rahul Menon" read from a Google Pay notification names
     * the app, so the screen says the notification, not an SMS, named him; an SMS's money names no app.
     */
    @Test fun moneyReadFromANotificationNamesTheApp() = runTest {
        lend()
        val fromSms = credit(200_000, "RAHUL MENON")
        val googlePay = credit(250_000, "NEFT 0042").let { id ->
            val row = env.expenses.get(id)!!
            env.expenses.update(row.copy(notificationApp = GPAY, smsSender = GPAY, smsId = null, originalMessage = null))
            id
        }

        assertNull(open(fromSms).shown().header.app)
        val shown = open(googlePay).shown()
        assertEquals(PaymentApps.of(GPAY), shown.header.app)
        assertEquals(MatchReason.SAME_AMOUNT, (shown.step as RepaidStep.Question).reason)
    }

    @Test fun yesWritesThePartsAndEndsMarked() = runTest {
        val (bike, concert) = lend()
        val money = credit(600_000, "RAHUL MENON")
        val vm = open(money)
        vm.shown()

        vm.does(RepaidMatchEvent.Yes)

        assertEquals(RepaidMatchUiState.Marked, vm.state.first { it == RepaidMatchUiState.Marked })
        val parts = env.db.lendDao().repaymentsOfCredit(money).associate { it.loanId to it.amountMinor }
        assertEquals(mapOf(bike to 500_000L, concert to 100_000L), parts)
    }

    @Test fun noFriendSuggestedOpensWhoPaidYouBackWithNothingChosen() = runTest {
        val (bike, concert, priya) = lend()
        val step = open(credit(100_000, from = null)).step() as RepaidStep.Choose

        assertEquals(listOf(priya, bike, concert), step.loans.map { it.loanId })
        assertEquals(LoanOption(bike, "Rahul", 500_000, nov12, "Bike repair", 500_000), step.loans[1])
        assertEquals(LoanOption(priya, "Priya", 250_000, nov16, null, 250_000), step.loans[0])
        assertNull(step.chosenLoanId)
    }

    @Test fun anotherLoanOrPersonChoosesTheSuggestedOneFirstAndBackReturnsToTheQuestion() = runTest {
        val (bike, concert, priya) = lend()
        val vm = open(credit(200_000, "RAHUL MENON"))
        vm.shown()

        vm.does(RepaidMatchEvent.AnotherLoan)
        val choosing = vm.shown()
        val step = choosing.step as RepaidStep.Choose
        assertEquals(listOf(bike, concert, priya), step.loans.map { it.loanId })
        assertEquals(bike, step.chosenLoanId)
        assertTrue(choosing.canStepBack)

        vm.does(RepaidMatchEvent.StepBack)
        assertTrue(vm.step() is RepaidStep.Question)
    }

    @Test fun whoPaidYouBackAndTheLoanChosenComeBackAfterAndroidStopsTheApp() = runTest {
        val (bike, concert) = lend()
        val money = credit(200_000, "RAHUL MENON")
        val saved = SavedStateHandle()
        val first = open(money, saved)
        first.shown()
        first.does(RepaidMatchEvent.AnotherLoan)
        first.does(RepaidMatchEvent.LoanPicked(concert))
        assertEquals(concert, (first.step() as RepaidStep.Choose).chosenLoanId)

        // Only what the handle kept comes back in the new process.
        val again = open(money, SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) }))
        val shown = again.shown()
        assertEquals(concert, (shown.step as RepaidStep.Choose).chosenLoanId)
        assertTrue(shown.canStepBack)
        again.does(RepaidMatchEvent.StepBack)
        assertEquals(bike, (again.step() as RepaidStep.Question).loan.loanId)
    }

    @Test fun markAsRepaidWithNoLoanChosenSaysChooseALoanThenMarksThePickedOne() = runTest {
        val (_, concert) = lend()
        val money = credit(100_000, from = null)
        val vm = open(money)
        vm.shown()

        vm.does(RepaidMatchEvent.MarkChosen)
        val refused = vm.shown()
        assertTrue((refused.step as RepaidStep.Choose).showError)
        assertEquals(1, refused.refusedSubmits)
        assertTrue(env.db.lendDao().repaymentsOfCredit(money).isEmpty())

        vm.does(RepaidMatchEvent.LoanPicked(concert))
        assertTrue(!(vm.step() as RepaidStep.Choose).showError)
        vm.does(RepaidMatchEvent.MarkChosen)
        vm.state.first { it == RepaidMatchUiState.Marked }
        assertEquals(listOf(concert to 100_000L), env.db.lendDao().repaymentsOfCredit(money).map { it.loanId to it.amountMinor })
    }

    @Test fun noChangesNothing() = runTest {
        lend()
        val money = credit(200_000, "RAHUL MENON")
        val vm = open(money)
        vm.shown()

        vm.does(RepaidMatchEvent.No)

        assertTrue(vm.step() is RepaidStep.Question)
        assertTrue(env.db.lendDao().repaymentsOfCredit(money).isEmpty())
    }

    @Test fun nothingToMarkWithNoOpenLoanForADebitOrMoneyAlreadyMarked() = runTest {
        assertEquals(RepaidMatchUiState.NothingToMark, open(credit(200_000, "RAHUL MENON")).state.first { it != RepaidMatchUiState.Loading })
        val (bike) = lend()
        assertEquals(RepaidMatchUiState.NothingToMark, open(credit(300_000, "X", Direction.DEBIT)).state.first { it != RepaidMatchUiState.Loading })
        val marked = credit(200_001, "RAHUL MENON")
        loans.repayFromCredit(marked, bike)
        assertEquals(RepaidMatchUiState.NothingToMark, open(marked).state.first { it != RepaidMatchUiState.Loading })
    }

    @Test fun aLoanAndAGroupBalanceAskWhichAndTheGroupChangesNothingHere() = runTest {
        // Rahul owes ₹1,200 in Flat 302 and has a ₹5,000 loan open.
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        val loan = loans.addLoan(PersonChoice.Typed("Rahul"), 500_000, nov12, null)!!
        val money = credit(120_000, "Rahul")
        val vm = open(money)

        assertEquals(
            RepaidStep.LoanOrGroup(
                sameFriend = "Rahul",
                loanFriend = "Rahul",
                loanFriends = 1,
                loanOwedMinor = 500_000,
                groupFriend = "Rahul",
                groupOwedMinor = 120_000,
                owedFor = OwedFor.Group("Flat 302"),
                chosen = RepaidSide.LOAN,
                samePersonId = loans.observeLoan(loan).first()!!.person.id,
            ),
            vm.step(),
        )

        vm.does(RepaidMatchEvent.SidePicked(RepaidSide.GROUP))
        assertEquals(RepaidSide.GROUP, (vm.step() as RepaidStep.LoanOrGroup).chosen)
        vm.does(RepaidMatchEvent.Continue)
        assertEquals(RepaidMatchUiState.OpenGroup, vm.state.first { it == RepaidMatchUiState.OpenGroup })
        assertTrue(env.db.lendDao().repaymentsOfCredit(money).isEmpty())
    }

    @Test fun continueWithTheLoanMarksTheLoanSuggested() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        val loan = loans.addLoan(PersonChoice.Typed("Rahul"), 500_000, nov12, null)!!
        val money = credit(120_000, "Rahul")
        val vm = open(money)
        vm.shown()

        vm.does(RepaidMatchEvent.Continue)

        vm.state.first { it == RepaidMatchUiState.Marked }
        assertEquals(listOf(loan to 120_000L), env.db.lendDao().repaymentsOfCredit(money).map { it.loanId to it.amountMinor })
        // The group balance is left as it was.
        assertEquals(120_000L, env.groups.observeGroup(G1).first()!!.members.single { it.member.id == M_RAHUL }.pairMinor)
    }

    // ---- 1.0.0 part E1 (spec-E.md b11, E 111): the third answer. ----

    @Test fun rahulLentMeThisOpensBorrowedFromAFriendWithRahulAndWritesNothing() = runTest {
        val (bike) = lend()
        val money = credit(200_000, "RAHUL MENON")
        val vm = open(money)
        vm.shown()

        vm.does(RepaidMatchEvent.FriendLent)

        val rahul = loans.observeLoan(bike).first()!!.person.id
        assertEquals(RepaidMatchUiState.OpenBorrow(rahul), vm.state.first { it is RepaidMatchUiState.OpenBorrow })
        assertTrue(env.db.lendDao().repaymentsOfCredit(money).isEmpty())
        assertNull(env.db.lendDao().loanOfPayment(money))
        assertEquals(ExpenseStatus.ADDED, env.expenses.get(money)!!.status)
    }

    @Test fun onALoanOrAGroupTheThirdAnswerNamesTheFriendOnlyWhenOneFriendIsNamed() = runTest {
        env.seedGroup()
        env.groupExpense(G1, M_ME, 240_000, listOf(M_ME, M_RAHUL))
        val loan = loans.addLoan(PersonChoice.Typed("Rahul"), 500_000, nov12, null)!!
        val vm = open(credit(120_000, "Rahul"))
        vm.shown()

        vm.does(RepaidMatchEvent.FriendLent)

        val rahul = loans.observeLoan(loan).first()!!.person.id
        assertEquals(RepaidMatchUiState.OpenBorrow(rahul), vm.state.first { it is RepaidMatchUiState.OpenBorrow })
    }

    /**
     * spec-E.md b3 (W3 deep review): money into a credit card or a wallet, or paid back by card, is a refund that cannot
     * be marked as borrowed. The lending question is still asked (by amount or by name), but "Rahul lent me this" is not
     * offered, and a tap that reaches it does nothing: the question stays.
     */
    @Test fun aRefundIntoACardOrWalletIsAskedAboutButHasNoThirdAnswer() = runTest {
        lend()
        val card = env.db.accountDao().insert(Account(bank = "HDFC Bank", type = AccountType.CREDIT_CARD, last4 = "8890", firstSeenAt = env.clock.instant()))
        val wallet = env.db.accountDao().insert(Account(bank = "Paytm", type = AccountType.WALLET, last4 = null, firstSeenAt = env.clock.instant()))
        val intoCard = env.expenses.get(credit(250_000, null))!!.copy(accountId = card)
        env.expenses.update(intoCard)
        val intoWallet = env.expenses.get(credit(200_000, "RAHUL MENON"))!!.copy(accountId = wallet)
        env.expenses.update(intoWallet)
        val byCard = env.expenses.get(credit(150_000, "RAHUL MENON"))!!.copy(paidWith = PaidWith.CARD)
        env.expenses.update(byCard)

        for (money in listOf(intoCard.id, intoWallet.id, byCard.id)) {
            val vm = open(money)
            val shown = vm.shown()
            assertTrue("$money", shown.step is RepaidStep.Question)
            assertFalse("$money", shown.canBorrow)

            vm.does(RepaidMatchEvent.FriendLent)

            assertTrue("$money", vm.state.value is RepaidMatchUiState.Shown)
        }
        // Money into the bank account can be borrowed: the third answer is there.
        assertTrue(open(credit(100_000, "RAHUL MENON")).shown().canBorrow)
    }

    @Test fun whoPaidYouBackHasNoThirdAnswer() = runTest {
        lend()
        val vm = open(credit(100_000, "NEFT 0042"))
        assertTrue(vm.step() is RepaidStep.Choose)

        vm.does(RepaidMatchEvent.FriendLent)

        assertTrue(vm.state.value is RepaidMatchUiState.Shown)
    }

    @Test fun moneyInMarkedAsBorrowedIsNeverAskedAboutALentLoan() = runTest {
        lend()
        val money = credit(200_000, "RAHUL MENON")
        loans.borrowPayment(money, PersonChoice.Typed("Rahul Menon"), null)!!

        assertEquals(RepaidMatchUiState.NothingToMark, open(money).state.first { it != RepaidMatchUiState.Loading })
    }

    private companion object {
        const val GPAY = "com.google.android.apps.nbu.paisa.user"
    }

    /**
     * W8 review (BW8-3; spec-G.md R3, edge cases 13 and 14): with US dollars added and $50 lent to Sam, $50 from Sam opens
     * on "Was this Sam paying you back?" with the dollar loan, never the group question (groups are in rupees), and Yes
     * marks it; ₹50 has nothing to mark; dollar money in while dollars are not added has nothing to mark either.
     * Before, any money in that was not rupees had nothing to mark.
     */
    @Test fun moneyInOfAnAddedCurrencyIsAskedAboutItsOwnLoansAndMarked() = runTest {
        // Rahul owes ₹50 in Flat 302: the same minor units as the dollar money in, which a group never settles.
        env.seedGroup()
        env.groupExpense(G1, M_ME, 10_000, listOf(M_ME, M_RAHUL))
        val added = MutableStateFlow(OpenCurrency(Expense.INR, setOf(Expense.INR, "USD")))
        val lending = LendRepository(env.db.lendDao(), env.expenses, env.transactions, env.clock, openCurrency = { added })
        val loan = lending.addLoan(PersonChoice.Typed("Sam Carter"), 5_000, LocalDate.of(2026, 11, 2), null, LoanDirection.LENT, "USD")!!
        val dollars = credit(5_000, "SAM CARTER", currency = "USD", smsId = 1)
        val rupees = credit(5_000, "SAM CARTER", smsId = 2)

        val vm = open(dollars, lending = lending)
        val shown = vm.shown()
        val question = shown.step as RepaidStep.Question
        assertEquals(loan, question.loan.loanId)
        assertEquals("Sam", question.loan.friend)
        assertEquals(RepaidOutcome.InFull, question.outcome)
        assertEquals("USD", shown.header.currency)
        assertTrue(shown.canBorrow)

        vm.does(RepaidMatchEvent.Yes)
        assertEquals(RepaidMatchUiState.Marked, vm.state.first { it == RepaidMatchUiState.Marked })
        assertEquals(listOf(loan), env.db.lendDao().repaymentsOfCredit(dollars).map { it.loanId })

        assertEquals(RepaidMatchUiState.NothingToMark, open(rupees, lending = lending).state.first { it != RepaidMatchUiState.Loading })
        added.value = OpenCurrency.Rupees
        val unadded = credit(5_001, "SAM CARTER", currency = "USD", smsId = 3)
        assertEquals(RepaidMatchUiState.NothingToMark, open(unadded, lending = lending).state.first { it != RepaidMatchUiState.Loading })
    }
}
