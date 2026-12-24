package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.income.IncomeFixtures.SALARY_SENDER
import com.expenses.app.data.income.IncomeFixtures.income
import com.expenses.app.data.income.IncomeFixtures.salarySms
import com.expenses.app.data.income.MoneyInHints
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.AccountRepository
import com.expenses.app.data.repository.nov
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import com.expenses.parser.SmsParser
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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

/**
 * Expense detail of money in and of income (1.0.0 part I, build/keep/v1.0.0/spec-I.md b1, b4, b6; I 283, I 288 to
 * I 294, I 296): the "Count as income" card, why an income counts, "Not income?", "Delete income" and "Count it again",
 * Edit and Choose category among the income categories, and that only what the one rule counts looks like income.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ExpenseDetailIncomeTest {
    private val env = GroupsTestEnv()
    private val expenses get() = env.expenses
    private val loans = LendRepository(env.db.lendDao(), env.expenses, env.transactions, env.clock)
    private val accounts = AccountRepository(env.db.accountDao(), env.transactions, env.clock)
    private val parser = SmsParser()
    private val viewModels = ClearedViewModels()
    /** What Undo put back on Home's question list; received, since the write that comes before it is seen first. */
    private val askedAgain = Channel<Pair<Long, Instant>>(Channel.UNLIMITED)
    private var nextSms = 900L

    /** One thread, as a phone's Main is: the test's own, so a tap's change is on the page before the next line reads it. */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        env.close()
    }

    /** Does [event], and lets Main show what it changed before the next. */
    private fun ChooseCategoryViewModel.does(event: ChooseCategoryEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    private fun ExpenseDetailViewModel.does(event: ExpenseDetailEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    private suspend fun money(
        amount: Long = 200_000,
        payer: String? = "Sunita Sharma",
        category: Category = Category.OTHER,
        source: ExpenseSource = ExpenseSource.SMS,
        status: ExpenseStatus = ExpenseStatus.ADDED,
        app: String? = null,
        sender: String = "VM-HDFCBK",
        message: String? = null,
        currency: String = Expense.INR,
        accountId: Long? = null,
        direction: Direction = Direction.CREDIT,
    ): Long = expenses.insert(
        Expense(
            amountMinor = amount, currency = currency, direction = direction, counterparty = payer, category = category, occurredAt = nov(2, 18, 30),
            source = source, status = status, paidWith = PaidWith.UPI, accountId = accountId, notificationApp = app,
            smsId = nextSms++.takeIf { source == ExpenseSource.SMS && app == null }, smsReceivedAt = nov(2, 18, 30).takeIf { source == ExpenseSource.SMS },
            smsSender = (app ?: sender).takeIf { source == ExpenseSource.SMS }, originalMessage = message,
        ),
    )

    private fun TestScope.detail(id: Long, currencies: Set<String> = setOf("INR"), sleep: suspend (Long) -> Unit = { CompletableDeferred<Unit>().await() }): ExpenseDetailViewModel {
        val vm = viewModels.keep {
            ExpenseDetailViewModel(
                id, expenses, env.groups, env.clock, SavedStateHandle(), loans = loans, currencies = flowOf(currencies), sleep = sleep,
                hintOf = { MoneyInHints.of(it, parser) }, payerOf = { MoneyInHints.payer(it, parser) }, askAgain = { expenseId, at -> askedAgain.send(expenseId to at) },
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun ExpenseDetailViewModel.shown(check: (ExpenseDetailUiState.Shown) -> Boolean = { true }) =
        state.first { it is ExpenseDetailUiState.Shown && check(it) } as ExpenseDetailUiState.Shown

    // ---- the card ----

    @Test fun plainMoneyInOffersCountAsIncomeAndNothingElseDoes() = runTest {
        val plain = detail(money()).shown { it.countable }
        assertNull(plain.income)
        assertTrue(plain.borrowable)
        assertFalse(detail(money(direction = Direction.DEBIT)).shown().countable)
        assertFalse(detail(money(status = ExpenseStatus.IGNORED)).shown().countable)
        assertFalse(detail(money(currency = "USD")).shown().countable)
        assertTrue(detail(money(currency = "USD"), currencies = setOf("INR", "USD")).shown { it.countable }.countable)
        val borrowed = money(300_000)
        assertNotNull(loans.borrowPayment(borrowed, PersonChoice.Typed("Sunita"), null))
        assertFalse(detail(borrowed).shown { it.borrowed != null }.countable)
    }

    // ---- why it counts ----

    @Test fun theReasonIsWorkedOutFirstMatchFirst() = runTest {
        assertEquals(IncomeReason.TYPED, detail(money(category = Category.POCKET_MONEY, source = ExpenseSource.MANUAL)).shown { it.income != null }.income!!.reason)
        val worded = money(8_500_000, "Bluepeak Software Pvt Ltd", Category.SALARY, sender = SALARY_SENDER, message = salarySms())
        assertEquals(IncomeReason.SALARY_WORDS, detail(worded).shown { it.income != null }.income!!.reason)

        val first = money(category = Category.OTHER)
        assertNotNull(expenses.countAsIncome(first, Category.POCKET_MONEY, everyTime = true))
        assertEquals(IncomeReason.PAYER_RULE, detail(first).shown { it.income != null }.income!!.reason)
        // The words win over a rule for the same payer.
        assertNotNull(expenses.notIncome(worded, dontCountByItself = false))
        assertNotNull(expenses.countAsIncome(worded, Category.SALARY, everyTime = true))
        assertEquals(IncomeReason.SALARY_WORDS, detail(worded).shown { it.income != null }.income!!.reason)
        // Counted once by hand, or a salary read from a notification (it keeps no text).
        assertEquals(IncomeReason.COUNTED, detail(money(payer = "Meera Iyer", category = Category.GIFT)).shown { it.income != null }.income!!.reason)
        assertEquals(
            IncomeReason.COUNTED,
            detail(money(payer = "Quiet Corp", category = Category.SALARY, app = "com.sbi.lotusintouch")).shown { it.income != null }.income!!.reason,
        )
    }

    @Test fun anIncomeHasNoneOfTheOtherMoneyInButtons() = runTest {
        loans.addLoan(PersonChoice.Typed("Sunita Sharma"), 200_000, LocalDate.of(2026, 11, 1), null)
        val id = money()
        assertTrue(detail(id).shown { it.canMarkRepaid }.borrowable)

        assertNotNull(expenses.countAsIncome(id, Category.POCKET_MONEY, everyTime = false))
        val shown = detail(id).shown { it.income != null }
        assertFalse(shown.canMarkRepaid)
        assertFalse(shown.borrowable)
        assertFalse(shown.countable)
    }

    /** "The same rule decides the look" (b1): an income category alone is not income. */
    @Test fun anIncomeCategoryTheRuleDoesNotCountShowsItsOwnPage() = runTest {
        val deleted = detail(money(category = Category.GIFT, status = ExpenseStatus.IGNORED)).shown()
        assertNull(deleted.income)
        assertTrue(deleted.details.isDeletedIncome)

        val linked = money(300_000, category = Category.GIFT)
        assertNotNull(loans.borrowPayment(linked, PersonChoice.Typed("Sunita"), null))
        assertNull(detail(linked).shown { it.borrowed != null }.income)

        assertNull(detail(money(category = Category.GIFT, currency = "USD")).shown().income)
        assertNotNull(detail(money(category = Category.GIFT, currency = "USD"), currencies = setOf("INR", "USD")).shown { it.income != null }.income)

        val account = accounts.findOrCreate("HDFC Bank", AccountType.BANK_ACCOUNT, "4521").account
        accounts.setTracked(account.id, false)
        assertNull(detail(money(category = Category.GIFT, accountId = account.id)).shown().income)
    }

    // ---- Not income? ----

    @Test fun notIncomesSwitchShowsForAReadPayerStartsOffAndWritesOnlyWhenOn() = runTest {
        val id = money(category = Category.POCKET_MONEY)
        val vm = detail(id)
        assertTrue(vm.shown { it.income != null }.income!!.canStop)

        vm.does(ExpenseDetailEvent.NotIncome)
        assertEquals(NotIncomeAsk(canStop = true, stop = false), vm.shown { it.notIncome != null }.notIncome)
        vm.does(ExpenseDetailEvent.DismissNotIncome)
        assertNull(vm.shown { it.notIncome == null }.notIncome)
        assertEquals(200_000L, expenses.income())

        vm.does(ExpenseDetailEvent.NotIncome)
        vm.does(ExpenseDetailEvent.ConfirmNotIncome)
        // The card comes back with the bar (the check of what can be counted follows the row by a moment).
        val after = vm.shown { it.incomeBar != null && it.countable }
        assertEquals(IncomeBar(counted = false), after.incomeBar)
        assertNull(after.income)
        assertEquals(Category.OTHER, expenses.get(id)!!.category)
        assertNull(expenses.incomeRuleFor("Sunita Sharma"))

        // Undo, then again with the switch on.
        vm.does(ExpenseDetailEvent.UndoIncome)
        assertNull(vm.shown { it.income != null }.incomeBar)
        assertEquals(Category.POCKET_MONEY, expenses.get(id)!!.category)
        vm.does(ExpenseDetailEvent.NotIncome)
        vm.shown { it.notIncome != null }
        vm.does(ExpenseDetailEvent.NotIncomeStop(true))
        assertTrue(vm.shown { it.notIncome?.stop == true }.notIncome!!.stop)
        vm.does(ExpenseDetailEvent.ConfirmNotIncome)
        vm.shown { it.incomeBar != null }
        assertEquals(Category.OTHER, expenses.incomeRuleFor("Sunita Sharma"))
        // It opens with the switch off every time.
        vm.does(ExpenseDetailEvent.UndoIncome)
        vm.shown { it.income != null }
        assertNull(expenses.incomeRuleFor("Sunita Sharma"))
        vm.does(ExpenseDetailEvent.NotIncome)
        assertFalse(vm.shown { it.notIncome != null }.notIncome!!.stop)
    }

    @Test fun anEmailATypedIncomeAndNoPayerHaveNoSwitch() = runTest {
        for (id in listOf(
            money(category = Category.GIFT, app = "com.google.android.gm"),
            money(category = Category.GIFT, source = ExpenseSource.MANUAL),
            money(category = Category.INTEREST, payer = null),
        )) {
            assertFalse(detail(id).shown { it.income != null }.income!!.canStop)
        }
    }

    // ---- the bar after counting ----

    @Test fun afterTheSheetCountsABarSaysSoAndUndoPutsTheQuestionBack() = runTest {
        val id = money()
        val vm = detail(id)
        vm.shown { it.countable }
        val asked = nov(2, 18, 31)
        val before = expenses.countAsIncome(id, Category.POCKET_MONEY, everyTime = true)!!.copy(askedAt = asked)

        vm.does(ExpenseDetailEvent.IncomeCounted(before.encode()))
        assertEquals(IncomeBar(counted = true, everyTime = true), vm.shown { it.incomeBar != null }.incomeBar)
        vm.does(ExpenseDetailEvent.UndoIncome)

        vm.shown { it.income == null && it.incomeBar == null && it.countable }
        assertEquals(id to asked, askedAgain.receive())
        assertEquals(0L, expenses.income())
        // Another payment's token, or text that is not one, shows nothing.
        vm.does(ExpenseDetailEvent.IncomeCounted(before.copy(expenseId = id + 1).encode()))
        vm.does(ExpenseDetailEvent.IncomeCounted("nonsense"))
        assertNull(vm.shown().incomeBar)
    }

    @Test fun theBarGoesWhenItsTimeIsUp() = runTest {
        val id = money()
        val timer = CompletableDeferred<Unit>()
        val vm = detail(id, sleep = { timer.await() })
        vm.does(ExpenseDetailEvent.IncomeCounted(expenses.countAsIncome(id, Category.GIFT, everyTime = false)!!.encode()))
        vm.shown { it.incomeBar != null }
        timer.complete(Unit)
        assertNotNull(vm.shown { it.incomeBar == null }.income)
    }

    // ---- Delete income, Count it again ----

    @Test fun deleteIncomeIgnoresItAndCountItAgainCountsIt() = runTest {
        val id = money(category = Category.POCKET_MONEY, source = ExpenseSource.MANUAL)
        val vm = detail(id)
        vm.shown { it.income != null }
        vm.does(ExpenseDetailEvent.Delete)
        assertTrue(vm.shown { it.confirmingDelete }.confirmingDelete)
        vm.does(ExpenseDetailEvent.ConfirmDelete)
        assertEquals(ExpenseStatus.IGNORED, expenses.observe(id).first { it!!.expense.status == ExpenseStatus.IGNORED }!!.expense.status)
        assertEquals(0L, expenses.income())

        val again = detail(id)
        assertTrue(again.shown().details.isDeletedIncome)
        again.does(ExpenseDetailEvent.CountAgain)
        assertNotNull(again.shown { it.income != null }.income)
        assertEquals(200_000L, expenses.income())
        assertEquals(Category.POCKET_MONEY, expenses.get(id)!!.category)
    }

    // ---- Edit and Choose category ----

    @Test fun editKeepsAnIncomeAmongTheIncomeCategoriesAndJustMe() = runTest {
        val id = money(category = Category.POCKET_MONEY)
        val vm = detail(id)
        vm.shown { it.income != null }
        vm.does(ExpenseDetailEvent.Edit)
        vm.shown { it.edit != null }
        vm.does(ExpenseDetailEvent.CategoryChosen(Category.GIFT))
        vm.does(ExpenseDetailEvent.ScopeChosen(ExpenseScope.FAMILY))
        vm.does(ExpenseDetailEvent.SaveEdit)
        vm.shown { it.edit == null }
        var row = expenses.observe(id).first { it!!.expense.category == Category.GIFT }!!.expense
        assertEquals(ExpenseScope.ME, row.scope)

        vm.does(ExpenseDetailEvent.Edit)
        vm.shown { it.edit != null }
        vm.does(ExpenseDetailEvent.CategoryChosen(Category.FOOD))
        vm.does(ExpenseDetailEvent.NoteChanged("for books"))
        vm.does(ExpenseDetailEvent.SaveEdit)
        row = expenses.observe(id).first { it!!.expense.note == "for books" }!!.expense
        assertEquals(Category.GIFT, row.category)
        assertEquals(200_000L, expenses.income())
    }

    /**
     * W11 review, BW11-10: Edit holds an amount in plain digits (the screen draws an income's as "₹2,000", I 293), and
     * saving it as it is keeps it.
     */
    @Test fun editHoldsATypedAmountInPlainDigits() = runTest {
        suspend fun edited(id: Long, currencies: Set<String> = setOf("INR", "USD")): Pair<ExpenseDetailViewModel, String?> {
            val vm = detail(id, currencies)
            vm.shown()
            vm.does(ExpenseDetailEvent.Edit)
            return vm to vm.shown { it.edit != null }.edit!!.amountText
        }
        val rupees = money(category = Category.POCKET_MONEY, source = ExpenseSource.MANUAL)
        val (vm, text) = edited(rupees)
        assertEquals("2000", text)
        assertEquals("1200", edited(money(120_000, category = Category.GIFT, source = ExpenseSource.MANUAL, currency = "USD")).second)
        assertEquals("2000", edited(money(category = Category.FOOD, source = ExpenseSource.MANUAL, direction = Direction.DEBIT)).second)

        vm.does(ExpenseDetailEvent.SaveEdit)
        vm.shown { it.edit == null }
        assertEquals(200_000L, expenses.get(rupees)!!.amountMinor)
    }

    /** BW11-10: $12,000 corrected to $1,200 by deleting its last 0 is saved as $1,200, not as $12.00; dinars alike. */
    @Test fun deletingTheLastDigitOfAnIncomeSavesWhatIsDrawn() = runTest {
        suspend fun lessOneDigit(minor: Long, currency: String): Long {
            val id = money(minor, category = Category.SALARY, source = ExpenseSource.MANUAL, currency = currency)
            val vm = detail(id, setOf("INR", "USD", "KWD"))
            vm.shown { it.income != null }
            vm.does(ExpenseDetailEvent.Edit)
            val text = vm.shown { it.edit != null }.edit!!.amountText!!
            vm.does(ExpenseDetailEvent.AmountChanged(text.dropLast(1)))
            vm.does(ExpenseDetailEvent.SaveEdit)
            vm.shown { it.edit == null }
            return expenses.get(id)!!.amountMinor
        }
        assertEquals(120_000L, lessOneDigit(1_200_000, "USD"))
        assertEquals(125_000L, lessOneDigit(1_250_000, "KWD"))
        assertEquals(120_000L, lessOneDigit(1_200_000, Expense.INR))
    }

    /**
     * W10 review, BW10-7: "From" changed on the page is the page's name only; "Don't count money from …" is kept under the
     * name the bank sends too, and Undo gives every one of them back.
     */
    @Test fun theSwitchHoldsForThePayerTheBankNamesAfterFromWasChanged() = runTest {
        val first = money(8_500_000, "Bluepeak Software Pvt Ltd", Category.SALARY, sender = SALARY_SENDER, message = salarySms())
        assertNotNull(expenses.notIncome(first, dontCountByItself = false))
        assertNotNull(expenses.countAsIncome(first, Category.SALARY, everyTime = true))
        val vm = detail(first)
        vm.shown { it.income != null }
        vm.does(ExpenseDetailEvent.Edit)
        vm.shown { it.edit != null }
        vm.does(ExpenseDetailEvent.PayeeChanged("Office"))
        vm.does(ExpenseDetailEvent.SaveEdit)
        vm.shown { it.edit == null && it.details.merchant == "Office" }

        vm.does(ExpenseDetailEvent.NotIncome)
        vm.shown { it.notIncome != null }
        vm.does(ExpenseDetailEvent.NotIncomeStop(true))
        vm.shown { it.notIncome?.stop == true }
        vm.does(ExpenseDetailEvent.ConfirmNotIncome)
        vm.shown { it.incomeBar != null }
        assertEquals(Category.OTHER, expenses.incomeRuleFor("BLUEPEAK SOFTWARE PVT LTD"))
        assertEquals(Category.OTHER, expenses.incomeRuleFor("Office"))

        vm.does(ExpenseDetailEvent.UndoIncome)
        vm.shown { it.income != null }
        assertEquals(Category.SALARY, expenses.incomeRuleFor("Bluepeak Software Pvt Ltd"))
        assertNull(expenses.incomeRuleFor("Office"))
    }

    /** The reason of an income whose "From" was changed is still the rule of the payer it was read from (BW10-7). */
    @Test fun anIncomeStillCountsByItsPayersRuleAfterFromWasChanged() = runTest {
        val id = money()
        assertNotNull(expenses.countAsIncome(id, Category.POCKET_MONEY, everyTime = true))
        expenses.updateEdited(expenses.get(id)!!.copy(counterparty = "Mum"))
        assertEquals(IncomeReason.PAYER_RULE, detail(id).shown { it.income != null }.income!!.reason)
    }

    /**
     * W10 review, BW10-8: the line "tap Not income on its page" shows only while its page has that button. Every one of
     * them lists the five all the same.
     */
    @Test fun chooseCategorySaysNotIncomeOnlyWhenThePageHasIt() = runTest {
        suspend fun chooser(id: Long, added: Set<String> = setOf("INR")): ChooseCategoryUiState {
            val vm = viewModels.keep { ChooseCategoryViewModel(id, null, expenses, flowOf(emptyList()), added = flowOf(added)) }
            backgroundScope.launch { vm.state.collect {} }
            val hasButton = detail(id, added).shown().let { it.income != null && it.details.source != ExpenseSource.MANUAL }
            return vm.state.first { it.current != null && it.canBeNotIncome == hasButton }.also {
                assertTrue(it.income)
                assertEquals(Category.income, it.choices)
            }
        }
        assertTrue(chooser(money(category = Category.SALARY)).canBeNotIncome)
        assertFalse(chooser(money(category = Category.POCKET_MONEY, source = ExpenseSource.MANUAL)).canBeNotIncome)
        assertFalse(chooser(money(category = Category.GIFT, status = ExpenseStatus.IGNORED)).canBeNotIncome)
        assertFalse(chooser(money(category = Category.GIFT, currency = "USD")).canBeNotIncome)
        assertTrue(chooser(money(category = Category.GIFT, currency = "USD"), added = setOf("INR", "USD")).canBeNotIncome)

        val borrowed = money(300_000, category = Category.GIFT)
        assertNotNull(loans.borrowPayment(borrowed, PersonChoice.Typed("Sunita"), null))
        assertFalse(chooser(borrowed).canBeNotIncome)
        val loan = loans.addLoan(PersonChoice.Typed("Sunita Sharma"), 200_000, LocalDate.of(2026, 11, 1), null)!!
        val repaid = money(category = Category.GIFT)
        assertNotNull(loans.repayFromCredit(repaid, loan))
        assertFalse(chooser(repaid).canBeNotIncome)
    }

    @Test fun chooseCategoryOnAnIncomeListsTheFiveAndOnMoneyInThePaymentOnes() = runTest {
        fun choose(id: Long): ChooseCategoryViewModel =
            viewModels.keep { ChooseCategoryViewModel(id, null, expenses, flowOf(emptyList())) }.also { vm -> backgroundScope.launch { vm.state.collect {} } }
        val id = money(category = Category.POCKET_MONEY)
        val vm = choose(id)
        val state = vm.state.first { it.current != null }
        assertTrue(state.income)
        assertEquals(Category.income, state.choices)
        assertTrue(state.custom.isEmpty())

        vm.does(ChooseCategoryEvent.Chosen(CategoryChoice(Category.FOOD)))
        assertEquals(Category.POCKET_MONEY, expenses.get(id)!!.category)
        vm.does(ChooseCategoryEvent.Chosen(CategoryChoice(Category.GIFT)))
        vm.state.first { it.done }
        assertEquals(Category.GIFT, expenses.get(id)!!.category)

        val plain = choose(money())
        val offered = plain.state.first { it.current != null }
        assertFalse(offered.income)
        assertEquals(Category.spending, offered.choices)
        plain.does(ChooseCategoryEvent.Chosen(CategoryChoice(Category.SALARY)))
        assertEquals(200_000L, expenses.income())
    }
}
